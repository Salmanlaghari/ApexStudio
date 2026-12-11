package com.apexstudio.app.data.community

import android.content.Context
import com.apexstudio.app.BuildConfig

/**
 * Picks the live Supabase backend when Prince has connected it
 * (SUPABASE_URL + SUPABASE_ANON_KEY build fields — see
 * docs/community-backend-setup.md), otherwise the honest on-device
 * catalogue. The UI reads [CommunityRepository.isLive] and tells the
 * user plainly which mode they are in.
 */
object CommunityFactory {
    fun create(context: Context): CommunityRepository {
        val url = BuildConfig.SUPABASE_URL
        val key = BuildConfig.SUPABASE_ANON_KEY
        return if (url.isNotBlank() && key.isNotBlank()) {
            SupabaseCommunityRepository(context.applicationContext, url, key)
        } else {
            LocalCommunityRepository(context.applicationContext)
        }
    }
}
