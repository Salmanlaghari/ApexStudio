package com.apexstudio.app.data.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewQualityOptionsTest {

    @Test
    fun lowEndOffLegacyChoices() {
        assertEquals(listOf("Auto", "High", "Balanced"), PreviewQualityOptions.options(lowEndMode = false))
    }

    @Test
    fun lowEndOnExplicitChoices() {
        assertEquals(listOf("Auto", "720P", "540P"), PreviewQualityOptions.options(lowEndMode = true))
    }

    @Test
    fun storedValuesMapBetweenSpellings() {
        assertEquals("720P", PreviewQualityOptions.canonical("High", lowEndMode = true))
        assertEquals("540P", PreviewQualityOptions.canonical("Balanced", lowEndMode = true))
        assertEquals("High", PreviewQualityOptions.canonical("720P", lowEndMode = false))
        assertEquals("Balanced", PreviewQualityOptions.canonical("540P", lowEndMode = false))
        assertEquals("720P", PreviewQualityOptions.canonical("720P", lowEndMode = true))
        assertEquals("Auto", PreviewQualityOptions.canonical(null, lowEndMode = true))
        assertEquals("Auto", PreviewQualityOptions.canonical("Ultra", lowEndMode = true))
    }

    @Test
    fun everyOfferedValueIsValidStoredValue() {
        listOf(false, true).forEach { lowEnd ->
            PreviewQualityOptions.options(lowEnd).forEach { option ->
                assertTrue(
                    option,
                    option in setOf("Auto", "High", "Balanced", "720P", "540P")
                )
                assertEquals(option, PreviewQualityOptions.canonical(option, lowEnd))
            }
        }
    }
}