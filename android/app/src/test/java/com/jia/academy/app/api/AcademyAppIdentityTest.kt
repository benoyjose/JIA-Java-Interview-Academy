package com.jia.academy.app.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AcademyAppIdentityTest {
    @Test
    fun omitsIdentityUntilExplicitlyEnabledForARegisteredBuild() {
        assertEquals(emptyMap<String, String>(), AcademyAppIdentity.headers(
            enabled = false,
            appCode = "JIA_ANDROID",
            applicationId = "com.jia.academy.app"
        ))
    }

    @Test
    fun emitsCompleteImmutableAndroidIdentityWhenEnabled() {
        assertEquals(
            mapOf(
                "X-Academy-App" to "JIA_ANDROID",
                "X-Academy-Platform" to "ANDROID",
                "X-Academy-Application-Id" to "com.jia.academy.app"
            ),
            AcademyAppIdentity.headers(
                enabled = true,
                appCode = "JIA_ANDROID",
                applicationId = "com.jia.academy.app"
            )
        )
    }

    @Test
    fun rejectsMalformedOrMissingRegistrationValues() {
        assertThrows(IllegalArgumentException::class.java) {
            AcademyAppIdentity.headers(true, "../tenant", "com.jia.academy.app")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AcademyAppIdentity.headers(true, "JIA_ANDROID", "")
        }
    }
}
