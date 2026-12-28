package dev.fazepod.widgets

import dev.fazepod.design.BatterySlot
import dev.fazepod.design.batterySlots
import dev.fazepod.design.noiseModes
import dev.fazepod.model.*

/** Everything a widget can show. [device] only tells whether two snapshots are about the same earbuds. */
internal data class WidgetSnapshot(
    val device: Int? = null,
    val simulated: Boolean = false,
    val connected: Boolean = false,
    /** The current session accepts noise control. */
    val control: Boolean = false,
    val model: AppleAudioModel? = null,
    val name: String? = null,
    val left: BatteryLevel? = null,
    val right: BatteryLevel? = null,
    val case: BatteryLevel? = null,
    /** [case] is the last value that the case reported, not a live one. */
    val caseRemembered: Boolean = false,
    val single: BatteryLevel? = null,
    /** Only what the earbuds reported, never a request on its way. */
    val mode: NoiseControlMode? = null,
) {
    /** Lets the widget reuse the rules that every other surface follows. */
    val readings: AirPodsState
        get() = AirPodsState(
            left = left, right = right, caseBattery = case, single = single, caseRemembered = caseRemembered,
        )

    val slots: List<BatterySlot> get() = batterySlots(model, readings)

    /** Empty hides the buttons. */
    val modes: List<NoiseControlMode> get() = if (connected && control) noiseModes(model, mode) else emptyList()
}

/**
 * [state] wins while it knows any level. Otherwise the last levels of the same earbuds stay, not connected and
 * without the charging mark, which would be out of date.
 */
internal fun widgetSnapshot(
    state: AirPodsState,
    model: AppleAudioModel?,
    capabilities: TransportCapabilities,
    device: Int?,
    name: String?,
    simulated: Boolean,
    previous: WidgetSnapshot,
): WidgetSnapshot {
    val same = previous.takeIf { it.device == device && it.simulated == simulated }
    val connected = state.phase == ConnectionPhase.CONNECTED
    val fresh = connected || listOf(state.left, state.right, state.caseBattery, state.single).any { it != null }
    // A nearby pair may be somebody else's, so its model only counts when nothing better is known.
    val models = listOfNotNull(state.model.takeIf { connected }, model, state.model, same?.model)
    val kept = if (fresh) null else same
    return WidgetSnapshot(
        device = device,
        simulated = simulated,
        connected = connected,
        control = connected && capabilities == TransportCapabilities.FullAapControl,
        model = models.firstOrNull { it != AppleAudioModel.UNKNOWN } ?: models.firstOrNull(),
        name = name ?: same?.name,
        left = state.left ?: kept?.left?.copy(charging = null),
        right = state.right ?: kept?.right?.copy(charging = null),
        case = state.caseBattery ?: kept?.case?.copy(charging = null),
        caseRemembered = if (state.caseBattery != null) state.caseRemembered else kept?.caseRemembered == true,
        single = state.single ?: kept?.single?.copy(charging = null),
        mode = state.noise.takeIf { connected },
    )
}

/** Change it with the fields, so that an older snapshot is dropped instead of misread. */
private const val FORMAT = "2"
private const val LINES = 13

/** One value per line, the free text last. Names instead of resource ids, which change between builds. */
internal fun WidgetSnapshot.encode(): String = listOf(
    FORMAT, device?.toString().orEmpty(), simulated.toString(), connected.toString(), control.toString(),
    model?.name.orEmpty(), encode(left), encode(right), encode(case), caseRemembered.toString(), encode(single),
    mode?.name.orEmpty(), name.orEmpty().replace('\n', ' '),
).joinToString("\n")

/** Null for anything this version did not write. A model or mode that no longer exists is only left out. */
internal fun decodeSnapshot(text: String?): WidgetSnapshot? {
    val lines = text?.split('\n')?.takeIf { it.size == LINES && it[0] == FORMAT } ?: return null
    return WidgetSnapshot(
        device = lines[1].toIntOrNull(),
        simulated = lines[2].toBoolean(),
        connected = lines[3].toBoolean(),
        control = lines[4].toBoolean(),
        model = AppleAudioModel.entries.find { it.name == lines[5] },
        left = decodeLevel(lines[6]),
        right = decodeLevel(lines[7]),
        case = decodeLevel(lines[8]),
        caseRemembered = lines[9].toBoolean(),
        single = decodeLevel(lines[10]),
        mode = NoiseControlMode.entries.find { it.name == lines[11] },
        name = lines[12].ifEmpty { null },
    )
}

private fun encode(level: BatteryLevel?): String =
    if (level == null) "" else "${level.percent},${level.charging ?: ""},${level.approximate}"

private fun decodeLevel(text: String): BatteryLevel? {
    val parts = text.split(',').takeIf { it.size == 3 } ?: return null
    val percent = parts[0].toIntOrNull()?.takeIf { it in 0..100 } ?: return null
    return BatteryLevel(percent, parts[1].toBooleanStrictOrNull(), parts[2].toBoolean())
}
