package com.apexstudio.app.data.packs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialMegaPackTest {

    @Test
    fun constants_arePinned() {
        assertEquals("apex-mega-pack", OfficialMegaPack.PACK_ID)
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1JI16tN1FCCy2DNm2daF5uUIrF9sxe9Km&export=download&confirm=t",
            OfficialMegaPack.PACK_URL
        )
        assertEquals(20771394L, OfficialMegaPack.PACK_SIZE_BYTES)
        assertEquals(
            "8009bc37ee1978c2994ddd4848addc127ce4e048a9c5a6558c1a440b168ae440",
            OfficialMegaPack.PACK_SHA256
        )
        assertEquals(592, OfficialMegaPack.FILTER_COUNT)
        assertEquals(125, OfficialMegaPack.TEMPLATE_COUNT)
        assertEquals("mega_cube_v1", OfficialMegaPack.PAYLOAD_TYPE)
        assertEquals("tpl_0001_beat_sync_01", OfficialMegaPack.FIRST_TEMPLATE_ID)
    }

    @Test
    fun remotePack_fields() {
        val pack = OfficialMegaPack.remotePack()

        assertEquals(OfficialMegaPack.PACK_ID, pack.id)
        assertEquals("Mega Pack", pack.name)
        assertEquals("592 filters and 125 templates.", pack.description)
        assertEquals("filters", pack.category)
        assertEquals(1, pack.version)
        assertEquals("1.0.0", pack.versionName)
        assertEquals(OfficialMegaPack.PACK_SIZE_BYTES, pack.sizeBytes)
        assertEquals(OfficialMegaPack.PACK_URL, pack.url)
        assertEquals(OfficialMegaPack.PACK_SHA256, pack.sha256)
        assertEquals("1.0.0", pack.minAppVersion)
        assertEquals("pack.json", pack.entry)
        assertEquals(592, pack.itemCount)
        assertEquals(OfficialMegaPack.PAYLOAD_TYPE, pack.payloadType)
        assertEquals("", pack.entrySha256)
        assertEquals("available", pack.status)
    }

    @Test
    fun sanitizeDisplay_removesBrands() {
        assertEquals("Laghari Look", OfficialMegaPack.sanitizeDisplay("Lakha CapCut Look"))
        assertEquals("style", OfficialMegaPack.sanitizeDisplay("Snapchat TikTok style"))
        assertEquals("My preset", OfficialMegaPack.sanitizeDisplay("My CapCut preset"))
        assertEquals("My preset", OfficialMegaPack.sanitizeDisplay("My Snapchat preset"))
        assertEquals("My preset", OfficialMegaPack.sanitizeDisplay("My TikTok preset"))

        val sanitized = OfficialMegaPack.sanitizeDisplay(
            "Lakha capcut SNAPCHAT tiktok preset"
        )
        assertEquals("Laghari preset", sanitized)
        assertFalse(sanitized.contains("CapCut", ignoreCase = true))
        assertFalse(sanitized.contains("Snapchat", ignoreCase = true))
        assertFalse(sanitized.contains("TikTok", ignoreCase = true))
        assertFalse(sanitized.contains("Lakha", ignoreCase = true))
        assertTrue(sanitized.contains("Laghari"))
    }

    @Test
    fun sanitizeDisplay_replacesLakhaCaseInsensitively() {
        assertEquals("Laghari", OfficialMegaPack.sanitizeDisplay("Lakha"))
        assertEquals("Laghari", OfficialMegaPack.sanitizeDisplay("lakha"))
        assertEquals("Laghari", OfficialMegaPack.sanitizeDisplay("LAKHA"))
        assertEquals("Laghari vibes", OfficialMegaPack.sanitizeDisplay("lakha vibes"))
    }
}
