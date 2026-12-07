package com.jia.academy.app.learning

import androidx.work.ExistingWorkPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class LearnerSyncSchedulingPolicyTest {
    @Test
    fun schedulerUsesKeepToAvoidAppendingRedundantQueueDrainers() {
        assertEquals(ExistingWorkPolicy.KEEP, LearnerSyncSchedulingPolicy.existingWorkPolicy)
    }
}
