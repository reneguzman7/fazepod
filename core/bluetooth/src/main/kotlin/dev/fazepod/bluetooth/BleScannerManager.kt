package dev.fazepod.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.*
import dev.fazepod.protocol.BleProximityParser
import dev.fazepod.protocol.BleProximitySpec
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

class BleScannerManager(private val adapter: BluetoothAdapter, private val log: Diagnostics) {
    private val parser = BleProximityParser()

    @SuppressLint("MissingPermission") // Session checks permissions and handles revocation.
    // Collection owns the scan. Cancelling it stops the radio before the collector resumes.
    fun observations() = callbackFlow<Pair<String, ProtocolEvent.Proximity>> {
        val scanner = adapter.bluetoothLeScanner ?: run {
            close()
            return@callbackFlow
        }
        val id = BleProximitySpec.APPLE
        val filters = BleProximitySpec.scanPrefixes().map { prefix ->
            ScanFilter.Builder().setManufacturerData(id, prefix).build()
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build()
        val callback = object : ScanCallback() {
            override fun onScanFailed(errorCode: Int) {
                log.record(Source.ERROR, "BLE scan=$errorCode")
                close()
            }

            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val data = result.scanRecord?.getManufacturerSpecificData(id) ?: return
                log.packet(Source.BLE, data)
                if (result.rssi !in -68..0) return
                val observation = parser.parse(id, data) ?: return
                trySend(result.device.address to observation)
            }
        }
        scanner.startScan(filters, settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) }.onFailure { log.failure("stopScan", it) } }
    }
}
