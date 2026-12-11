package com.apexstudio.app.data.social

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * ApexStudio's own social links, shown right after sign-in
 * (Prince, 11 Dec 2026).
 *
 * Defaults below ship in the app. Any of them can be changed WITHOUT
 * an app update by editing the Firestore document
 * `app_config/social_links` in the Firebase console — fields:
 * whatsapp, facebook, youtube, discord, gumroad, instagram, threads
 * (all strings; empty/missing keeps the default). That is where the
 * real WhatsApp Channel / Discord invite links go when Prince
 * provides them. Reading that document needs the `app_config` read
 * rule in `firestore.rules`.
 */
data class SocialLink(
    val key: String,
    val label: String,
    val subtitle: String,
    val url: String
) {
    val isReady: Boolean get() = url.startsWith("https://")
}

object SocialLinks {
    // Prince's number, provided 11 Dec 2026 for the WhatsApp card
    // (swap for the Channel invite link via Firestore when ready).
    private const val WHATSAPP_URL = "https://wa.me/923130036011"
    private const val WHATSAPP_NUMBER = "03130036011"

    val defaults: List<SocialLink> = listOf(
        SocialLink("whatsapp", "WhatsApp", WHATSAPP_NUMBER, WHATSAPP_URL),
        SocialLink(
            "facebook", "Facebook", "SpiderAlive page",
            "https://www.facebook.com/profile.php?id=104376931799092"
        ),
        SocialLink(
            "youtube", "YouTube", "@beatthemusiclife — A D&E Song Music",
            "https://www.youtube.com/@beatthemusiclife"
        ),
        // Prince: "Discord filhal yahi number do" — show the number as
        // the Discord contact until a real invite link exists.
        SocialLink("discord", "Discord", WHATSAPP_NUMBER, WHATSAPP_URL),
        SocialLink(
            "gumroad", "Gumroad", "laghariprince store",
            "https://laghariprince.gumroad.com"
        ),
        SocialLink(
            "instagram", "Instagram", "@princelaghari12",
            "https://www.instagram.com/princelaghari12"
        ),
        SocialLink(
            "threads", "Threads", "@princelaghari12",
            "https://www.threads.com/@princelaghari12"
        )
    )

    /** Merge console overrides over the defaults (pure, unit-tested). */
    fun merge(overrides: Map<String, String?>): List<SocialLink> =
        defaults.map { link ->
            val url = overrides[link.key]?.trim().orEmpty()
            if (url.startsWith("https://")) link.copy(url = url) else link
        }

    @Volatile private var cached: List<SocialLink>? = null

    /** Defaults, upgraded by the Firestore config doc when reachable. */
    suspend fun load(
        db: FirebaseFirestore = FirebaseFirestore.getInstance()
    ): List<SocialLink> {
        cached?.let { return it }
        val doc = try {
            db.collection("app_config").document("social_links").get().await()
        } catch (e: Exception) {
            // Defaults still work; log so config problems are diagnosable.
            Log.w("SocialLinks", "social_links config load failed", e)
            return defaults
        }
        if (!doc.exists()) return defaults
        val overrides = defaults.associate { it.key to doc.getString(it.key) }
        return merge(overrides).also { cached = it }
    }
}
