package io.github.mangi.eta.agent.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetCompactionGateTest {
    @Test fun autoOnStoragePressureRunsSilently() {
        assertTrue(shouldRunBudgetCompaction(autoEnabled = true, manualAttempt = false,
            overflowPending = false, overHardInput = false, storageOver = true))
    }

    @Test fun autoOnNoPressureSkips() {
        assertFalse(shouldRunBudgetCompaction(autoEnabled = true, manualAttempt = false,
            overflowPending = false, overHardInput = false, storageOver = false))
    }

    @Test fun autoOffStoragePressureStaysOnPrompt() {
        assertFalse(shouldRunBudgetCompaction(autoEnabled = false, manualAttempt = false,
            overflowPending = false, overHardInput = false, storageOver = true))
    }

    @Test fun autoOffManualAttemptRuns() {
        assertTrue(shouldRunBudgetCompaction(autoEnabled = false, manualAttempt = true,
            overflowPending = false, overHardInput = false, storageOver = true))
    }

    @Test fun hardInputRunsWithAutoOn() {
        assertTrue(shouldRunBudgetCompaction(autoEnabled = true, manualAttempt = false,
            overflowPending = false, overHardInput = true, storageOver = false))
    }

    @Test fun overflowRunsWithAutoOn() {
        assertTrue(shouldRunBudgetCompaction(autoEnabled = true, manualAttempt = false,
            overflowPending = true, overHardInput = false, storageOver = false))
    }

    @Test fun autoOffNeverRunsWithoutManualAttempt() {
        assertFalse(shouldRunBudgetCompaction(autoEnabled = false, manualAttempt = false,
            overflowPending = true, overHardInput = true, storageOver = true))
    }
}
