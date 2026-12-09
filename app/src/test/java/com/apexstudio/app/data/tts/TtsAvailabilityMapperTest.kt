package com.apexstudio.app.data.tts

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsAvailabilityMapperTest {

    @Test
    fun `available codes map to Available`() {
        // LANG_AVAILABLE, LANG_COUNTRY_AVAILABLE, LANG_VAR_AVAILABLE,
        // LANG_COUNTRY_VAR_AVAILABLE
        for (code in listOf(0, 1, 2, 3)) {
            assertEquals("code $code", TtsAvailability.Available, TtsAvailabilityMapper.map(code))
        }
    }

    @Test
    fun `missing data code maps to MissingData`() {
        assertEquals(TtsAvailability.MissingData, TtsAvailabilityMapper.map(-1))
    }

    @Test
    fun `not supported code maps to NotSupported`() {
        assertEquals(TtsAvailability.NotSupported, TtsAvailabilityMapper.map(-2))
    }

    @Test
    fun `unknown codes map to Unknown`() {
        assertEquals(TtsAvailability.Unknown, TtsAvailabilityMapper.map(99))
        assertEquals(TtsAvailability.Unknown, TtsAvailabilityMapper.map(-99))
    }
}
