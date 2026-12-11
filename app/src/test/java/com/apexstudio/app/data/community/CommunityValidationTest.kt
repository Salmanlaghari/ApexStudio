package com.apexstudio.app.data.community

import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaGrade
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.data.megapack.MegaPresetIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityValidationTest {

    private fun look(id: String = "mine-1") = MegaPreset(
        id = id, name = "Warm Skin", category = MegaCategory.CCS,
        grade = MegaGrade(brightness = 0.05f, warmth = 0.1f), isUserImported = true
    )

    private fun item(payload: String, id: String = "abc-123") = CommunityItem(
        id = id, title = "Warm Skin", category = CommunityCategory.COLOUR.name,
        authorId = "user-1", authorName = "Creator", payloadJson = payload
    )

    @Test fun validUploadPasses() {
        val payload = MegaPresetIO.encode(listOf(look()))
        assertNull(CommunityValidation.uploadProblem("Warm Skin", "nice", "Creator", payload))
    }

    @Test fun blankTitleAndLongFieldsRejected() {
        val payload = MegaPresetIO.encode(listOf(look()))
        assertNotNull(CommunityValidation.uploadProblem("", "", "Creator", payload))
        assertNotNull(CommunityValidation.uploadProblem("x".repeat(61), "", "Creator", payload))
        assertNotNull(CommunityValidation.uploadProblem("Ok", "x".repeat(301), "Creator", payload))
        assertNotNull(CommunityValidation.uploadProblem("Ok", "", "", payload))
    }

    @Test fun foreignAndOversizedPayloadsRejected() {
        assertNotNull(CommunityValidation.payloadProblem("{\"hello\":\"world\"}"))
        assertNotNull(CommunityValidation.payloadProblem("not json"))
        val big = MegaPresetIO.encode(listOf(look().copy(description = "x".repeat(300_000))))
        assertNotNull(CommunityValidation.payloadProblem(big))
    }

    @Test fun multiPresetPayloadRejected() {
        val payload = MegaPresetIO.encode(listOf(look("a"), look("b")))
        assertNotNull(CommunityValidation.payloadProblem(payload))
    }

    @Test fun downloadRewritesIdAndNeverShadowsShipped() {
        // Even if an upload reuses a shipped preset's id, the downloaded
        // copy gets a fresh community id.
        val shipped = MegaPack.presets.first()
        val payload = MegaPresetIO.encode(listOf(look(id = shipped.id)))
        val preset = CommunityValidation.presetForDownload(item(payload))
        assertNotNull(preset)
        assertTrue(preset!!.id.startsWith("community-"))
        assertTrue(MegaPack.presets.none { it.id == preset.id })
        assertTrue(preset.isUserImported)
        assertEquals("Warm Skin", preset.name)
    }

    @Test fun brokenDownloadReturnsNull() {
        assertNull(CommunityValidation.presetForDownload(item("{\"format\":\"nope\"}")))
    }

    @Test fun categoryMappingCoversEveryMegaCategory() {
        MegaCategory.entries.forEach { mega ->
            val preset = MegaPreset(id = "x", name = "x", category = mega, grade = MegaGrade())
            assertEquals(mega, CommunityCategory.of(preset).mega)
        }
    }
}
