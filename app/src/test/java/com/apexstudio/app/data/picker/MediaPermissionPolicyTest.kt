package com.apexstudio.app.data.picker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaPermissionPolicyTest {
    @Test
    fun inAppMediaPickerDeclaresOnlyVisualMediaPermissionsAndNeverAllFilesOrAudio() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val permissions = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_PERMISSIONS
        ).requestedPermissions.orEmpty().toSet()

        // Required for the unified in-app MediaStore picker (Recent: Videos / Photos).
        listOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ).forEach { permission ->
            assertTrue("In-app MediaStore picker requires $permission", permission in permissions)
        }

        // Legacy READ_EXTERNAL_STORAGE is declared with android:maxSdkVersion=32 in the
        // manifest, so it is only present in requestedPermissions on SDK <= 32.
        if (Build.VERSION.SDK_INT <= 32) {
            assertTrue(
                "In-app MediaStore picker requires ${Manifest.permission.READ_EXTERNAL_STORAGE}",
                Manifest.permission.READ_EXTERNAL_STORAGE in permissions
            )
        }

        // Unneeded broad permissions remain forbidden.
        listOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.MANAGE_EXTERNAL_STORAGE
        ).forEach { permission ->
            assertFalse("Video/photo picker must not request $permission", permission in permissions)
        }

        // Legacy READ_EXTERNAL_STORAGE is gated by maxSdkVersion=32 in the manifest, so verify
        // the declaration itself (the @Config(sdk=[34]) run never exposes it in requestedPermissions).
        val manifestFile = listOf("app/src/main/AndroidManifest.xml", "src/main/AndroidManifest.xml")
            .map { File(it) }
            .firstOrNull { it.exists() }
        assertTrue("AndroidManifest.xml not found", manifestFile != null)
        val manifestText = manifestFile!!.readText()
        assertTrue(
            "READ_EXTERNAL_STORAGE must be declared with maxSdkVersion=32",
            Regex("""READ_EXTERNAL_STORAGE"[\s\S]*?maxSdkVersion\s*=\s*"32"""").containsMatchIn(manifestText) ||
                Regex("""maxSdkVersion\s*=\s*"32"[\s\S]*?READ_EXTERNAL_STORAGE""").containsMatchIn(manifestText)
        )
    }
}
