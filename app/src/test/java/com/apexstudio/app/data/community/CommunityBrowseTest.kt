package com.apexstudio.app.data.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Browse filtering/sorting + load-error mapping.
 *
 * Regression context (11 Dec 2026): Browse combined
 * whereEqualTo("status","APPROVED") with a server-side
 * orderBy("createdAtMs"), which needs a composite Firestore index.
 * Without it the query failed and the failure was swallowed into an
 * empty list, so an APPROVED seeded item ("Honey Sun") never showed
 * and the UI claimed "Nothing here yet". The query is now
 * equality-only and sorting/filtering happens here, on the device.
 */
class CommunityBrowseTest {

    private fun item(
        id: String,
        category: CommunityCategory = CommunityCategory.COLOUR,
        authorId: String = "apexstudio-official",
        createdAtMs: Long = 0L,
        title: String = id
    ) = CommunityItem(
        id = id,
        title = title,
        category = category.name,
        authorId = authorId,
        authorName = "ApexStudio",
        payloadJson = "{}",
        createdAtMs = createdAtMs,
        status = CommunityStatus.APPROVED.name
    )

    @Test fun approvedColourItemShowsUnderAll() {
        val honeySun = item("honey", createdAtMs = 1796971203397L, title = "Honey Sun")
        val result = CommunityBrowse.filterAndSort(
            listOf(honeySun), category = null, query = "", blockedAuthorIds = emptySet()
        )
        assertEquals(listOf("honey"), result.map { it.id })
    }

    @Test fun newestFirstWithoutServerOrderBy() {
        val result = CommunityBrowse.filterAndSort(
            listOf(item("old", createdAtMs = 100), item("new", createdAtMs = 300),
                item("mid", createdAtMs = 200)),
            category = null, query = "", blockedAuthorIds = emptySet()
        )
        assertEquals(listOf("new", "mid", "old"), result.map { it.id })
    }

    @Test fun categoryAndSearchAndBlockedFilters() {
        val items = listOf(
            item("colour", CommunityCategory.COLOUR, title = "Honey Sun"),
            item("fx", CommunityCategory.EFFECTS, title = "Zoom Punch"),
            item("blocked", CommunityCategory.COLOUR, authorId = "bad-actor", title = "Honey Spam")
        )
        assertEquals(
            listOf("colour"),
            CommunityBrowse.filterAndSort(items, CommunityCategory.COLOUR, "", setOf("bad-actor"))
                .map { it.id }
        )
        assertEquals(
            listOf("fx"),
            CommunityBrowse.filterAndSort(items, null, "zoom", emptySet()).map { it.id }
        )
        assertTrue(
            CommunityBrowse.filterAndSort(items, CommunityCategory.TEXT, "", emptySet()).isEmpty()
        )
    }

    @Test fun templatesChipIsUmbrellaForAllPresetTypes() {
        // No upload path creates TEMPLATES-category items (see
        // CommunityBrowse), so the Templates chip shows every preset
        // type instead of being permanently empty.
        val items = listOf(
            item("colour", CommunityCategory.COLOUR),
            item("fx", CommunityCategory.EFFECTS)
        )
        assertEquals(
            setOf("colour", "fx"),
            CommunityBrowse.filterAndSort(items, CommunityCategory.TEMPLATES, "", emptySet())
                .map { it.id }.toSet()
        )
    }

    @Test fun loadErrorsArePlainLanguageAndNeverEmptyState() {
        // Every failure maps to a retry-able message, distinct from the
        // true-empty "Nothing here yet" state.
        listOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "PERMISSION_DENIED",
            "UNAUTHENTICATED", "FAILED_PRECONDITION", null).forEach { code ->
            val msg = CommunityLoadErrors.messageFor(code)
            assertTrue(msg.contains("Retry"))
            assertTrue(!msg.contains("Nothing here"))
        }
        assertTrue(CommunityLoadErrors.messageFor("UNAVAILABLE").contains("internet"))
        assertTrue(CommunityLoadErrors.CONNECT_FAILED.contains("Retry"))
    }
}
