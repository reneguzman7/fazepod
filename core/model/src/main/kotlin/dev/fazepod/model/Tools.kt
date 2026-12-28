package dev.fazepod.model

/** SYSTEM follows the light or dark setting of the phone. */
enum class Appearance { SYSTEM, DARK, OLED }

enum class EarSide { LEFT, RIGHT, BOTH }

/** Whether a loud tone on a side could hurt. UNKNOWN when the earbuds do not say if they are worn. */
enum class FindRisk { NONE, WORN, UNKNOWN }

enum class FindStart {
    PLAYING,
    /** Nothing sounds until the user confirms that nobody wears that side. */
    NEEDS_CONFIRMATION,
    /** The tone would come out of the phone or another device. */
    NO_BLUETOOTH_OUTPUT,
    /** A call or another app keeps the audio. */
    AUDIO_BUSY,
}
