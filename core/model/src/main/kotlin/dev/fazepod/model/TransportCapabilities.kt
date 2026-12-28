package dev.fazepod.model

/** Why this phone or model stays on BLE. */
enum class UnsupportedReason {
    /** Android hides the classic L2CAP entry points and the exemption did not help. */
    API_BLOCKED,
    /** The API exists, but this Bluetooth stack never completes an AAP session. */
    STACK_REJECTED,
}

/** What FazePod can do with the selected earbuds on this phone. */
sealed interface TransportCapabilities {
    /** Not known yet. Do not show an error. */
    data object Unknown : TransportCapabilities
    data object FullAapControl : TransportCapabilities
    data class BleOnly(val reason: UnsupportedReason) : TransportCapabilities
}
