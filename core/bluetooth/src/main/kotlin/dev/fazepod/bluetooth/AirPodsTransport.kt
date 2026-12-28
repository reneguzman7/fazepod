package dev.fazepod.bluetooth

import android.os.Build
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface AirPodsTransport {
    val state: StateFlow<AirPodsState>
    /** Every decoded report, also when it repeats the current state. */
    val reports: SharedFlow<ProtocolEvent>
    suspend fun setNoise(mode: NoiseControlMode)
    suspend fun setAwareness(enabled: Boolean)
}

object Permissions {
    val radio = listOf(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT)
    /** Empty where Android does not ask. */
    val notifications: List<String> = notificationPermissions(Build.VERSION.SDK_INT)
}

object LogTags {
    const val BLE = "FazePod.BLE"
    const val AAP = "FazePod.AAP"
    const val SERVICE = "FazePod.Service"
}
