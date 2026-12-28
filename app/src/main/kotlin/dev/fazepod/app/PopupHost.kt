package dev.fazepod.app

import android.app.KeyguardManager
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import dev.fazepod.bluetooth.Diagnostics
import dev.fazepod.bluetooth.LidScan
import dev.fazepod.bluetooth.LidScanRegistration
import dev.fazepod.bluetooth.Permissions
import dev.fazepod.model.Appearance
import dev.fazepod.popup.PopupOptions
import dev.fazepod.popup.PopupSurface
import dev.fazepod.popup.PopupWindow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class HostEvent { SCREEN_OFF, BLUETOOTH_CHANGED, BLUETOOTH_ON }

/** Everything the coordinator needs from Android, so that it can be tested on the JVM. */
interface PopupHost {
    val events: Flow<HostEvent>
    fun load(): PopupOptions
    fun save(options: PopupOptions)
    fun canOverlay(): Boolean
    fun unlocked(): Boolean
    fun radioPermitted(): Boolean
    fun setScan(mode: LidScan): Boolean
    fun invalidateScan()
    fun window(dismiss: () -> Unit): PopupSurface
}

class AndroidPopupHost(
    private val app: Context,
    diagnostics: Diagnostics,
    private val appearance: () -> Appearance,
) : PopupHost {
    private val prefs = app.getSharedPreferences("popup", Context.MODE_PRIVATE)
    private val registration = LidScanRegistration(app, diagnostics)

    override val events: Flow<HostEvent> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(when {
                    intent.action == Intent.ACTION_SCREEN_OFF -> HostEvent.SCREEN_OFF
                    intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON ->
                        HostEvent.BLUETOOTH_ON
                    else -> HostEvent.BLUETOOTH_CHANGED
                })
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        // Both are protected broadcasts. Android 12 does not know the flag.
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        else app.registerReceiver(receiver, filter)
        awaitClose { app.unregisterReceiver(receiver) }
    }

    override fun load() = PopupOptions(
        enabled = prefs.getBoolean("enabled", true),
        overlay = prefs.getBoolean("overlay", false),
        onConnect = prefs.getBoolean("on_connect", true),
        animate = prefs.getBoolean("animate", true),
        seconds = prefs.getInt("seconds", 5),
        alias = prefs.getString("alias", "").orEmpty(),
    )

    override fun save(options: PopupOptions) {
        prefs.edit().putBoolean("enabled", options.enabled).putBoolean("overlay", options.overlay)
            .putBoolean("on_connect", options.onConnect).putBoolean("animate", options.animate)
            .putInt("seconds", options.seconds).putString("alias", options.alias).apply()
    }

    override fun canOverlay() = Settings.canDrawOverlays(app)

    override fun unlocked() = app.getSystemService(PowerManager::class.java).isInteractive &&
        !app.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    override fun radioPermitted() = Permissions.radio.all {
        app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    override fun setScan(mode: LidScan) = registration.set(mode)
    override fun invalidateScan() = registration.invalidate()
    override fun window(dismiss: () -> Unit): PopupSurface = PopupWindow(app, appearance(), dismiss)
}
