package com.jia.academy.app.api

import com.jia.academy.app.BuildConfig

/**
 * Supplies the immutable app identity used by the server registry.
 * It remains disabled until the exact package/app-code tuple is registered and activated.
 */
object AcademyAppIdentity {
    fun headers(
        enabled: Boolean = BuildConfig.JIA_APP_IDENTITY_ENABLED,
        appCode: String = BuildConfig.JIA_APP_CODE,
        applicationId: String = BuildConfig.APPLICATION_ID
    ): Map<String, String> {
        if (!enabled) return emptyMap()
        require(appCode.matches(Regex("[A-Z][A-Z0-9_]{2,39}"))) {
            "JIA_APP_CODE must match an active academy app registration"
        }
        require(applicationId.isNotBlank() && applicationId.length <= 255) {
            "Android application ID must match an active academy app registration"
        }
        return mapOf(
            "X-Academy-App" to appCode,
            "X-Academy-Platform" to "ANDROID",
            "X-Academy-Application-Id" to applicationId
        )
    }
}
