package dev.fazepod.popup

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import dev.fazepod.design.BatterySlot
import dev.fazepod.design.PodsColors
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.DeviceFamily
import dev.fazepod.design.R as Shared

/** The part of the product that a battery belongs to. The right earbud mirrors the left one. */
@Composable
internal fun Hardware(slot: BatterySlot, model: AppleAudioModel?, modifier: Modifier) {
    val drawing = when (slot) {
        BatterySlot.SINGLE -> Shared.drawable.ic_device_max
        BatterySlot.CASE -> Shared.drawable.ic_device_case
        BatterySlot.LEFT, BatterySlot.RIGHT ->
            if (model?.family == DeviceFamily.PRO) Shared.drawable.ic_device_bud_pro
            else Shared.drawable.ic_device_bud_classic
    }
    Icon(
        painterResource(drawing),
        contentDescription = null,
        modifier = if (slot == BatterySlot.RIGHT) modifier.scale(-1f, 1f) else modifier,
        tint = PodsColors.text,
    )
}
