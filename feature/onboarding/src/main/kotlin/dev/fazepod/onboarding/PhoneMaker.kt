package dev.fazepod.onboarding

import java.util.Locale

/** Makers whose own battery settings can stop an app that Android would let run. */
internal enum class PhoneMaker { SAMSUNG, XIAOMI, OPPO, HUAWEI, VIVO, GENERIC }

/** [manufacturer] is Build.MANUFACTURER. Google Pixel is GENERIC because it follows plain Android. */
internal fun phoneMaker(manufacturer: String?): PhoneMaker = when (manufacturer?.trim()?.lowercase(Locale.ROOT)) {
    "samsung" -> PhoneMaker.SAMSUNG
    "xiaomi", "redmi", "poco" -> PhoneMaker.XIAOMI
    "oppo", "realme", "oneplus" -> PhoneMaker.OPPO
    "huawei", "honor" -> PhoneMaker.HUAWEI
    "vivo" -> PhoneMaker.VIVO
    else -> PhoneMaker.GENERIC
}

/** Short steps in order. They describe the option as well as naming it, because menus change between versions. */
internal val PhoneMaker.steps: List<Int>
    get() = when (this) {
        PhoneMaker.SAMSUNG -> listOf(R.string.guide_samsung_1, R.string.guide_samsung_2)
        PhoneMaker.XIAOMI -> listOf(R.string.guide_xiaomi_1, R.string.guide_xiaomi_2)
        PhoneMaker.OPPO -> listOf(R.string.guide_oppo_1, R.string.guide_oppo_2)
        PhoneMaker.HUAWEI -> listOf(R.string.guide_huawei_1, R.string.guide_huawei_2)
        PhoneMaker.VIVO -> listOf(R.string.guide_vivo_1, R.string.guide_vivo_2)
        PhoneMaker.GENERIC -> listOf(R.string.guide_generic_1, R.string.guide_generic_2)
    }
