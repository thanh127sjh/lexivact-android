package com.lexivact.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsVoiceSelectorTest {

    private val sampleVoices = listOf(
        RawTtsVoiceSpec(
            name = "vi-vn-local",
            language = "vi",
            country = "VN",
            localeTag = "vi-VN",
            isNetworkRequired = false,
            quality = 400,
            isNotInstalled = false
        ),
        RawTtsVoiceSpec(
            name = "en-us-uninstalled",
            language = "en",
            country = "US",
            localeTag = "en-US",
            isNetworkRequired = false,
            quality = 500,
            isNotInstalled = true
        ),
        RawTtsVoiceSpec(
            name = "en-us-network",
            language = "en",
            country = "US",
            localeTag = "en-US",
            isNetworkRequired = true,
            quality = 500,
            isNotInstalled = false
        ),
        RawTtsVoiceSpec(
            name = "en-gb-offline-std",
            language = "en",
            country = "GB",
            localeTag = "en-GB",
            isNetworkRequired = false,
            quality = 300,
            isNotInstalled = false
        ),
        RawTtsVoiceSpec(
            name = "en-us-offline-high",
            language = "en",
            country = "US",
            localeTag = "en-US",
            isNetworkRequired = false,
            quality = 400,
            isNotInstalled = false
        ),
        RawTtsVoiceSpec(
            name = "en-gb-offline-high",
            language = "en",
            country = "GB",
            localeTag = "en-GB",
            isNetworkRequired = false,
            quality = 400,
            isNotInstalled = false
        )
    )

    @Test
    fun rankAndFormatVoices_filtersNonEnglishAndUninstalledAndPrioritizesOffline() {
        val rankedAuto = TtsVoiceSelector.rankAndFormatVoices(sampleVoices, TtsAccentPreference.AUTO)
        assertEquals(
            listOf("en-us-offline-high", "en-gb-offline-high", "en-gb-offline-std", "en-us-network"),
            rankedAuto.map { it.name }
        )
        assertTrue(rankedAuto[0].displayLabel.contains("Anh - Mỹ (US)"))
        assertTrue(rankedAuto[0].displayLabel.contains("Offline"))
        assertTrue(rankedAuto[0].displayLabel.contains("Cao"))
        assertTrue(rankedAuto[1].displayLabel.contains("#1"))
        assertTrue(rankedAuto[2].displayLabel.contains("#2"))
        assertTrue(rankedAuto[3].displayLabel.contains("Mạng"))
    }

    @Test
    fun rankAndFormatVoices_respectsUkAndUsAccentPreferences() {
        val rankedUk = TtsVoiceSelector.rankAndFormatVoices(sampleVoices, TtsAccentPreference.UK)
        assertEquals("en-gb-offline-high", rankedUk.first().name)
        assertEquals("GB", rankedUk.first().countryCode)

        val rankedUs = TtsVoiceSelector.rankAndFormatVoices(sampleVoices, TtsAccentPreference.US)
        assertEquals("en-us-offline-high", rankedUs.first().name)
        assertEquals("US", rankedUs.first().countryCode)
    }

    @Test
    fun pickBestVoice_keepsCompatibleSavedVoiceAndFallsBackWhenAccentChanges() {
        val rankedAuto = TtsVoiceSelector.rankAndFormatVoices(sampleVoices, TtsAccentPreference.AUTO)
        assertEquals(
            "en-gb-offline-std",
            TtsVoiceSelector.pickBestVoice(rankedAuto, "en-gb-offline-std", TtsAccentPreference.AUTO)?.name
        )

        val rankedUs = TtsVoiceSelector.rankAndFormatVoices(sampleVoices, TtsAccentPreference.US)
        assertEquals(
            "en-us-offline-high",
            TtsVoiceSelector.pickBestVoice(rankedUs, "en-gb-offline-std", TtsAccentPreference.US)?.name
        )

        assertNull(TtsVoiceSelector.pickBestVoice(emptyList(), "en-us-offline-high", TtsAccentPreference.AUTO))
    }
}
