package dev.fazepod.design

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.DeviceFamily
import dev.fazepod.model.NoiseControlMode

/** String resource for a mode, shared by the dashboard, diagnostics and the tile. */
val NoiseControlMode.label: Int
    get() = when (this) {
        NoiseControlMode.ANC -> R.string.noise_anc
        NoiseControlMode.TRANSPARENCY -> R.string.noise_transparency
        NoiseControlMode.ADAPTIVE -> R.string.noise_adaptive
        NoiseControlMode.OFF -> R.string.noise_off
    }

/** Compact text for mode buttons and Quick Settings. Keep the full label for speech. */
val NoiseControlMode.shortLabel: Int
    get() = if (this == NoiseControlMode.ANC) R.string.noise_anc_short else label

val NoiseControlMode.icon: Int
    get() = when (this) {
        NoiseControlMode.ANC -> R.drawable.ic_mode_anc
        NoiseControlMode.TRANSPARENCY -> R.drawable.ic_mode_transparency
        NoiseControlMode.ADAPTIVE -> R.drawable.ic_mode_adaptive
        NoiseControlMode.OFF -> R.drawable.ic_mode_off
    }

/** Outline of the whole product. An undetected model looks like classic earbuds. */
val AppleAudioModel?.silhouette: Int
    get() = when (this?.family) {
        DeviceFamily.PRO -> R.drawable.ic_device_pro
        DeviceFamily.MAX -> R.drawable.ic_device_max
        DeviceFamily.CLASSIC, null -> R.drawable.ic_device_classic
    }

/** Like [silhouette], but a single battery already proves that an uncatalogued model is over-ear. */
fun silhouetteOf(model: AppleAudioModel?, state: AirPodsState): Int =
    if (BatterySlot.SINGLE in batterySlots(model, state)) R.drawable.ic_device_max else model.silhouette

/** A model without a name here reads as unknown instead of breaking the build. */
val AppleAudioModel.label: Int
    get() = when (this) {
        AppleAudioModel.AIRPODS_1 -> R.string.model_airpods_1
        AppleAudioModel.AIRPODS_2 -> R.string.model_airpods_2
        AppleAudioModel.AIRPODS_3 -> R.string.model_airpods_3
        AppleAudioModel.AIRPODS_4 -> R.string.model_airpods_4
        AppleAudioModel.AIRPODS_4_ANC -> R.string.model_airpods_4_anc
        AppleAudioModel.AIRPODS_5 -> R.string.model_airpods_5
        AppleAudioModel.PRO_1 -> R.string.model_pro_1
        AppleAudioModel.PRO_2_LIGHTNING -> R.string.model_pro_2_lightning
        AppleAudioModel.PRO_2_USB_C -> R.string.model_pro_2_usb_c
        AppleAudioModel.PRO_3 -> R.string.model_pro_3
        AppleAudioModel.MAX_LIGHTNING -> R.string.model_max_lightning
        AppleAudioModel.MAX_USB_C -> R.string.model_max_usb_c
        AppleAudioModel.MAX_2 -> R.string.model_max_2
        else -> R.string.model_unknown
    }

val BatterySlot.label: Int
    get() = when (this) {
        BatterySlot.LEFT -> R.string.earbud_left
        BatterySlot.RIGHT -> R.string.earbud_right
        BatterySlot.CASE -> R.string.charging_case
        BatterySlot.SINGLE -> R.string.headphones
    }
