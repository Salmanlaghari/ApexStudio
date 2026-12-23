package com.apexstudio.app.data.picker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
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
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ).forEach { permission ->
            assertTrue("In-app MediaStore picker requires $permission", permission in permissions)
        }

        // Unneeded broad permissions remain forbidden.
        listOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.MANAGE_EXTERNAL_STORAGE
        ).forEach { permission ->
            assertFalse("Video/photo picker must not request $permission", permission in permissions)
        }
    }
}
