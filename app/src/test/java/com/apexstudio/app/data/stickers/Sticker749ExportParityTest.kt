package com.apexstudio.app.data.stickers

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.isZipArchive
import com.apexstudio.app.domain.model.StickerOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

/**
 * Preview = export regression for the downloaded 749 sticker pack.
 *
 * A pack sticker is stored on the layer as `stickerpack://apex-stickers-749/…`.
 * The editor preview (StickerCanvas) and the export GL effect
 * (StickerGlEffect) both decode through [StickerImageCache] and rasterise
 * through [StickerSpriteRenderer]; this test proves that chain yields real
 * sticker pixels for a downloaded-pack file, so the sticker cannot show in
 * preview yet vanish from the exported MP4.
 */
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Sticker749ExportParityTest {

    @Test
    fun downloadedPackStickerDecodesAndBakesIntoExportSprite() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Install one real PNG where PackManager would extract the pack.
        val dir = File(PackManager.packDir(context, Sticker749Pack.PACK_ID), "stickers")
        dir.mkdirs()
        val png = File(dir, "stk_test_red.png")
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.RED)
        FileOutputStream(png).use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val item = Sticker749Pack.Item(
            id = "stk_test", name = "Test Red", category = "Shapes",
            file = "stickers/stk_test_red.png", tags = listOf("red"), kind = "vector"
        )
        val assetPath = Sticker749Pack.assetPath(item)
        assertEquals("stickerpack://apex-stickers-749/stickers/stk_test_red.png", assetPath)

        // Same decode entry point preview and export share.
        val decoded = StickerImageCache(context).get(assetPath)
        assertNotNull("downloaded pack sticker must decode", decoded)

        // Same rasteriser StickerGlEffect uploads as its GL sprite.
        val sticker = StickerOverlay(
            symbolOrUri = "", category = item.category, name = item.name,
            assetPath = assetPath, x = 0.5f, y = 0.5f, sizeScale = 1f,
            startMs = 0L, endMs = 4_000L
        )
        val sprite = StickerSpriteRenderer.render(decoded, sticker, 360, 640)
        val centre = sprite.getPixel(180, 320)
        assertTrue("export sprite centre must carry sticker pixels", Color.alpha(centre) > 200)
        assertTrue("export sprite centre must be the red sticker", Color.red(centre) > 200)
        assertEquals("corner stays transparent", 0, Color.alpha(sprite.getPixel(2, 2)))
    }

    @Test
    fun glassyLowAlphaStickerDecodesBoostedForPreviewAndExport() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dir = File(PackManager.packDir(context, Sticker749Pack.PACK_ID), "stickers_premium")
        dir.mkdirs()
        val png = File(dir, "premium_test_glass.png")
        // Premium AI art is glassy: visible pixels around alpha 50/255,
        // nearly invisible on dark video without the cache boost.
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.argb(50, 255, 80, 80))
        FileOutputStream(png).use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val item = Sticker749Pack.Item(
            id = "premium_test", name = "Premium Glass", category = "Premium AI",
            file = "stickers_premium/premium_test_glass.png", tags = listOf("premium"), kind = "premium"
        )
        val decoded = StickerImageCache(context).get(Sticker749Pack.assetPath(item))
        assertNotNull("glassy premium sticker must decode", decoded)
        val centre = decoded!!.getPixel(32, 32)
        assertTrue(
            "low alpha must be boosted so the sticker displays (was 50, got ${Color.alpha(centre)})",
            Color.alpha(centre) > 110
        )
        assertTrue("hue preserved", Color.red(centre) > 200)
    }

    @Test
    fun zipMagicSniffingAcceptsDriveZipWithoutExtension() {
        val zip = File.createTempFile("download", null)
        zip.writeBytes(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4, 0, 0))
        assertTrue(isZipArchive(zip))
        val html = File.createTempFile("download", null)
        html.writeText("<html>Drive interstitial</html>")
        assertFalse(isZipArchive(html))
    }
}
