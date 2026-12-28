package dev.fazepod.design

import android.content.Context
import dev.fazepod.model.BatteryLevel

/**
 * One phrase for a screen reader, such as "Left about 80% charging". Symbols like ≈ are often skipped. [remembered]
 * comes from [isRemembered].
 */
fun Context.spokenBattery(slot: BatterySlot, level: BatteryLevel?, remembered: Boolean = false): String {
    val name = getString(slot.label)
    val spoken = when {
        level == null -> getString(R.string.spoken_unknown, name)
        level.approximate -> getString(R.string.spoken_estimate, name, level.percent)
        else -> getString(R.string.spoken_level, name, level.percent)
    }
    return when {
        level != null && remembered -> getString(R.string.spoken_last_known, spoken)
        level?.charging == true -> getString(R.string.spoken_charging, spoken)
        else -> spoken
    }
}

/** The same marks everywhere. ≈ is an estimate and a dash means no reading. */
fun levelText(level: BatteryLevel?, percent: Boolean = true): String = when (level) {
    null -> "—"
    else -> (if (level.approximate) "≈" else "") + level.percent + (if (percent) "%" else "")
}
