package dev.fazepod.model

enum class NoiseControlMode { ANC, TRANSPARENCY, ADAPTIVE, OFF }
enum class ConnectionPhase { DISCONNECTED, BLUETOOTH_OFF, CONNECTING, CONNECTED, RETRYING, UNSUPPORTED }

/** Why the last AAP attempt or session ended. */
enum class LinkFailure { SOCKET_CLOSED, CONNECT_TIMEOUT, HANDSHAKE_TIMEOUT, UNSUPPORTED_API }

data class EarDetectionState(val left: Boolean? = null, val right: Boolean? = null, val wornCount: Int? = null)

data class BatteryLevel(val percent: Int, val charging: Boolean?, val approximate: Boolean) {
    init {
        require(percent in 0..100)
    }
}

data class AirPodsState(
    val phase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
    val model: AppleAudioModel? = null,
    val left: BatteryLevel? = null,
    val right: BatteryLevel? = null,
    val caseBattery: BatteryLevel? = null,
    val lidOpen: Boolean? = null,
    val ears: EarDetectionState = EarDetectionState(),
    val noise: NoiseControlMode? = null,
    val awareness: Boolean? = null,
    val failure: LinkFailure? = null,
    /** The only battery of an over-ear model. [left], [right] and [caseBattery] stay null then. */
    val single: BatteryLevel? = null,
    /** [caseBattery] is the last value the case reported, not a live one. It stops reporting once its lid closes. */
    val caseRemembered: Boolean = false,
)

enum class CommandNotice { OFF_NOT_CONFIRMED, NOT_CONFIRMED, NOT_WORN }

/**
 * Requests on their way to the earbuds. [AirPodsState] only ever holds what they reported. [awareness] stays set
 * after an unanswered request, because the earbuds do not echo every setting.
 */
data class CommandState(
    val noise: NoiseControlMode? = null,
    val awareness: Boolean? = null,
    val notice: CommandNotice? = null,
)
