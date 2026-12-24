package com.apexstudio.app.ui.screens.picker

import android.net.Uri
import java.io.File
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.LocalContext
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.data.picker.DeviceMediaItem
import com.apexstudio.app.data.picker.MediaPickerRequest
import com.apexstudio.app.data.picker.PickerMediaFilter
import com.apexstudio.app.data.picker.PickerMediaTab
import coil.ImageLoader
import coil.compose.LocalImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Compose UI test for the live media picker ([CapCutMediaPickerScreen], opened via
 * [CapCutMediaPickerDialog] from Editor/Home/Templates).
 *
 * MediaStore is not available under Robolectric and the screen auto-prompts for permissions,
 * so media is injected through the [CapCutMediaPickerScreen.initialMediaItems] seam
 * (emptyList() in production, so this changes no production behavior).
 *
 * Coroutines used by the grid (video thumbnail loader) need a Main dispatcher; an
 * [UnconfinedTestDispatcher] is installed for the test and Coil is given a local
 * [ImageLoader] so [AsyncImage] composes offline.
 *
 * Verification contract: this test does not compile on current main (the
 * `initialMediaItems` parameter does not exist there), so CI on main fails; after the
 * fix it compiles and passes. It cannot be executed in this sandbox (no JDK/Gradle
 * available); it must be verified by CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CapCutMediaPickerScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUpMainDispatcher() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private val nowSec = System.currentTimeMillis() / 1000L

    private val photoItem = DeviceMediaItem(
        id = 1,
        uri = "content://media/image/1",
        name = "photo1.jpg",
        mimeType = "image/jpeg",
        durationMs = 0,
        width = 4032,
        height = 3024,
        rotationDegrees = 0,
        dateAddedSec = nowSec - 500,
        type = ClipType.IMAGE
    )

    private val videoItem = DeviceMediaItem(
        id = 2,
        uri = "content://media/video/2",
        name = "clip2.mp4",
        mimeType = "video/mp4",
        durationMs = 12_000,
        width = 1920,
        height = 1080,
        rotationDegrees = 0,
        dateAddedSec = nowSec - 1000,
        type = ClipType.VIDEO
    )

    @Composable
    private fun pickerContent(
        items: List<DeviceMediaItem>,
        tab: PickerMediaTab = PickerMediaTab.VIDEOS,
        confirmLabel: String = "Add",
        onConfirm: (List<Uri>, Boolean) -> Unit = { _, _ -> },
        onDismiss: () -> Unit = {},
        onStockFilePicked: (File, String, Boolean) -> Unit = { _, _, _ -> },
        loadImages: Boolean = false
    ) {
        val context = LocalContext.current
        CompositionLocalProvider(
            LocalImageLoader provides ImageLoader.Builder(context).build()
        ) {
            CapCutMediaPickerScreen(
                request = MediaPickerRequest(
                    filter = PickerMediaFilter.ALL,
                    initialTab = tab,
                    maxSelection = 5,
                    allowStock = false,
                    confirmLabel = confirmLabel
                ),
                onDismiss = onDismiss,
                onConfirm = onConfirm,
                onStockFilePicked = onStockFilePicked,
                initialMediaItems = items,
                loadImages = loadImages
            )
        }
    }

    @Test
    fun `add button is displayed but disabled when nothing is selected`() {
        composeRule.setContent { pickerContent(listOf(photoItem, videoItem)) }
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_add_button")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assertTextEquals("Add")
    }

    @Test
    fun `add button shows count and is enabled immediately after one item is selected`() {
        val confirmed = mutableListOf<List<Uri>>()
        composeRule.setContent {
            pickerContent(
                items = listOf(photoItem, videoItem),
                confirmLabel = "Add",
                onConfirm = { uris, _ -> confirmed += uris }
            )
        }
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_add_button")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assertTextEquals("Add")

        // Tap the video: tap order 1, blue "1" badge, Add (1) enabled.
        composeRule.onNodeWithTag("picker_item_2").performClick()
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_badge_2").assertTextEquals("1")
        composeRule.onNodeWithTag("picker_add_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertTextEquals("Add (1)")

        // Tap Add: insert in tap order + close (onDismiss handled by caller).
        composeRule.onNodeWithTag("picker_add_button").performClick()
        composeRule.runOnIdle {}
        assertEquals(listOf(Uri.parse(videoItem.uri)), confirmed.last())
    }

    @Test
    fun `photos tab renders injected grid and enables add on selection`() {
        composeRule.setContent { pickerContent(listOf(photoItem), tab = PickerMediaTab.PHOTOS) }
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_item_1").performClick()
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_add_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertTextEquals("Add (1)")
    }

    @Test
    fun `add button stays inside the root when rendered through the dialog path`() {
        val confirmed = mutableListOf<List<Uri>>()
        composeRule.setContent {
            val context = LocalContext.current
            CompositionLocalProvider(
                LocalImageLoader provides ImageLoader.Builder(context).build()
            ) {
                CapCutMediaPickerDialog(
                    request = MediaPickerRequest(
                        filter = PickerMediaFilter.ALL,
                        initialTab = PickerMediaTab.VIDEOS,
                        maxSelection = 5,
                        allowStock = false,
                        confirmLabel = "Add"
                    ),
                    onDismiss = {},
                    onConfirm = { uris, _ -> confirmed += uris },
                    onStockFilePicked = { _, _, _ -> },
                    initialMediaItems = listOf(photoItem, videoItem),
                    loadImages = false
                )
            }
        }
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_item_2").performClick()
        composeRule.runOnIdle {}

        val rootBounds = composeRule.onNodeWithTag("capcut_media_picker")
            .fetchSemanticsNode().boundsInRoot
        val addBounds = composeRule.onNodeWithTag("picker_add_button")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot

        assertTrue("Add button left bound check failed", addBounds.left >= rootBounds.left - 1f)
        assertTrue("Add button top bound check failed", addBounds.top >= rootBounds.top - 1f)
        assertTrue("Add button right bound check failed", addBounds.right <= rootBounds.right + 1f)
        assertTrue("Add button bottom bound check failed", addBounds.bottom <= rootBounds.bottom + 1f)

        composeRule.onNodeWithTag("picker_add_button")
            .assertIsEnabled()
            .assertTextEquals("Add (1)")
    }
}
