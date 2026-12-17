package com.darkwisp.app

import org.junit.Assert.*
import org.junit.Test

class CrashLoopStateTest {
    @Test fun twoRapidCrashesLatchRecovery() {
        val first = CrashLoopState().afterCrash(241, 1000)
        assertFalse(first.shouldRecover(241))
        assertTrue(first.afterCrash(241, 2000).shouldRecover(241))
    }

    @Test fun isolatedCrashesAndClockRollbackDoNotLatch() {
        val first = CrashLoopState().afterCrash(241, 1000)
        assertFalse(first.afterCrash(241, 1000 + CrashLoopState.WINDOW_MS + 1).shouldRecover(241))
        assertFalse(first.afterCrash(241, 999).shouldRecover(241))
    }

    @Test fun recoveryPersistsUntilExplicitRetryOrUpdate() {
        val latched = CrashLoopState().afterCrash(241, 1000).afterCrash(241, 2000)
        assertEquals(latched, latched.afterCrash(241, 9999999))
        assertFalse(latched.shouldRecover(242))
        assertFalse(latched.afterCrash(242, 3000).shouldRecover(242))
        val retry = latched.afterRetry(241, 1000000)
        assertFalse(retry.shouldRecover(241))
        assertTrue(retry.afterCrash(241, 1000001).shouldRecover(241))
        assertFalse(retry.afterCrash(241, 1000000 + CrashLoopState.WINDOW_MS + 1).shouldRecover(241))
    }
}
