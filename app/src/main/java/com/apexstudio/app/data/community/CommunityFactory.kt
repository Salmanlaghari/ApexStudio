package com.apexstudio.app.data.community

import android.content.Context
import com.google.firebase.FirebaseApp

/**
 * Live Community runs on Firebase (Prince's project, free Spark plan;
 * google-services.json in the app module). If Firebase is somehow not
 * initialised, fall back to the honest on-device catalogue — the UI
 * reads [CommunityRepository.isLive] and tells the user plainly.
 */
object CommunityFactory {
    fun create(context: Context): CommunityRepository {
        val app = runCatching {
            FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        }.getOrNull()
        return if (app != null) FirestoreCommunityRepository()
        else LocalCommunityRepository(context.applicationContext)
    }
}
