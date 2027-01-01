package com.apexstudio.app.ui.screens.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminSupportLinksTest {

    @Test
    fun all_containsNoPlaceholderTelegramOrFakeSubtitle() {
        val links = AdminSupportLinks.all()
        assertTrue(links.isNotEmpty())
        assertTrue(links.none { it.key.equals("telegram", ignoreCase = true) })
        assertTrue(links.none { it.url.contains("t.me/apexstudio", ignoreCase = true) })
        assertFalse(links.any { it.subtitle.contains("placeholder", ignoreCase = true) })
        assertTrue(links.all { it.url.startsWith("https://") })
    }
}
