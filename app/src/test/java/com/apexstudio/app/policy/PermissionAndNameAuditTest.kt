package com.apexstudio.app.policy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Data-safety contract guards: the manifest must never request
 * phone-state / call-log / all-packages permissions, and user-facing
 * look names use "Laghari" (never the old "Lakha" display name).
 * Internal ids keep their historical spelling for saved-project
 * compatibility, so only display-name literals are checked.
 */
class PermissionAndNameAuditTest {

    private fun mainRoot(): File = listOf(
        File("app/src/main"),
        File("src/main")
    ).firstOrNull { it.isDirectory }
        ?: error("src/main not found from ${File(".").absolutePath}")

    @Test
    fun `manifest never requests phone state call log or all packages`() {
        val manifest = File(mainRoot(), "AndroidManifest.xml").readText()
        assertFalse(manifest.contains("READ_PHONE_STATE"))
        assertFalse(manifest.contains("READ_CALL_LOG"))
        assertFalse(manifest.contains("QUERY_ALL_PACKAGES"))
    }

    @Test
    fun `filter manifest display names say Laghari not Lakha`() {
        val manifest = File(mainRoot(), "assets/luts/filter_manifest.json").readText()
        assertFalse(
            "display name still says Lakha",
            Regex(""""name":\s*"Lakha""").containsMatchIn(manifest)
        )
        assertTrue(manifest.contains("\"name\": \"Laghari Pack\""))
    }
}
