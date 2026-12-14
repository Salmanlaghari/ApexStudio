package com.apexstudio.app.data.filter

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader

/** Exhaustively validates each bundled .cube, manifest reference and category membership. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LutAssetIntegrityTest {
    @Test fun everyCubeAssetParsesAndEveryManifestEntryResolves() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lutFiles = context.assets.list("luts")!!.filter { it.endsWith(".cube", true) }.toSet()
        assertTrue("Expected bundled LUTs", lutFiles.isNotEmpty())
        val text = context.assets.open("luts/filter_manifest.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val filters = root.getJSONArray("filters")
        val ids = mutableSetOf<String>()
        val referencedAssets = mutableSetOf<String>()
        for (i in 0 until filters.length()) {
            val item = filters.getJSONObject(i)
            val id = item.getString("id")
            assertTrue("Duplicate filter id $id", ids.add(id))
            val path = item.getString("asset")
            assertTrue("$path missing from assets", path.removePrefix("luts/") in lutFiles)
            referencedAssets.add(path.removePrefix("luts/"))
            val parsed = context.assets.open(path).use { input ->
                CubeLutParser.parse(BufferedReader(InputStreamReader(input)))
            }
            assertNotNull("Malformed LUT $path", parsed)
            assertTrue("empty LUT data for $path", parsed!!.isNotEmpty())
        }
        assertTrue("Viral HDR must resolve to the bundled hdr_punch LUT", OneTapLooks.VIRAL_HDR.config.filterPresetId in ids)
        val categories = root.getJSONArray("categories")
        val categorized = mutableSetOf<String>()
        for (i in 0 until categories.length()) {
            val arr = categories.getJSONObject(i).getJSONArray("filters")
            for (j in 0 until arr.length()) {
                val id = arr.getString(j)
                assertTrue("Category references absent filter $id", id in ids)
                assertTrue("Filter $id assigned more than once", categorized.add(id))
            }
        }
        assertEquals("Every manifest filter needs one category", ids, categorized)
        // Also catch malformed/orphan cube assets even if a legacy catalog omits one.
        for (name in lutFiles) {
            context.assets.open("luts/$name").use { input ->
                assertNotNull("Orphan or malformed cube $name", CubeLutParser.parse(BufferedReader(InputStreamReader(input))))
            }
        }
        assertTrue("Every declared LUT asset must exist", lutFiles.containsAll(referencedAssets))
    }

    @Test fun laghariPackKeepsSkinNaturalAndSkyBlue() {
        // Prince 14 Dec 2026: pack LUTs were written blue-fastest, so
        // skin rendered blue. All 13 must keep a warm skin sample
        // (R > B) and a blue sky sample (B > R); B&W noir is exempt
        // from the sky half but must not turn skin blue either.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pack = listOf(
            "ff_lakha_master", "ff_lakha_hd_sharp", "ff_lakha_golden_tan",
            "ff_lakha_sky_blue", "ff_lakha_coral_glow", "ff_lakha_cinematic",
            "ff_lakha_moody", "ff_lakha_indoor_soft", "ff_lakha_vintage",
            "ff_lakha_bw_noir", "ff_lakha_natural", "ff_lakha_vivid",
            "ff_lakha_sunlit", "ff_lakha_creamy_hd"
        )
        for (id in pack) {
            val lut = context.assets.open("luts/$id.cube").use { input ->
                CubeLutParser.parse(BufferedReader(InputStreamReader(input)))
            }!!
            val size = Math.cbrt((lut.size / 3).toDouble()).toInt()
            val skin = CubeLutParser.sample(lut, size, 0.85f, 0.62f, 0.45f)
            assertTrue("$id turns skin blue: ${skin.toList()}", skin[0] > skin[2])
            if (id != "ff_lakha_bw_noir") {
                val sky = CubeLutParser.sample(lut, size, 0.30f, 0.60f, 0.90f)
                assertTrue("$id turns sky orange: ${sky.toList()}", sky[2] > sky[0])
            }
            assertTrue("$id has non-finite values", lut.all { it.isFinite() })
        }
    }

    @Test fun parserFixesBlueFastestAndNanChannels() {
        // Synthetic blue-fastest identity LUT with nan channels: after
        // parse, skin/sky samples must come back (near) identity.
        val size = 17
        val sb = StringBuilder("LUT_3D_SIZE $size\n")
        for (r in 0 until size) for (g in 0 until size) for (b in 0 until size) {
            val rv = r.toFloat() / (size - 1)
            val gv = g.toFloat() / (size - 1)
            val bv = b.toFloat() / (size - 1)
            // Warm grade baked in so transpose detection has signal:
            // boost red, keep blue; nan out some channels.
            val outR = minOf(1f, rv * 1.1f)
            val outB = bv * 0.95f
            if ((r + g + b) % 7 == 0) sb.append("nan $gv nan\n")
            else sb.append("$outR $gv $outB\n")
        }
        val lut = CubeLutParser.parse(BufferedReader(sb.toString().reader()))!!
        val skin = CubeLutParser.sample(lut, size, 0.85f, 0.62f, 0.45f)
        val sky = CubeLutParser.sample(lut, size, 0.30f, 0.60f, 0.90f)
        assertTrue("skin blue after fix: ${skin.toList()}", skin[0] > skin[2] + 0.2f)
        assertTrue("sky orange after fix: ${sky.toList()}", sky[2] > sky[0] + 0.2f)
        assertTrue(lut.all { it.isFinite() })
    }

    @Test fun originalApexGradesAreDistinctAndNonIdentity() {
        val ids = listOf("apex_aurora_soft", "apex_copper_city", "apex_botanical_film", "apex_midnight_cyan", "apex_pastel_lift")
        val matrices = ids.map { FilterColorMatrix.getRawMatrix(it).toList() }
        assertTrue(matrices.all { it.size == 20 && it != FilterColorMatrix.getRawMatrix(null).toList() })
        assertEquals(ids.size, matrices.toSet().size)
    }
}
