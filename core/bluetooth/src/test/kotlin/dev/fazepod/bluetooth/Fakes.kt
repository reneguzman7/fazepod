package dev.fazepod.bluetooth

import dev.fazepod.media.Player
import dev.fazepod.model.*
import dev.fazepod.protocol.ProtocolEvent
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

internal const val MAC = "AA:BB:CC:DD:EE:FF"
internal const val OTHER = "11:22:33:44:55:66"
internal const val SERIAL = "FAKESERIAL01"

/** Synthetic device information report. */
@OptIn(ExperimentalStdlibApi::class)
internal fun identity(number: String): String =
    "040004001d000240000400" + listOf("Owner", number, "Apple Inc.", SERIAL)
        .joinToString("") { it.encodeToByteArray().toHexString() + "00" }

internal const val SUBSCRIBE = "040004000f00ffffffff"
internal const val BATTERY = "0400040004000102000a0200" // Right earbud, 10%.
internal const val CASE = "040004000400010800400200" // 64%, not charging.
internal fun noiseFrame(mode: Int) = "0400040009000d0${mode}000000"

/** Like the real calls, a read or a stuck call ignores cancellation. Closing only frees the ones that are not stuck. */
@OptIn(ExperimentalStdlibApi::class)
internal class FakeLink(private val onConnect: suspend () -> Unit = {}) : ClassicLink {
    private val incoming = Channel<ByteArray>(Channel.UNLIMITED)
    /** Reports a battery when asked for the reports, like earbuds that still listen. */
    var answers = false
    var refuses = false
    var stuckReads = false
    var stuckWrites = false
    var stuckClose = false
    val sent = mutableListOf<String>()
    var closed = false
        private set

    fun report(hex: String) { incoming.trySend(hex.hexToByteArray()) }
    fun noise(mode: Int) = report(noiseFrame(mode))
    fun worn(first: Int, second: Int) = report("0400040006000${first}0$second")
    fun endOfStream() { incoming.close() }

    override suspend fun connect() = onConnect()
    override suspend fun read(): ByteArray? = withContext(NonCancellable) {
        val packet = incoming.receiveCatching().getOrNull()
        if (packet == null && stuckReads) awaitCancellation()
        packet
    }
    override suspend fun write(data: ByteArray) {
        if (stuckWrites) withContext(NonCancellable) { awaitCancellation() }
        if (closed || refuses) throw IOException("closed")
        val hex = data.toHexString()
        sent += hex
        if (answers && hex == SUBSCRIBE) report(BATTERY)
    }
    override suspend fun close() {
        closed = true
        incoming.close()
        if (stuckClose) withContext(NonCancellable) { awaitCancellation() }
    }
}

internal fun livingLink() = FakeLink().apply { answers = true }

internal class FakeRadio(on: Boolean = true) : Radio {
    override val powered = MutableStateFlow(on)
    val acl = MutableSharedFlow<AclChange>(extraBufferCapacity = 8)
    val pairs = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 8)
    val readings = MutableSharedFlow<Pair<String, ProtocolEvent.Proximity>>(extraBufferCapacity = 8)
    val links = mutableListOf<FakeLink>()
    var next: () -> FakeLink = { FakeLink() }
    var permitted = true
    var scanning = 0
    var confirmed = 0
    var linked = false
    /** Every attempt, also when no socket can be built. */
    val opened = mutableListOf<String>()
    var paired = listOf("Test Pods" to MAC)

    fun link(up: Boolean) { acl.tryEmit(if (up) AclChange.UP else AclChange.DOWN) }

    override fun permitted() = permitted
    // Like Android, which reports BOND_NONE while the adapter is off.
    override fun bonded(address: String) = powered.value && paired.any { it.second == address }
    override fun bondedDevices() = if (powered.value) paired else emptyList()
    var pods = emptyList<String>()
    override fun airPods() = if (powered.value) pods else emptyList()
    override fun aclEvents(address: String): Flow<AclChange> = acl
    override fun linked(address: String) = linked
    override fun pairs(): Flow<Pair<String, Boolean>> = pairs
    override fun proximity() = readings.onStart { scanning++ }.onCompletion { scanning-- }
    override fun open(address: String): ClassicLink {
        opened += address
        return next().also { links += it }
    }
    override fun sessionConfirmed() { confirmed++ }
}

internal class FakePlayer(var playing: Boolean = false, var routed: Boolean = true) : Player {
    val keys = mutableListOf<Int>()
    var route = MAC
    override fun isPlaying() = playing
    override fun isRoutedTo(address: String) = routed && address == route
    override fun press(key: Int) { keys += key }
}

internal class FakeSettings(vararg initial: Pair<String, Any>) : PodsSettings {
    val values = mutableMapOf(*initial)
    override fun flag(key: String) = values[key] as? Boolean ?: false
    override fun flag(key: String, value: Boolean) { values[key] = value }
    override fun text(key: String) = values[key] as? String
    override fun text(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
}

internal val nearby = ProtocolEvent.Proximity(
    AppleAudioModel.PRO_2_USB_C, BatteryLevel(80, false, true), BatteryLevel(70, false, true), null, true,
    EarDetectionState(left = true, right = false),
)
