package com.lexivact.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BuildSmokeTest {
    @Test
    fun appNamespaceAndApplicationIdMatchSpec() {
        val appNamespace = LexiVactApp::class.java.`package`?.name
        assertEquals("com.lexivact.app", appNamespace)
        assertEquals("com.lexivact.app", BuildConfig.APPLICATION_ID)
    }
}
