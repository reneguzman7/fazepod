package dev.fazepod.model

/** Which outline represents a model. */
enum class DeviceFamily { PRO, CLASSIC, MAX }

/** What the hardware can do. Whether this phone can control it is a [TransportCapabilities] question. */
enum class AppleAudioModel(
    val family: DeviceFamily,
    val hasAnc: Boolean = false,
    val hasAdaptive: Boolean = false,
    val hasConversationalAwareness: Boolean = false,
    val supportsOffMode: Boolean = hasAnc,
    val isSingleUnit: Boolean = false,
    val hasChargingCase: Boolean = !isSingleUnit,
    val supportsEarDetection: Boolean = true,
) {
    AIRPODS_1(DeviceFamily.CLASSIC),
    AIRPODS_2(DeviceFamily.CLASSIC),
    AIRPODS_3(DeviceFamily.CLASSIC),
    AIRPODS_4(DeviceFamily.CLASSIC),
    AIRPODS_4_ANC(DeviceFamily.CLASSIC, hasAnc = true, hasAdaptive = true, hasConversationalAwareness = true),
    AIRPODS_5(DeviceFamily.CLASSIC, hasAnc = true, hasAdaptive = true, hasConversationalAwareness = true),
    PRO_1(DeviceFamily.PRO, hasAnc = true),
    PRO_2_LIGHTNING(DeviceFamily.PRO, hasAnc = true, hasAdaptive = true, hasConversationalAwareness = true),
    PRO_2_USB_C(DeviceFamily.PRO, hasAnc = true, hasAdaptive = true, hasConversationalAwareness = true),
    PRO_3(DeviceFamily.PRO, hasAnc = true, hasAdaptive = true, hasConversationalAwareness = true),
    MAX_LIGHTNING(DeviceFamily.MAX, hasAnc = true, isSingleUnit = true),
    MAX_USB_C(DeviceFamily.MAX, hasAnc = true, isSingleUnit = true),
    MAX_2(
        DeviceFamily.MAX, hasAnc = true, hasAdaptive = true, hasConversationalAwareness = true, isSingleUnit = true,
    ),

    /** A newer or unverified Apple model. Battery only, never a crash. */
    UNKNOWN(DeviceFamily.CLASSIC),
}
