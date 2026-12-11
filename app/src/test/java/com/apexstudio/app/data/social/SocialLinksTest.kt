package com.apexstudio.app.data.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialLinksTest {

    @Test fun defaultsCoverAllCards() {
        val keys = SocialLinks.defaults.map { it.key }
        assertEquals(
            listOf("whatsapp", "facebook", "youtube", "discord",
                "gumroad", "instagram", "threads"),
            keys
        )
        assertTrue(SocialLinks.defaults.all { it.isReady })
    }

    @Test fun consoleOverrideWins() {
        val merged = SocialLinks.merge(
            mapOf("discord" to "https://discord.gg/example")
        )
        assertEquals(
            "https://discord.gg/example",
            merged.first { it.key == "discord" }.url
        )
        // Untouched links keep their defaults.
        assertEquals(
            SocialLinks.defaults.first { it.key == "youtube" }.url,
            merged.first { it.key == "youtube" }.url
        )
    }

    @Test fun blankOrUnsafeOverrideKeepsDefault() {
        val merged = SocialLinks.merge(
            mapOf("whatsapp" to "  ", "youtube" to "http://insecure.example")
        )
        assertEquals(
            SocialLinks.defaults.first { it.key == "whatsapp" }.url,
            merged.first { it.key == "whatsapp" }.url
        )
        assertEquals(
            SocialLinks.defaults.first { it.key == "youtube" }.url,
            merged.first { it.key == "youtube" }.url
        )
    }
}
