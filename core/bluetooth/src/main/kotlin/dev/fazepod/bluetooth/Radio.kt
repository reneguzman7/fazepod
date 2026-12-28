package dev.fazepod.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.ParcelUuid
import dev.fazepod.media.AudioPlayer
import dev.fazepod.protocol.AapOpcodes
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.merge

/** One classic L2CAP socket. [read] returns null at end of stream. Any call may block its thread. */
interface ClassicLink {
    suspend fun connect()
    suspend fun read(): ByteArray?
    suspend fun write(data: ByteArray)
    suspend fun close()
}

/** [MAYBE_DOWN] is a disconnection that does not name its transport, so it may be an LE link of the same device. */
enum class AclChange { UP, DOWN, MAYBE_DOWN }

/** Everything a session needs from Android, so that it can be tested on the JVM. */
interface Radio {
    /** Emits the current adapter state first, then every change. */
    val powered: Flow<Boolean>
    fun permitted(): Boolean
    fun bonded(address: String): Boolean
    fun bondedDevices(): List<Pair<String, String>>
    /** Addresses of the paired devices that speak AAP. */
    fun airPods(): List<String>
    /** Classic ACL changes of [address] only. */
    fun aclEvents(address: String): Flow<AclChange>
    /** True while [address] is an audio output of this phone. */
    fun linked(address: String): Boolean
    /** Any device that connects or becomes an audio output (true), or disconnects (false). */
    fun pairs(): Flow<Pair<String, Boolean>>
    fun proximity(): Flow<Pair<String, ProtocolEvent.Proximity>>
    fun open(address: String): ClassicLink
    /** AAP answered. Raise the process priority until the session ends. */
    fun sessionConfirmed()
}

/**
 * Android only names the transport since API 33. A missing one counts as classic when connecting, which at worst
 * wakes a retry. It must not end a healthy session, so a disconnection stays in doubt.
 *
 * Null means that the broadcast says nothing about the selected classic link.
 */
internal fun classicLinkChange(action: String?, address: String?, selected: String, transport: Int): AclChange? = when {
    !address.equals(selected, ignoreCase = true) -> null
    transport == BluetoothDevice.TRANSPORT_LE -> null
    action == BluetoothDevice.ACTION_ACL_CONNECTED -> AclChange.UP
    action != BluetoothDevice.ACTION_ACL_DISCONNECTED -> null
    transport == BluetoothDevice.TRANSPORT_BREDR -> AclChange.DOWN
    else -> AclChange.MAYBE_DOWN
}

@SuppressLint("MissingPermission") // The session checks permissions. Revocation kills the process.
internal class AndroidRadio(private val context: Context, private val log: Diagnostics) : Radio {
    private val adapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val player = AudioPlayer(context)

    override val powered: Flow<Boolean> = broadcasts(
        BluetoothAdapter.ACTION_STATE_CHANGED,
        initial = { adapter?.isEnabled == true },
    ) { it.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR) == BluetoothAdapter.STATE_ON }

    override fun permitted() = Permissions.radio.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    override fun bonded(address: String) =
        adapter?.getRemoteDevice(address)?.bondState == BluetoothDevice.BOND_BONDED

    override fun bondedDevices(): List<Pair<String, String>> = try {
        adapter?.bondedDevices.orEmpty().map { (it.name ?: "Bluetooth") to it.address }.sortedBy { it.first }
    } catch (_: SecurityException) {
        emptyList()
    }

    override fun airPods(): List<String> = try {
        val aap = ParcelUuid.fromString(AapOpcodes.UUID)
        // Android may not have cached the services of a fresh pairing yet.
        adapter?.bondedDevices.orEmpty()
            .filter { it.uuids?.contains(aap) == true || it.name.orEmpty().contains("AirPods", ignoreCase = true) }
            .map { it.address }
    } catch (_: SecurityException) {
        emptyList()
    }

    @SuppressLint("InlinedApi") // Older versions do not send the extra, which then reads as TRANSPORT_AUTO.
    private fun change(intent: Intent, address: String): AclChange? = classicLinkChange(
        intent.action, intent.bluetoothDevice()?.address, address,
        intent.getIntExtra(BluetoothDevice.EXTRA_TRANSPORT, BluetoothDevice.TRANSPORT_AUTO),
    )

    override fun aclEvents(address: String): Flow<AclChange> = broadcasts(
        BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED,
    ) { change(it, address) }

    override fun linked(address: String) = player.isRoutedTo(address)

    override fun pairs(): Flow<Pair<String, Boolean>> = merge(links(), outputs())

    private fun links(): Flow<Pair<String, Boolean>> = broadcasts(
        BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED,
    ) { intent ->
        intent.bluetoothDevice()?.address?.let { address ->
            change(intent, address)?.let { address to (it == AclChange.UP) }
        }
    }

    /** Android also reports the outputs that already exist when the callback is registered. */
    private fun outputs(): Flow<Pair<String, Boolean>> = callbackFlow {
        val audio = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                addedDevices.filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                    .forEach { trySend(it.address to true) }
            }
        }
        audio.registerAudioDeviceCallback(callback, null)
        awaitClose { audio.unregisterAudioDeviceCallback(callback) }
    }

    override fun proximity(): Flow<Pair<String, ProtocolEvent.Proximity>> =
        adapter?.let { BleScannerManager(it, log).observations() } ?: emptyFlow()

    override fun open(address: String): ClassicLink {
        val adapter = adapter ?: throw UnsupportedOperationException("No Bluetooth adapter")
        return SocketLink(classicSocket(adapter, adapter.getRemoteDevice(address), log))
    }

    override fun sessionConfirmed() {
        runCatching { context.startForegroundService(Intent(context, AirPodsForegroundService::class.java)) }
            .onFailure { log.failure("foreground", it) }
    }

    private fun <T : Any> broadcasts(
        vararg actions: String,
        initial: () -> T? = { null },
        read: (Intent) -> T?,
    ): Flow<T> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                read(intent)?.let { trySend(it) }
            }
        }
        val filter = IntentFilter()
        actions.forEach { filter.addAction(it) }
        context.registerSystemReceiver(receiver, filter)
        initial()?.let { trySend(it) }
        awaitClose { context.unregisterReceiver(receiver) }
    }
}
