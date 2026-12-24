package com.apexstudio.app.data.picker

import android.Manifest
import com.apexstudio.app.domain.model.ClipType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceMediaPickerModelTest {

    @Test
    fun selectThreeDeselectMiddleRenumbersBadgesAndPreservesTapOrder() {
        val a = "content://media/external/video/101"
        val b = "content://media/external/video/202"
        val c = "content://media/external/images/303"

        var state = MediaPickerSelectionState()
        assertFalse(state.canAdd)
        assertEquals(0, state.count)

        state = state.toggle(a).toggle(b).toggle(c)
        assertTrue(state.canAdd)
        assertEquals(3, state.count)
        assertEquals(1, state.badgeNumber(a))
        assertEquals(2, state.badgeNumber(b))
        assertEquals(3, state.badgeNumber(c))
        assertEquals(listOf(a, b, c), state.orderedUris())

        // Deselect middle item -> remaining items renumber to 1, 2 in tap order.
        state = state.toggle(b)
        assertEquals(2, state.count)
        assertEquals(1, state.badgeNumber(a))
        assertNull(state.badgeNumber(b))
        assertEquals(2, state.badgeNumber(c))
        assertEquals(listOf(a, c), state.orderedUris())

        // Re-selecting b appends it at the end as #3.
        state = state.toggle(b)
        assertEquals(1, state.badgeNumber(a))
        assertEquals(2, state.badgeNumber(c))
        assertEquals(3, state.badgeNumber(b))
        assertEquals(listOf(a, c, b), state.orderedUris())

        val map = mapOf(a to "clipA", b to "clipB", c to "clipC")
        assertEquals(listOf("clipA", "clipC", "clipB"), state.orderSelected(map))
    }

    @Test
    fun deselectingAllDisablesAdd() {
        val uri = "content://media/external/video/1"
        val state = MediaPickerSelectionState().toggle(uri).toggle(uri)
        assertFalse(state.canAdd)
        assertEquals(0, state.count)
        assertEquals(emptyList<String>(), state.orderedUris())
    }

    @Test
    fun singleSelectionReplacesPreviousAndTogglesOff() {
        val first = "content://media/external/images/1"
        val second = "content://media/external/images/2"

        var state = MediaPickerSelectionState(maxSelection = 1)
        state = state.toggle(first)
        assertEquals(listOf(first), state.orderedUris())
        assertEquals(1, state.badgeNumber(first))

        state = state.toggle(second)
        assertEquals(listOf(second), state.orderedUris())
        assertNull(state.badgeNumber(first))
        assertEquals(1, state.badgeNumber(second))

        state = state.toggle(second)
        assertFalse(state.canAdd)
    }

    @Test
    fun maxSelectionCapIgnoresExtraTaps() {
        val state = MediaPickerSelectionState(maxSelection = 2)
            .toggle("u1")
            .toggle("u2")
            .toggle("u3")
        assertEquals(listOf("u1", "u2"), state.orderedUris())
        assertNull(state.badgeNumber("u3"))
    }

    @Test
    fun videoDurationFormatsAsMSS() {
        assertEquals("0:00", formatVideoDurationMs(0L))
        assertEquals("0:00", formatVideoDurationMs(-500L))
        assertEquals("0:07", formatVideoDurationMs(7_900L))
        assertEquals("1:05", formatVideoDurationMs(65_000L))
        assertEquals("12:04", formatVideoDurationMs(724_000L))
        assertEquals("62:05", formatVideoDurationMs((62 * 60 + 5) * 1000L))
    }

    @Test
    fun standardImportSizeDownscalesOver1920WithEvenDimensionsAndKeepsSmallerUntouched() {
        val hd1080 = computeStandardImportSize(1920, 1080)
        assertFalse(hd1080.needsDownscale)
        assertEquals(1920, hd1080.width)
        assertEquals(1080, hd1080.height)

        val uhdLandscape = computeStandardImportSize(3840, 2160)
        assertTrue(uhdLandscape.needsDownscale)
        assertEquals(1920, uhdLandscape.width)
        assertEquals(1080, uhdLandscape.height)

        val uhdPortrait = computeStandardImportSize(2160, 3840)
        assertTrue(uhdPortrait.needsDownscale)
        assertEquals(1080, uhdPortrait.width)
        assertEquals(1920, uhdPortrait.height)

        val oddRatio = computeStandardImportSize(4000, 2999)
        assertTrue(oddRatio.needsDownscale)
        assertEquals(0, oddRatio.width % 2)
        assertEquals(0, oddRatio.height % 2)
        assertTrue(oddRatio.width <= STANDARD_IMPORT_MAX_LONG_EDGE_PX)
        assertTrue(oddRatio.height <= STANDARD_IMPORT_MAX_LONG_EDGE_PX)
    }

    @Test
    fun pickerMediaFilterRespectsTabsAndTypes() {
        assertTrue(PickerMediaFilter.ALL.allows(PickerMediaTab.VIDEOS))
        assertTrue(PickerMediaFilter.ALL.allows(PickerMediaTab.PHOTOS))
        assertTrue(PickerMediaFilter.ALL.allows(ClipType.VIDEO))
        assertTrue(PickerMediaFilter.ALL.allows(ClipType.IMAGE))
        assertFalse(PickerMediaFilter.ALL.allows(ClipType.AUDIO))

        assertTrue(PickerMediaFilter.VIDEO_ONLY.allows(PickerMediaTab.VIDEOS))
        assertFalse(PickerMediaFilter.VIDEO_ONLY.allows(PickerMediaTab.PHOTOS))
        assertTrue(PickerMediaFilter.VIDEO_ONLY.allows(ClipType.VIDEO))
        assertFalse(PickerMediaFilter.VIDEO_ONLY.allows(ClipType.IMAGE))

        assertFalse(PickerMediaFilter.PHOTO_ONLY.allows(PickerMediaTab.VIDEOS))
        assertTrue(PickerMediaFilter.PHOTO_ONLY.allows(PickerMediaTab.PHOTOS))
        assertFalse(PickerMediaFilter.PHOTO_ONLY.allows(ClipType.VIDEO))
        assertTrue(PickerMediaFilter.PHOTO_ONLY.allows(ClipType.IMAGE))
    }

    @Test
    fun requiredMediaPermissionsMatchAndroidApiLevel() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            requiredMediaPermissions(PickerMediaFilter.ALL, sdkInt = 31)
        )
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES
            ),
            requiredMediaPermissions(PickerMediaFilter.ALL, sdkInt = 33)
        )
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ),
            requiredMediaPermissions(PickerMediaFilter.ALL, sdkInt = 34)
        )
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ),
            requiredMediaPermissions(PickerMediaFilter.PHOTO_ONLY, sdkInt = 34)
        )
    }

    // ---------- Newest-first ordering for Recent Videos / Photos ----------

    private fun deviceItem(
        id: Long,
        dateAddedSec: Long,
        dateModifiedSec: Long = 0L
    ) = DeviceMediaItem(
        id = id,
        uri = "content://media/external/video/$id",
        name = "video_$id",
        mimeType = "video/mp4",
        durationMs = 1_000L,
        width = 1920,
        height = 1080,
        rotationDegrees = 0,
        dateAddedSec = dateAddedSec,
        dateModifiedSec = dateModifiedSec,
        type = ClipType.VIDEO
    )

    @Test
    fun querySortOrderIsDateAddedDescThenModifiedDescThenIdDesc() {
        val order = deviceMediaSortOrder()
        assertTrue(order.contains("date_added DESC"))
        assertTrue(order.contains("date_modified DESC"))
        assertTrue(order.contains("_id DESC"))
        // Newest key must be first so the database returns newest first.
        assertTrue(order.indexOf("date_added DESC") < order.indexOf("date_modified DESC"))
        assertTrue(order.indexOf("date_modified DESC") < order.indexOf("_id DESC"))
    }

    @Test
    fun sortDeviceMediaNewestFirstPutsNewestFirstAndOldestLast() {
        val now = 1_800_000_000L
        val oldest = deviceItem(1, now - 30 * 86_400)
        val middle = deviceItem(2, now - 10 * 86_400)
        val newest = deviceItem(3, now - 1 * 86_400)

        val sorted = sortDeviceMediaNewestFirst(listOf(oldest, newest, middle))

        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
        assertEquals(newest.id, sorted.first().id)
        assertEquals(oldest.id, sorted.last().id)
    }

    @Test
    fun sortDeviceMediaNewestFirstBreaksDateTiesByModifiedThenIdDesc() {
        val now = 1_800_000_000L
        val sameAdded = now - 5 * 86_400
        val olderModified = deviceItem(10, sameAdded, sameAdded - 3_600)
        val newerModified = deviceItem(11, sameAdded, sameAdded)
        val highestId = deviceItem(12, sameAdded, sameAdded)

        val sorted = sortDeviceMediaNewestFirst(
            listOf(highestId, olderModified, newerModified)
        )

        // Same added+modified: id DESC gives a deterministic order.
        assertEquals(listOf(12L, 11L, 10L), sorted.map { it.id })
    }

    // ---------- "New" badge eligibility (7-day window) ----------

    @Test
    fun isNewItemUsesSevenDayWindowIncludingBoundary() {
        val now = 1_800_000_000L
        val day = 86_400L

        assertTrue(isNewItem(now, now))                      // added now
        assertTrue(isNewItem(now - day, now))                // 1 day ago
        assertTrue(isNewItem(now - 6 * day - 3_600, now))    // 6d 1h ago
        assertTrue(isNewItem(now - 7 * day, now))            // exactly 7 days -> new
        assertFalse(isNewItem(now - 7 * day - 1, now))       // 7d + 1s -> old
        assertFalse(isNewItem(now - 30 * day, now))          // 30 days ago
        assertFalse(isNewItem(0L, now))                      // unknown timestamp
        assertFalse(isNewItem(now + 1, now))                 // future timestamp
        assertTrue(isNewItem(now - 7 * day, now, windowDays = 7L))
        assertFalse(isNewItem(now - 8 * day, now, windowDays = 7L))
    }
}
