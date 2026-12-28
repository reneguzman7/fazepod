package dev.fazepod.onboarding

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.fazepod.design.PodsColors

enum class OnboardingStep { BLUETOOTH, ASSOCIATION, BATTERY }

/** Hosted inside FazePodTheme with the window insets already applied. */
@Composable
fun OnboardingScreen(
    step: OnboardingStep,
    bluetoothGranted: Boolean,
    associated: Boolean,
    associationSupported: Boolean,
    batteryExempt: Boolean,
    onGrantBluetooth: () -> Unit,
    onAssociate: () -> Unit,
    onBatterySettings: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val action = mainAction(step, bluetoothGranted, associated, associationSupported, batteryExempt)
    val last = step == OnboardingStep.entries.last()
    val settled = action == MainAction.NEXT && (step != OnboardingStep.ASSOCIATION || associated)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // In landscape or with large text the buttons would leave no room for the explanation, so everything scrolls.
        val roomy = maxHeight >= 440.dp * LocalDensity.current.fontScale
        // A new step starts at the top.
        key(step) {
            val scroll = rememberScrollState()
            Column((if (roomy) Modifier else Modifier.verticalScroll(scroll)).fillMaxSize().padding(24.dp)) {
                Progress(step)
                Column(if (roomy) Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll) else Modifier) {
                    Spacer(Modifier.height(32.dp))
                    Text(stringResource(step.title), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(step.reason), color = PodsColors.muted,
                        style = MaterialTheme.typography.bodyLarge)
                    status(step, action, associationSupported)?.let { text ->
                        Spacer(Modifier.height(20.dp))
                        Text(stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = if (settled) PodsColors.accent else PodsColors.muted)
                    }
                    if (step == OnboardingStep.BATTERY && !batteryExempt) Guide(phoneMaker(Build.MANUFACTURER))
                    Spacer(Modifier.height(24.dp))
                }
                if (action != MainAction.NEXT) {
                    Text(stringResource(step.withoutIt), color = PodsColors.muted,
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                }
                Button(
                    onClick = when (action) {
                        MainAction.GRANT_BLUETOOTH -> onGrantBluetooth
                        MainAction.ASSOCIATE -> onAssociate
                        MainAction.BATTERY_SETTINGS -> onBatterySettings
                        MainAction.NEXT -> onNext
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(stringResource(when (action) {
                        MainAction.GRANT_BLUETOOTH -> R.string.allow_bluetooth
                        MainAction.ASSOCIATE -> R.string.link_airpods
                        MainAction.BATTERY_SETTINGS -> R.string.open_battery_settings
                        MainAction.NEXT -> if (last) R.string.finish else R.string.next
                    }))
                }
                if (action != MainAction.NEXT) {
                    TextButton(onSkip, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(if (last) R.string.finish_without else R.string.skip))
                    }
                }
            }
        }
    }
}

@Composable
private fun Progress(step: OnboardingStep) {
    val steps = OnboardingStep.entries
    Text(stringResource(R.string.progress, step.ordinal + 1, steps.size), color = PodsColors.muted,
        style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEach {
            Box(Modifier.weight(1f).height(4.dp).background(
                if (it <= step) PodsColors.accent else PodsColors.control, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun Guide(maker: PhoneMaker) {
    Spacer(Modifier.height(20.dp))
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = PodsColors.card,
        contentColor = PodsColors.text,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.guide_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            maker.steps.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            if (maker != PhoneMaker.GENERIC) {
                Text(stringResource(R.string.guide_note), color = PodsColors.muted,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
