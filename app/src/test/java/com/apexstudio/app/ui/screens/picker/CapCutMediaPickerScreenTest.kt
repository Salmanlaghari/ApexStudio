package com.apexstudio.app.ui.screens.picker

import android.net.Uri
import java.io.File
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.robolectric.shadows.ShadowDialog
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

        assert(addBounds.left >= rootBounds.left - 1f)
        assert(addBounds.top >= rootBounds.top - 1f)
        assert(addBounds.right <= rootBounds.right + 1f)
        assert(addBounds.bottom <= rootBounds.bottom + 1f)

        composeRule.onNodeWithTag("picker_add_button")
            .assertIsEnabled()
            .assertTextEquals("Add (1)")
    }

    @Test
    fun `live hosted picker opens in-window without dialog and keeps Add 1 above nav bar on Videos`() {
        val confirmed = mutableListOf<List<Uri>>()
        var hostView: View? = null
        composeRule.setContent {
            val context = LocalContext.current
            hostView = LocalView.current
            var request by remember { mutableStateOf<MediaPickerRequest?>(null) }
            CompositionLocalProvider(
                LocalImageLoader provides ImageLoader.Builder(context).build()
            ) {
                Box(modifier = Modifier.fillMaxSize().testTag("host_root")) {
                    ProvideMediaPickerHost {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        request = MediaPickerRequest(
                                            filter = PickerMediaFilter.ALL,
                                            initialTab = PickerMediaTab.VIDEOS,
                                            maxSelection = 5,
                                            allowStock = true,
                                            confirmLabel = "Add"
                                        )
                                    },
                                    modifier = Modifier.testTag("open_picker_button")
                                ) {
                                    Text("Open")
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("bottom_nav_stub")
                            )
                        }
                        CapCutMediaPickerDialog(
                            request = request,
                            onDismiss = { request = null },
                            onConfirm = { uris, _ ->
                                request = null
                                confirmed += uris
                            },
                            onStockFilePicked = { _, _, _ -> request = null },
                            initialMediaItems = listOf(photoItem, videoItem),
                            loadImages = false
                        )
                    }
                }
            }
        }
        composeRule.runOnIdle {}

        // Simulate realistic status bar + 3-button system navigation bar insets.
        val navBarPx = with(composeRule.density) { 48.dp.roundToPx() }
        val statusBarPx = with(composeRule.density) { 40.dp.roundToPx() }
        composeRule.runOnIdle {
            val view = hostView ?: error("host view missing")
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBarPx, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navBarPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view.rootView, insets)
        }

        // Open picker through the real live host path (same as HomeScreen/EditorScreen).
        composeRule.onNodeWithTag("open_picker_button").performClick()
        composeRule.runOnIdle {}

        // No separate floating Dialog window should exist on the live hosted path.
        assertTrue(
            "Expected in-window host overlay instead of a separate Dialog window",
            ShadowDialog.getShownDialogs().isEmpty()
        )
        composeRule.onNodeWithTag("capcut_media_picker_host_overlay").assertIsDisplayed()

        // Select 1 video: badge "1", bottom bar and Add (1) immediately visible above nav bar.
        composeRule.onNodeWithTag("picker_item_2").performClick()
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_badge_2").assertTextEquals("1")
        val rootBounds = composeRule.onNodeWithTag("host_root")
            .fetchSemanticsNode().boundsInRoot
        val barBounds = composeRule.onNodeWithTag("picker_bottom_bar")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val addBounds = composeRule.onNodeWithTag("picker_add_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertTextEquals("Add (1)")
            .fetchSemanticsNode().boundsInRoot

        assertTrue("Bottom bar must stay within host root: $barBounds vs $rootBounds",
            barBounds.bottom <= rootBounds.bottom + 1f && barBounds.top >= rootBounds.top - 1f)
        assertTrue("Add (1) must sit inside bottom bar: $addBounds vs $barBounds",
            addBounds.top >= barBounds.top - 1f && addBounds.bottom <= barBounds.bottom + 1f)
        assertTrue("Add (1) must stay inside host root: $addBounds vs $rootBounds",
            addBounds.right <= rootBounds.right + 1f && addBounds.bottom <= rootBounds.bottom + 1f)
        assertTrue(
            "Add (1) must stay above the ${navBarPx}px navigation bar inset: $addBounds vs $rootBounds",
            addBounds.bottom <= rootBounds.bottom - navBarPx + 1f
        )

        // Tap Add (1): delivers URI in tap order and closes the picker overlay.
        composeRule.onNodeWithTag("picker_add_button").performClick()
        composeRule.runOnIdle {}
        assertEquals(listOf(listOf(Uri.parse(videoItem.uri))), confirmed)
        assertTrue(
            "Picker overlay should close after Add (1)",
            composeRule.onAllNodesWithTag("capcut_media_picker_host_overlay")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `live hosted picker keeps Add 1 visible on Photos tab and bottom bar on Stock tab`() {
        val confirmed = mutableListOf<List<Uri>>()
        composeRule.setContent {
            val context = LocalContext.current
            var request by remember {
                mutableStateOf<MediaPickerRequest?>(
                    MediaPickerRequest(
                        filter = PickerMediaFilter.ALL,
                        initialTab = PickerMediaTab.VIDEOS,
                        maxSelection = 5,
                        allowStock = true,
                        confirmLabel = "Add"
                    )
                )
            }
            CompositionLocalProvider(
                LocalImageLoader provides ImageLoader.Builder(context).build()
            ) {
                Box(modifier = Modifier.fillMaxSize().testTag("host_root")) {
                    ProvideMediaPickerHost {
                        CapCutMediaPickerDialog(
                            request = request,
                            onDismiss = { request = null },
                            onConfirm = { uris, _ ->
                                request = null
                                confirmed += uris
                            },
                            onStockFilePicked = { _, _, _ -> request = null },
                            initialMediaItems = listOf(photoItem, videoItem),
                            loadImages = false
                        )
                    }
                }
            }
        }
        composeRule.runOnIdle {}

        // Switch to Photos tab and select the photo.
        composeRule.onNodeWithTag("picker_subtab_photos").performClick()
        composeRule.runOnIdle {}
        composeRule.onNodeWithTag("picker_item_1").performClick()
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("picker_add_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertTextEquals("Add (1)")

        // Switch to Stock tab: bottom bar remains composed and visible.
        composeRule.onNodeWithTag("picker_tab_stock").performClick()
        composeRule.runOnIdle {}

        composeRule.onNodeWithTag("picker_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("picker_add_button").assertIsDisplayed()
    }
}
