package com.jia.academy.app.learning

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class PendingCommitmentSessionStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun clearPreferences() {
        context.getSharedPreferences("jia_pending_commitment_sessions", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun pendingSessionSurvivesStoreRecreationAndIsScopedToItsLearner() {
        val store = PendingCommitmentSessionStore(context)
        val pending = PendingCommitmentSession(UUID.randomUUID().toString(), 45, "Asia/Kolkata")

        assertTrue(store.save("learner-a", pending))
        val restored = PendingCommitmentSessionStore(context).load("learner-a")

        assertEquals(pending, restored)
        assertNull(store.load("learner-b"))
    }

    @Test
    fun clearRemovesOnlyTheSelectedLearnersPendingSession() {
        val store = PendingCommitmentSessionStore(context)
        val first = PendingCommitmentSession(UUID.randomUUID().toString(), 30, "UTC")
        val second = PendingCommitmentSession(UUID.randomUUID().toString(), 60, "Europe/Berlin")
        store.save("learner-a", first)
        store.save("learner-b", second)

        assertTrue(store.clear("learner-a"))

        assertNull(store.load("learner-a"))
        assertEquals(second, store.load("learner-b"))
    }

    @Test
    fun blankLearnerIdentityCannotPersistOrReadASharedSession() {
        val store = PendingCommitmentSessionStore(context)
        val pending = PendingCommitmentSession(UUID.randomUUID().toString(), 30, "UTC")

        assertFalse(store.save(null, pending))
        assertNull(store.load(" "))
        assertFalse(store.clear(null))
    }
}
