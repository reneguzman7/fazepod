package dev.fazepod.protocol

import dev.fazepod.model.NoiseControlMode.*
import org.junit.Assert.*
import org.junit.Test

class ModeKeeperTest {
    private val keeper = ModeKeeper()

    @Test fun restoresTheModeAfterPuttingAnEarbudBack() {
        assertNull(keeper.update(2, TRANSPARENCY, 0))
        assertNull(keeper.update(1, TRANSPARENCY, 10_000))
        assertNull(keeper.update(1, ADAPTIVE, 11_500))
        assertEquals(TRANSPARENCY, keeper.update(2, ADAPTIVE, 20_000))
        assertNull(keeper.update(2, ADAPTIVE, 21_000)) // Asked once.
    }

    @Test fun alsoWhenTheChangeComesAfterwards() {
        keeper.update(2, TRANSPARENCY, 0)
        keeper.update(1, TRANSPARENCY, 10_000)
        assertNull(keeper.update(2, TRANSPARENCY, 20_000))
        assertEquals(TRANSPARENCY, keeper.update(2, ADAPTIVE, 21_500))
    }

    @Test fun respectsChangesMadeByTheUser() {
        keeper.update(2, TRANSPARENCY, 0)
        assertNull(keeper.update(2, ANC, 5_000))
        keeper.update(1, ANC, 10_000)
        assertNull(keeper.update(1, TRANSPARENCY, 20_000)) // Stem press while one is out.
        assertNull(keeper.update(2, TRANSPARENCY, 30_000))
        assertNull(keeper.update(2, ANC, 40_000))
    }

    @Test fun keepsAChoiceMadeWhileOneIsOut() {
        keeper.update(2, TRANSPARENCY, 0)
        keeper.update(1, TRANSPARENCY, 10_000)
        keeper.chosen(ADAPTIVE)
        keeper.update(1, ADAPTIVE, 11_000)
        assertEquals(ADAPTIVE, keeper.update(2, TRANSPARENCY, 20_000))
    }

    @Test fun forgetsEverythingWithTheSession() {
        keeper.update(2, TRANSPARENCY, 0)
        keeper.update(1, TRANSPARENCY, 1_000)
        keeper.update(null, null, 2_000)
        assertNull(keeper.update(2, ADAPTIVE, 3_000))
    }
}
