package dev.fazepod.app

import android.content.Context
import android.content.SharedPreferences
import dev.fazepod.model.Appearance
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.system.defaultCycle

/** Choices that belong to the app itself. The session and the popup keep their own. */
class AppPreferences(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("app", Context.MODE_PRIVATE))

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(value) = prefs.edit().putBoolean("onboarded", value).apply()

    var tileCycle: List<NoiseControlMode>
        get() = decodeCycle(prefs.getString("tile_cycle", null))
        set(value) = prefs.edit().putString("tile_cycle", encodeCycle(value)).apply()

    var appearance: Appearance
        get() = Appearance.entries.find { it.name == prefs.getString("appearance", null) } ?: Appearance.DARK
        set(value) = prefs.edit().putString("appearance", value.name).apply()
}

internal fun encodeCycle(cycle: List<NoiseControlMode>): String = cycle.joinToString(",") { it.name }

/** Unknown names are skipped. A tile needs two modes to change between, so anything shorter is the default. */
internal fun decodeCycle(text: String?): List<NoiseControlMode> {
    val names = text.orEmpty().split(",")
    val cycle = NoiseControlMode.entries.filter { it.name in names }
    return if (cycle.size < 2) defaultCycle else cycle
}
