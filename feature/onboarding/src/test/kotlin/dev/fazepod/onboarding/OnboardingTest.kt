package dev.fazepod.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    private fun action(
        step: OnboardingStep,
        granted: Boolean = false,
        associated: Boolean = false,
        supported: Boolean = true,
        exempt: Boolean = false,
    ) = mainAction(step, granted, associated, supported, exempt)

    @Test fun eachStepAsksForItsOwnPermission() {
        assertEquals(MainAction.GRANT_BLUETOOTH, action(OnboardingStep.BLUETOOTH))
        assertEquals(MainAction.ASSOCIATE, action(OnboardingStep.ASSOCIATION, granted = true))
        assertEquals(MainAction.BATTERY_SETTINGS, action(OnboardingStep.BATTERY))
    }

    @Test fun aSettledStepOnlyContinues() {
        assertEquals(MainAction.NEXT, action(OnboardingStep.BLUETOOTH, granted = true))
        assertEquals(MainAction.NEXT, action(OnboardingStep.ASSOCIATION, granted = true, associated = true))
        assertEquals(MainAction.NEXT, action(OnboardingStep.BATTERY, exempt = true))
    }

    @Test fun linkingNeedsBluetoothAndSupport() {
        assertEquals(MainAction.GRANT_BLUETOOTH, action(OnboardingStep.ASSOCIATION))
        assertEquals(MainAction.NEXT, action(OnboardingStep.ASSOCIATION, supported = false))
        assertEquals(MainAction.NEXT, action(OnboardingStep.ASSOCIATION, granted = true, supported = false))
    }

    @Test fun statusAppearsOnlyWhenThereIsSomethingToSay() {
        assertNull(status(OnboardingStep.BLUETOOTH, MainAction.GRANT_BLUETOOTH, true))
        assertNull(status(OnboardingStep.ASSOCIATION, MainAction.ASSOCIATE, true))
        assertNotNull(status(OnboardingStep.ASSOCIATION, MainAction.NEXT, false))
        assertNotNull(status(OnboardingStep.BATTERY, MainAction.NEXT, true))
    }

    @Test fun groupsBrandsThatShareSettings() {
        assertEquals(PhoneMaker.SAMSUNG, phoneMaker("samsung"))
        for (name in listOf("Xiaomi", "Redmi", "POCO")) assertEquals(PhoneMaker.XIAOMI, phoneMaker(name))
        for (name in listOf("OPPO", "realme", "OnePlus")) assertEquals(PhoneMaker.OPPO, phoneMaker(name))
        for (name in listOf("HUAWEI", "HONOR")) assertEquals(PhoneMaker.HUAWEI, phoneMaker(name))
        assertEquals(PhoneMaker.VIVO, phoneMaker("vivo"))
    }

    @Test fun plainAndroidIsGeneric() {
        for (name in listOf("Google", "motorola", "Sony", "", null)) assertEquals(PhoneMaker.GENERIC, phoneMaker(name))
    }

    @Test fun everyMakerHasShortSteps() {
        for (maker in PhoneMaker.entries) assertTrue(maker.steps.size in 1..3)
    }
}
