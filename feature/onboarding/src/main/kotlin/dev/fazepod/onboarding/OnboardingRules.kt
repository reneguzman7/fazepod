package dev.fazepod.onboarding

internal enum class MainAction { GRANT_BLUETOOTH, ASSOCIATE, BATTERY_SETTINGS, NEXT }

/** The only filled button. NEXT means that nothing is left to do in [step], so it cannot be skipped either. */
internal fun mainAction(
    step: OnboardingStep,
    bluetoothGranted: Boolean,
    associated: Boolean,
    associationSupported: Boolean,
    batteryExempt: Boolean,
): MainAction = when (step) {
    OnboardingStep.BLUETOOTH -> if (bluetoothGranted) MainAction.NEXT else MainAction.GRANT_BLUETOOTH
    OnboardingStep.ASSOCIATION -> when {
        !associationSupported || associated -> MainAction.NEXT
        // Android cannot link earbuds that FazePod is not allowed to see.
        !bluetoothGranted -> MainAction.GRANT_BLUETOOTH
        else -> MainAction.ASSOCIATE
    }
    OnboardingStep.BATTERY -> if (batteryExempt) MainAction.NEXT else MainAction.BATTERY_SETTINGS
}

/** What is already settled, or what is missing first. */
internal fun status(step: OnboardingStep, action: MainAction, associationSupported: Boolean): Int? = when (step) {
    OnboardingStep.BLUETOOTH -> R.string.bluetooth_done.takeIf { action == MainAction.NEXT }
    OnboardingStep.ASSOCIATION -> when {
        !associationSupported -> R.string.association_unsupported
        action == MainAction.NEXT -> R.string.association_done
        action == MainAction.GRANT_BLUETOOTH -> R.string.association_needs_bluetooth
        else -> null
    }
    OnboardingStep.BATTERY -> R.string.battery_done.takeIf { action == MainAction.NEXT }
}

internal val OnboardingStep.title: Int
    get() = when (this) {
        OnboardingStep.BLUETOOTH -> R.string.bluetooth_title
        OnboardingStep.ASSOCIATION -> R.string.association_title
        OnboardingStep.BATTERY -> R.string.battery_title
    }

internal val OnboardingStep.reason: Int
    get() = when (this) {
        OnboardingStep.BLUETOOTH -> R.string.bluetooth_reason
        OnboardingStep.ASSOCIATION -> R.string.association_reason
        OnboardingStep.BATTERY -> R.string.battery_reason
    }

internal val OnboardingStep.withoutIt: Int
    get() = when (this) {
        OnboardingStep.BLUETOOTH -> R.string.bluetooth_without
        OnboardingStep.ASSOCIATION -> R.string.association_without
        OnboardingStep.BATTERY -> R.string.battery_without
    }
