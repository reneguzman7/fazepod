package dev.fazepod.media

import org.junit.Assert.*
import org.junit.Test

class PauseTest {
    @Test fun manualPauseAndLostSession() {
        val policy = PausePolicy()
        assertNull(policy.update(2, true, true, 0))
        assertNull(policy.update(1, false, true, 1))
        assertNull(policy.update(2, false, true, 800))
        assertEquals(127, policy.update(1, true, true, 900))
        assertEquals(126, policy.update(2, false, true, 2000))
        policy.update(1, true, true, 3000)
        policy.update(null, false, true, 3100)
        assertNull(policy.update(2, false, true, 5000))
    }

    @Test fun disabledAndExpiredResume() {
        for (resume in listOf(false, true)) {
            val policy = PausePolicy()
            policy.update(2, true, resume, 0)
            assertEquals(127, policy.update(1, true, resume, 500))
            assertNull(policy.update(2, false, true, if (resume) 31000 else 2000))
        }
    }
}
