package dev.fazepod.popup

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.ConnectionPhase

/** Keep fresh BLE deciles until the corresponding component reports an exact level. */
fun PopupData.withReadings(session: AirPodsState, ble: AirPodsState?): PopupData {
    if (preview) return this
    if (session.phase != ConnectionPhase.CONNECTED) return copy(batteries = ble ?: session, nearby = true)
    // Another pair nearby must not add its single battery to earbuds, or the reverse.
    val near = ble?.takeIf {
        val ours = session.overEar()
        val theirs = it.overEar()
        ours == null || theirs == null || ours == theirs
    }
    // A case with its lid open advertises its level, which is newer than one it reported earlier.
    val case = near?.caseBattery.takeIf { session.caseBattery == null || session.caseRemembered }
    return copy(
        batteries = session.copy(
            model = session.model ?: near?.model,
            left = session.left ?: near?.left,
            right = session.right ?: near?.right,
            caseBattery = case ?: session.caseBattery,
            single = session.single ?: near?.single,
            caseRemembered = session.caseRemembered && case == null,
        ),
        nearby = false,
    )
}

/** An uncatalogued model only shows its kind through its batteries. Null when nothing tells. */
private fun AirPodsState.overEar(): Boolean? = when {
    single != null || model?.isSingleUnit == true -> true
    left != null || right != null || caseBattery != null -> false
    model == null || model == AppleAudioModel.UNKNOWN -> null
    else -> false
}
