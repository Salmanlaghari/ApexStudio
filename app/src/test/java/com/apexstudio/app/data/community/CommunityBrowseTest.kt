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

    @Test fun loadErrorsCarryTheRealCodeForDiagnosis() {
        // 11 Dec 2026: PERMISSION_DENIED from the blocked-creators
        // query surfaced as a vague "sign-in problem" while sign-in
        // and the items query both worked. The code must be visible
        // so one screenshot identifies the failure class, and
        // PERMISSION_DENIED must not blame sign-in.
        val denied = CommunityLoadErrors.messageFor("PERMISSION_DENIED")
        assertTrue(denied.contains("(PERMISSION_DENIED)"))
        assertTrue(!denied.contains("sign-in problem"))
        assertTrue(
            CommunityLoadErrors.messageFor("UNAUTHENTICATED")
                .contains("(UNAUTHENTICATED)")
        )
    }

    @Test fun authErrorsArePlainLanguageWithCode() {
        listOf(
            "ERROR_NETWORK_REQUEST_FAILED",
            "ERROR_OPERATION_NOT_ALLOWED",
            "ERROR_TOO_MANY_REQUESTS",
            "ERROR_INVALID_API_KEY",
            "ERROR_APP_NOT_AUTHORIZED",
            "ERROR_USER_DISABLED",
            "ERROR_SOMETHING_NEW",
            null
        ).forEach { code ->
            val msg = CommunityLoadErrors.authMessageFor(code)
            assertTrue(msg.contains("Retry"))
            if (code != null) assertTrue(msg.contains("($code)"))
        }
        assertTrue(
            CommunityLoadErrors.authMessageFor("ERROR_NETWORK_REQUEST_FAILED")
                .contains("internet")
        )
        assertTrue(
            CommunityLoadErrors.authMessageFor("ERROR_OPERATION_NOT_ALLOWED")
                .contains("switched off")
        )
    }
}
