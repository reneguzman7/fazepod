package dev.fazepod.bluetooth

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.*
import android.content.pm.PackageManager
import android.os.SystemClock
import dev.fazepod.protocol.BleProximityParser
import dev.fazepod.protocol.BleProximitySpec
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.Job

interface LidScanOwner {
    fun onProximity(candidate: String, reading: ProtocolEvent.Proximity): Job?
    fun onScanError(code: Int)
}

/** A filtered OS registration can deliver results even with no Activity or AAP socket. */
class LidScanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val owner = context.applicationContext as? LidScanOwner ?: return
        val error = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, 0)
        if (error != 0) return owner.onScanError(error)
        val results = intent.scanResults() ?: return
        val parser = BleProximityParser()
        var pending: Job? = null
        for (result in results) {
            val age = SystemClock.elapsedRealtimeNanos() - result.timestampNanos
            if (age !in 0..5_000_000_000L || result.rssi !in -70..0) continue
            val id = BleProximitySpec.APPLE
            val data = result.scanRecord?.getManufacturerSpecificData(id) ?: continue
            val reading = parser.parse(id, data) ?: continue
            // Ephemeral key only. Never persist an RPA or compare it with the bonded MAC.
            owner.onProximity(result.device.address, reading)?.let { pending = it }
        }
        // Keep a cold process alive through the 500 ms ambiguity check, including cancellation.
        pending?.let { job ->
            val delivery = goAsync()
            job.invokeOnCompletion { delivery.finish() }
        }
    }
}

enum class LidScan {
    OFF,
    /** Low duty cycle. Wakes FazePod only for a case that is open. */
    OPEN_ONLY,
    /** Every advertisement at once. Only while the user is looking at FazePod. */
    FAST,
}

class LidScanRegistration(private val context: Context, private val diagnostics: Diagnostics) {
    // The system must fill in EXTRA_LIST_SCAN_RESULT. Never use an implicit mutable intent.
    private val delivery = PendingIntent.getBroadcast(
        context, 17, Intent(context, LidScanReceiver::class.java), PendingIntent.FLAG_MUTABLE
    )
    private var registered: LidScan? = null

    fun invalidate() { registered = null }

    @SuppressLint("MissingPermission")
    fun set(mode: LidScan): Boolean {
        val active = mode != LidScan.OFF
        if (registered == mode) return true
        if (Permissions.radio.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            registered = null
            return !active
        }
        return try {
            val scanner = context.getSystemService(BluetoothManager::class.java).adapter?.bluetoothLeScanner
            if (scanner == null) {
                registered = null
                return !active
            }
            // A registration outlives the process and keeps its first settings until it is stopped.
            scanner.stopScan(delivery)
            if (active) {
                val fast = mode == LidScan.FAST
                val filters = if (fast) {
                    BleProximitySpec.scanPrefixes().map { prefix ->
                        ScanFilter.Builder().setManufacturerData(BleProximitySpec.APPLE, prefix).build()
                    }
                } else {
                    BleProximitySpec.openLidPatterns().map { pattern ->
                        ScanFilter.Builder()
                            .setManufacturerData(BleProximitySpec.APPLE, pattern.data, pattern.mask).build()
                    }
                }
                val settings = ScanSettings.Builder()
                    .setScanMode(if (fast) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_LOW_POWER)
                    .build()
                val status = scanner.startScan(filters, settings, delivery)
                if (status != 0 && status != ScanCallback.SCAN_FAILED_ALREADY_STARTED) {
                    diagnostics.record(Source.ERROR, "BLE popup=$status")
                    registered = null
                    return false
                }
            }
            registered = mode
            true
        } catch (error: RuntimeException) {
            diagnostics.failure("BLE popup", error)
            registered = null
            false
        }
    }
}
