package dev.fazepod.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build

// The typed getters exist since API 33, but fail there for some values. AndroidX also waits for 34.

@Suppress("DEPRECATION")
internal fun Intent.bluetoothDevice(): BluetoothDevice? =
    if (Build.VERSION.SDK_INT >= 34) {
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
        getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
    }

@Suppress("DEPRECATION")
internal fun Intent.scanResults(): List<ScanResult>? =
    if (Build.VERSION.SDK_INT >= 34) {
        getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult::class.java)
    } else {
        getParcelableArrayListExtra<ScanResult>(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)
    }

/** For system broadcasts. Before API 33 every dynamic receiver is exported and there is no flag to say so. */
@SuppressLint("UnspecifiedRegisterReceiverFlag")
internal fun Context.registerSystemReceiver(receiver: BroadcastReceiver, filter: IntentFilter) {
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
    else registerReceiver(receiver, filter)
}

/** Before Android 13 notifications need no runtime permission, and asking for it always fails. */
@SuppressLint("InlinedApi")
internal fun notificationPermissions(sdk: Int): List<String> =
    if (sdk >= 33) listOf(android.Manifest.permission.POST_NOTIFICATIONS) else emptyList()
