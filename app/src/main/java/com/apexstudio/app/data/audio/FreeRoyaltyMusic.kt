package com.apexstudio.app.data.audio

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

data class RoyaltyTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val genre: String,
    val bpm: Int,
    val baseFreq: Double
)

object FreeRoyaltyMusic {

    val CATALOG = listOf(
        RoyaltyTrack("track_cinematic", "Cinematic Horizon", "Apex Studio", 16000L, "Cinematic", 110, 220.0),
        RoyaltyTrack("track_cyberpunk", "Cyberpunk Pulse", "Apex Studio", 16000L, "Synthwave", 128, 146.8),
        RoyaltyTrack("track_lofi", "Lo-Fi Midnight Study", "Apex Studio", 16000L, "Lo-Fi Chill", 85, 174.6),
        RoyaltyTrack("track_acoustic", "Acoustic Summer Breeze", "Apex Studio", 16000L, "Acoustic", 100, 261.6),
        RoyaltyTrack("track_phonk", "Phonk Drift Tokyo", "Apex Studio", 16000L, "Phonk", 140, 110.0),
        RoyaltyTrack("track_ambient", "Ambient Astral Glow", "Apex Studio", 18000L, "Ambient", 75, 196.0),
        RoyaltyTrack("track_tropical", "Tropical Sunset Vibes", "Apex Studio", 16000L, "EDM", 124, 293.6),
        RoyaltyTrack("track_corporate", "Epic Uplift Energy", "Apex Studio", 16000L, "Pop", 120, 329.6),
        RoyaltyTrack("track_rock", "Neon Rock Anthem", "Apex Studio", 16000L, "Rock", 135, 164.8),
        RoyaltyTrack("track_meditation", "Zen Deep Resonance", "Apex Studio", 20000L, "Meditation", 60, 130.8),
        RoyaltyTrack("track_lofi_vintage", "Vintage Cassette Lounge", "Apex Studio", 16000L, "Lo-Fi Vintage", 90, 185.0),
        RoyaltyTrack("track_anime_sparkle", "Shibuya Kawaii Bloom", "Apex Studio", 16000L, "J-Pop", 132, 293.6),
        RoyaltyTrack("track_drill_trap", "Dark Phantom Drill", "Apex Studio", 16000L, "UK Drill", 142, 116.5),
        RoyaltyTrack("track_retro_80s", "Miami Synth Highway 84", "Apex Studio", 16000L, "Retrowave", 115, 220.0),
        RoyaltyTrack("track_pop_energy", "Solar Flare Electro Pop", "Apex Studio", 16000L, "Electropop", 126, 277.2),
        RoyaltyTrack("track_rush_electro", "Hyper Velocity Overdrive", "Apex Studio", 16000L, "Electro Rush", 138, 155.5),
        RoyaltyTrack("track_slowmo_epic", "Timeless Gravity Swell", "Apex Studio", 20000L, "Orchestral Slow", 65, 130.8),
        RoyaltyTrack("track_acoustic_warm", "Sunset Campfire Ballad", "Apex Studio", 16000L, "Folk Acoustic", 95, 246.9),
        RoyaltyTrack("track_synthwave_sunset", "Neon Boulevard Sunset", "Apex Studio", 16000L, "Synthwave", 125, 164.8),
        RoyaltyTrack("track_orchestral_epic", "Triumph of Titans", "Apex Studio", 18000L, "Trailer Cinematic", 108, 196.0),
        RoyaltyTrack("track_matrix_cyber", "Cybernetic Neural Net", "Apex Studio", 16000L, "Cyber Tech", 134, 138.6),
        RoyaltyTrack("track_lofi_rain", "Raindrops on Tokyo Glass", "Apex Studio", 18000L, "Lo-Fi Rain", 80, 164.8),
        RoyaltyTrack("track_urban_hiphop", "Brooklyn Drip 808", "Apex Studio", 16000L, "Boom Bap", 98, 123.4),
        RoyaltyTrack("track_chillhop_cozy", "Cozy Sunday Morning", "Apex Studio", 16000L, "Chillhop", 82, 196.0),
        RoyaltyTrack("track_action_rock", "Overdrive Adrenaline", "Apex Studio", 16000L, "Action Rock", 136, 146.8),
        RoyaltyTrack("track_vintage_jazz", "Late Night Speakeasy", "Apex Studio", 16000L, "Vintage Jazz", 92, 220.0),
        RoyaltyTrack("track_phonk_drift_fast", "Midnight Phonk Drift", "Apex Studio", 16000L, "Drift Phonk", 145, 103.8),
        RoyaltyTrack("track_fashion_house", "Paris Runway Vogue", "Apex Studio", 16000L, "Deep House", 122, 261.6),
        RoyaltyTrack("track_dark_ambient", "Abyssal Shadow Echo", "Apex Studio", 18000L, "Dark Ambient", 70, 110.0),
        RoyaltyTrack("track_ethnic_deep", "Sahara Nomadic Echoes", "Apex Studio", 18000L, "World Cinematic", 105, 174.6),
        RoyaltyTrack("track_techno_pulse", "Berlin Underground Pulse", "Apex Studio", 16000L, "Dark Techno", 130, 130.8),
        RoyaltyTrack("track_indie_pop", "Golden Hour Memories", "Apex Studio", 16000L, "Indie Pop", 112, 293.6),
        RoyaltyTrack("track_zen_meditation", "Himalayan Wind Bells", "Apex Studio", 20000L, "Zen Ambient", 60, 146.8),
        RoyaltyTrack("track_cinema_trailer", "Hero Rising Requiem", "Apex Studio", 18000L, "Hollywood Trailer", 116, 174.6),
        RoyaltyTrack("track_edm_rave", "Neon Laser Festival Rave", "Apex Studio", 16000L, "EDM Festival", 150, 164.8),
        // --- Expanded free-stock music library for the 1000+ template catalog ---
        // Every track is Apex Studio original royalty-free music (no third-party
        // commercial songs, no CapCut music). Long durations (60 s) so any
        // template up to 60 s is fully covered by its track. See
        // docs/templates-1000/MUSIC-LICENCE.md for the full source/licence record.
        RoyaltyTrack("mu_romantic_piano", "Moonlight Promise", "Apex Studio", 60000L, "Romantic Piano", 72, 220.0),
        RoyaltyTrack("mu_romantic_strings", "Eternal Vows", "Apex Studio", 60000L, "Romantic Strings", 68, 196.0),
        RoyaltyTrack("mu_cheerful_pop", "Birthday Parade", "Apex Studio", 60000L, "Cheerful Pop", 128, 261.6),
        RoyaltyTrack("mu_celebration_brass", "Festival Day", "Apex Studio", 60000L, "Celebration Brass", 132, 293.6),
        RoyaltyTrack("mu_upbeat_acoustic", "Open Road", "Apex Studio", 60000L, "Upbeat Acoustic", 110, 329.6),
        RoyaltyTrack("mu_indie_travel", "Train Window", "Apex Studio", 60000L, "Indie Folk", 95, 174.6),
        RoyaltyTrack("mu_edm_phonk", "Night Drive", "Apex Studio", 60000L, "Phonk", 145, 110.0),
        RoyaltyTrack("mu_edm_rave", "Neon Laser Festival Rave", "Apex Studio", 60000L, "EDM Festival", 150, 164.8),
        RoyaltyTrack("mu_electronic_rave", "Laser Grid", "Apex Studio", 60000L, "Electronic", 140, 155.5),
        RoyaltyTrack("mu_corporate_motivational", "Rise and Build", "Apex Studio", 60000L, "Corporate Motivational", 115, 329.6),
        RoyaltyTrack("mu_business_clean", "Boardroom", "Apex Studio", 60000L, "Business Clean", 105, 293.6),
        RoyaltyTrack("mu_high_energy_workout", "Iron Session", "Apex Studio", 60000L, "High-Energy Workout", 150, 130.8),
        RoyaltyTrack("mu_fitness_beat", "Rep Count", "Apex Studio", 60000L, "Fitness Beat", 138, 164.8),
        RoyaltyTrack("mu_stylish_lounge", "Catwalk Lounge", "Apex Studio", 60000L, "Stylish Lounge", 120, 220.0),
        RoyaltyTrack("mu_fashion_pop", "Vogue Flash", "Apex Studio", 60000L, "Fashion Pop", 124, 277.2),
        RoyaltyTrack("mu_calm_ambient", "Still Room", "Apex Studio", 60000L, "Calm Ambient", 60, 146.8),
        RoyaltyTrack("mu_lofi_quotes", "Cassette Tape", "Apex Studio", 60000L, "Lo-Fi", 80, 185.0),
        RoyaltyTrack("mu_light_corporate", "Morning Brief", "Apex Studio", 60000L, "Light Corporate", 100, 261.6),
        RoyaltyTrack("mu_insights_pad", "Deep Focus", "Apex Studio", 60000L, "Insights Pad", 75, 130.8),
        RoyaltyTrack("mu_wedding_organ", "Aisle Walk", "Apex Studio", 60000L, "Wedding Organ", 70, 196.0),
        RoyaltyTrack("mu_anniversary_piano", "Years Together", "Apex Studio", 60000L, "Anniversary Piano", 66, 220.0),
        RoyaltyTrack("mu_birthday_bells", "Candles", "Apex Studio", 60000L, "Birthday Bells", 130, 293.6),
        RoyaltyTrack("mu_holiday_bells", "Snowy Evening", "Apex Studio", 60000L, "Holiday Bells", 116, 261.6),
        RoyaltyTrack("mu_calendar_tick", "Planner", "Apex Studio", 60000L, "Calendar Tick", 108, 174.6),
        RoyaltyTrack("mu_record_scratch", "Vinyl Hour", "Apex Studio", 60000L, "Record Scratch", 90, 146.8),
        RoyaltyTrack("mu_effects_drone", "Glitch Core", "Apex Studio", 60000L, "Effects Drone", 128, 138.6),
        RoyaltyTrack("mu_industry_metal", "Assembly Line", "Apex Studio", 60000L, "Industry Metal", 100, 110.0),
        RoyaltyTrack("mu_travel_vlog", "Passport Stamp", "Apex Studio", 60000L, "Travel Vlog", 105, 220.0),
        RoyaltyTrack("mu_gaming_chiptune", "Boss Level", "Apex Studio", 60000L, "Gaming Chiptune", 140, 293.6),
        RoyaltyTrack("mu_food_sizzle", "Kitchen Jam", "Apex Studio", 60000L, "Food Sizzle", 115, 246.9),
        RoyaltyTrack("mu_education_bell", "Classroom", "Apex Studio", 60000L, "Education Bell", 92, 196.0),
        RoyaltyTrack("mu_real_estate_pad", "Open House", "Apex Studio", 60000L, "Real Estate Pad", 85, 174.6),
        RoyaltyTrack("mu_quotes_typewriter", "Blank Page", "Apex Studio", 60000L, "Quotes Typewriter", 70, 130.8),
        RoyaltyTrack("mu_others_ambient", "Freeform", "Apex Studio", 60000L, "Others Ambient", 88, 164.8),
        // --- Additional 60 s tracks so every category rotates 3 distinct tracks ---
        RoyaltyTrack("mu_trending_drive", "Neon Rush", "Apex Studio", 60000L, "EDM", 140, 164.8),
        RoyaltyTrack("mu_trending_flash", "Dark Drop", "Apex Studio", 60000L, "Phonk", 150, 110.0),
        RoyaltyTrack("mu_social_lounge", "Sunday Brunch", "Apex Studio", 60000L, "Lounge", 118, 220.0),
        RoyaltyTrack("mu_social_glow", "City Lights", "Apex Studio", 60000L, "Pop", 128, 277.2),
        RoyaltyTrack("mu_holiday_joy", "Merry Morning", "Apex Studio", 60000L, "Holiday Pop", 130, 293.6),
        RoyaltyTrack("mu_holiday_choir", "Silver Bells", "Apex Studio", 60000L, "Choir", 100, 196.0),
        RoyaltyTrack("mu_calendar_plan", "Monday Brief", "Apex Studio", 60000L, "Corporate", 105, 261.6),
        RoyaltyTrack("mu_calendar_beat", "Desk Duty", "Apex Studio", 60000L, "Corporate", 115, 329.6),
        RoyaltyTrack("mu_anniversary_love", "First Dance", "Apex Studio", 60000L, "Piano", 70, 220.0),
        RoyaltyTrack("mu_anniversary_gold", "Golden Strings", "Apex Studio", 60000L, "Strings", 75, 196.0),
        RoyaltyTrack("mu_record_spin", "Vinyl Spin", "Apex Studio", 60000L, "Vinyl", 85, 146.8),
        RoyaltyTrack("mu_record_bleep", "Lo-Fi Dust", "Apex Studio", 60000L, "Lo-Fi", 95, 185.0),
        RoyaltyTrack("mu_effects_glitch", "Signal Fault", "Apex Studio", 60000L, "Glitch", 130, 138.6),
        RoyaltyTrack("mu_effects_wave", "Deep Drone", "Apex Studio", 60000L, "Drone", 120, 130.8),
        RoyaltyTrack("mu_industry_clank", "Iron Works", "Apex Studio", 60000L, "Metal", 105, 110.0),
        RoyaltyTrack("mu_industry_hum", "Factory Hum", "Apex Studio", 60000L, "Drone", 95, 130.8),
        RoyaltyTrack("mu_business_deal", "Closed Deal", "Apex Studio", 60000L, "Corporate", 110, 329.6),
        RoyaltyTrack("mu_business_city", "Skyline", "Apex Studio", 60000L, "Pop", 125, 293.6),
        RoyaltyTrack("mu_insights_think", "Quiet Thought", "Apex Studio", 60000L, "Ambient", 80, 146.8),
        RoyaltyTrack("mu_insights_flow", "Blue Pad", "Apex Studio", 60000L, "Pad", 90, 196.0),
        RoyaltyTrack("mu_wedding_love", "Chapel Walk", "Apex Studio", 60000L, "Organ", 75, 196.0),
        RoyaltyTrack("mu_wedding_joy", "Rose Strings", "Apex Studio", 60000L, "Strings", 80, 220.0),
        RoyaltyTrack("mu_birthday_fun", "Candle Pop", "Apex Studio", 60000L, "Pop", 135, 293.6),
        RoyaltyTrack("mu_birthday_party", "Brass Bash", "Apex Studio", 60000L, "Brass", 140, 329.6),
        RoyaltyTrack("mu_travel_road", "Open Highway", "Apex Studio", 60000L, "Acoustic", 100, 329.6),
        RoyaltyTrack("mu_travel_wander", "Hostel Folk", "Apex Studio", 60000L, "Indie", 110, 174.6),
        RoyaltyTrack("mu_vlog_day", "Morning Vlog", "Apex Studio", 60000L, "Acoustic", 108, 261.6),
        RoyaltyTrack("mu_vlog_beat", "Cut Beat", "Apex Studio", 60000L, "Pop", 120, 277.2),
        RoyaltyTrack("mu_music_drop", "Main Stage", "Apex Studio", 60000L, "EDM", 145, 164.8),
        RoyaltyTrack("mu_music_beat", "8-Bit Boss", "Apex Studio", 60000L, "Chiptune", 150, 293.6),
        RoyaltyTrack("mu_gaming_boss", "Final Level", "Apex Studio", 60000L, "Chiptune", 150, 293.6),
        RoyaltyTrack("mu_gaming_play", "Power Up", "Apex Studio", 60000L, "Electronic", 145, 155.5),
        RoyaltyTrack("mu_fashion_walk", "Catwalk", "Apex Studio", 60000L, "Lounge", 120, 220.0),
        RoyaltyTrack("mu_fashion_glam", "Flash Bulb", "Apex Studio", 60000L, "Pop", 130, 277.2),
        RoyaltyTrack("mu_food_taste", "Simmer", "Apex Studio", 60000L, "Lounge", 110, 246.9),
        RoyaltyTrack("mu_food_sizzle2", "Jazz Kitchen", "Apex Studio", 60000L, "Jazz", 105, 196.0),
        RoyaltyTrack("mu_fitness_push", "Max Rep", "Apex Studio", 60000L, "Workout", 150, 130.8),
        RoyaltyTrack("mu_fitness_beat2", "Iron Rock", "Apex Studio", 60000L, "Rock", 140, 164.8),
        RoyaltyTrack("mu_education_learn", "Bell Work", "Apex Studio", 60000L, "Bell", 95, 196.0),
        RoyaltyTrack("mu_education_focus", "Study Pad", "Apex Studio", 60000L, "Ambient", 85, 146.8),
        RoyaltyTrack("mu_real_home", "Open Door", "Apex Studio", 60000L, "Pad", 90, 174.6),
        RoyaltyTrack("mu_real_open", "Model Unit", "Apex Studio", 60000L, "Corporate", 100, 261.6),
        RoyaltyTrack("mu_quotes_pen", "Ink Dry", "Apex Studio", 60000L, "Lo-Fi", 75, 185.0),
        RoyaltyTrack("mu_quotes_type", "Quiet Room", "Apex Studio", 60000L, "Ambient", 80, 146.8),
        RoyaltyTrack("mu_others_free", "Free Drift", "Apex Studio", 60000L, "Ambient", 90, 164.8),
        RoyaltyTrack("mu_others_drift", "Tape Loop", "Apex Studio", 60000L, "Lo-Fi", 70, 185.0),
        // Bundled catalog tracks referenced by template packages (offline apply):
        RoyaltyTrack("mu_anniv_strings", "Celebration Strings", "Apex Studio", 60000L, "Strings", 92, 220.0),
        RoyaltyTrack("mu_birthday_horns", "Birthday Horns", "Apex Studio", 60000L, "Brass", 130, 293.6),
        RoyaltyTrack("mu_business_piano", "Business Piano", "Apex Studio", 60000L, "Piano", 105, 293.6),
        RoyaltyTrack("mu_estate_brass", "Estate Brass", "Apex Studio", 60000L, "Brass", 100, 174.6),
        RoyaltyTrack("mu_factory_loops", "Factory Loops", "Apex Studio", 60000L, "Industrial", 100, 110.0),
        RoyaltyTrack("mu_foodie_ukulele", "Foodie Ukulele", "Apex Studio", 60000L, "Folk", 115, 246.9),
        RoyaltyTrack("mu_fx_sweep", "FX Sweep", "Apex Studio", 60000L, "Effects", 128, 138.6),
        RoyaltyTrack("mu_gaming_synth", "Gaming Synth", "Apex Studio", 60000L, "Chiptune", 140, 293.6),
        RoyaltyTrack("mu_gym_drums", "Gym Drums", "Apex Studio", 60000L, "Workout", 138, 164.8),
        RoyaltyTrack("mu_insight_ambient", "Insight Ambient", "Apex Studio", 60000L, "Ambient", 75, 130.8),
        RoyaltyTrack("mu_misc_lofi", "Misc Lo-Fi", "Apex Studio", 60000L, "Lo-Fi", 80, 185.0),
        RoyaltyTrack("mu_music_vinyl", "Music Vinyl", "Apex Studio", 60000L, "Vinyl", 90, 146.8),
        RoyaltyTrack("mu_planner_beat", "Planner Beat", "Apex Studio", 60000L, "Corporate", 108, 174.6),
        RoyaltyTrack("mu_quote_soft", "Quote Soft", "Apex Studio", 60000L, "Ambient", 70, 130.8),
        RoyaltyTrack("mu_runway_house", "Runway House", "Apex Studio", 60000L, "House", 120, 261.6),
        RoyaltyTrack("mu_social_pop", "Social Pop", "Apex Studio", 60000L, "Pop", 124, 277.2),
        RoyaltyTrack("mu_study_focus", "Study Focus", "Apex Studio", 60000L, "Focus", 85, 146.8),
        RoyaltyTrack("mu_travel_guitar", "Travel Guitar", "Apex Studio", 60000L, "Acoustic", 95, 329.6),
        RoyaltyTrack("mu_trending_phonk", "Trending Phonk", "Apex Studio", 60000L, "Phonk", 145, 110.0),
        RoyaltyTrack("mu_vlog_acoustic", "Vlog Acoustic", "Apex Studio", 60000L, "Acoustic", 108, 261.6)
    )

    /**
     * Prince, 21 Dec 2026: "Could not prepare template / Not a
     * RIFF/WAVE file". Root cause: the cache file was trusted on
     * size alone, so an interrupted/concurrent generation left a
     * corrupt file that every later template prepare choked on.
     * Now: validate RIFF/WAVE + exact expected length, generate to
     * a temp file and rename, all under one lock.
     */
    // Per-track locks (Kilo #563): corruption risk is per cache
    // file, unrelated tracks must not queue behind one global lock.
    private val trackLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()

    fun getTrackFile(context: Context, track: RoyaltyTrack): File {
        val lock = trackLocks.computeIfAbsent(track.id) { Any() }
        synchronized(lock) {
            val audioFile = File(context.cacheDir, "royalty_${track.id}.wav")
            if (isValidWav(audioFile, track)) return audioFile
            audioFile.delete()
            val tmp = File(
                context.cacheDir,
                "royalty_${track.id}.wav.${java.util.UUID.randomUUID()}.tmp"
            )
            generateMusicalWav(tmp, track)
            if (!tmp.renameTo(audioFile)) {
                tmp.copyTo(audioFile, overwrite = true)
                tmp.delete()
            }
            if (!isValidWav(audioFile, track)) {
                val head = runCatching {
                    audioFile.inputStream().use { input -> ByteArray(12).also { input.read(it) }.toList() }
                }.getOrDefault(emptyList())
                error(
                    "Royalty WAV generation failed: exists=${audioFile.exists()} " +
                        "len=${audioFile.length()} expected=${expectedWavBytes(track)} head=$head"
                )
            }
            return audioFile
        }
    }

    internal fun expectedWavBytes(track: RoyaltyTrack): Long {
        val seconds = (track.durationMs / 1000).toInt().coerceAtLeast(8)
        return 44L + 44100L * seconds * 2L * 2L
    }

    internal fun isValidWav(file: File, track: RoyaltyTrack): Boolean {
        if (!file.isFile || file.length() != expectedWavBytes(track)) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(12)
                var read = 0
                while (read < 12) {
                    val n = input.read(header, read, 12 - read)
                    if (n < 0) break
                    read += n
                }
                read == 12 &&
                    String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
            }
        }.getOrDefault(false)
    }

    private fun generateMusicalWav(outputFile: File, track: RoyaltyTrack) {
        val sampleRate = 44100
        val durationSeconds = (track.durationMs / 1000).toInt().coerceAtLeast(8)
        val totalSamples = sampleRate * durationSeconds
        val numChannels = 2
        val bitsPerSample = 16
        val byteRate = sampleRate * numChannels * bitsPerSample / 8

        FileOutputStream(outputFile).use { fos ->
            // Write standard WAV Header
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            val subChunk2Size = totalSamples * numChannels * (bitsPerSample / 8)
            val chunkSize = 36 + subChunk2Size

            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(chunkSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16) // Subchunk1Size (16 for PCM)
            header.putShort(1.toShort()) // AudioFormat (1 for PCM)
            header.putShort(numChannels.toShort())
            header.putInt(sampleRate)
            header.putInt(byteRate)
            header.putShort((numChannels * bitsPerSample / 8).toShort())
            header.putShort(bitsPerSample.toShort())
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(subChunk2Size)

            fos.write(header.array())

            // Generate musical audio (rich multi-harmonic synth chords and gentle beat)
            val buffer = ByteArray(4096)
            var bufferIdx = 0
            val baseFreq = track.baseFreq
            val beatInterval = (60.0 / track.bpm) * sampleRate

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                val beatPhase = (i % beatInterval) / beatInterval
                val beatVolume = if (beatPhase < 0.15) (1.0 - beatPhase / 0.15) * 0.4 else 0.0

                // 3 harmonic chord voices
                val chordNote = when (((i / (sampleRate * 2)) % 4)) {
                    0 -> 1.0
                    1 -> 1.25 // Major third
                    2 -> 1.5  // Fifth
                    else -> 1.33 // Fourth
                }
                val f1 = baseFreq * chordNote
                val f2 = f1 * 1.5
                val f3 = f1 * 2.0

                val melody = sin(2.0 * PI * f1 * t) * 0.35 +
                        sin(2.0 * PI * f2 * t) * 0.20 +
                        sin(2.0 * PI * f3 * t) * 0.10 +
                        (if (beatPhase < 0.08) (sin(2.0 * PI * 80.0 * beatPhase) * beatVolume) else 0.0)

                // Fade in / out
                val envelope = when {
                    t < 1.0 -> t
                    t > durationSeconds - 1.5 -> (durationSeconds - t) / 1.5
                    else -> 1.0
                }.coerceIn(0.0, 1.0)

                val sample = (melody * envelope * 0.8 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

                // Left channel
                buffer[bufferIdx++] = (sample.toInt() and 0xFF).toByte()
                buffer[bufferIdx++] = ((sample.toInt() shr 8) and 0xFF).toByte()

                // Right channel
                buffer[bufferIdx++] = (sample.toInt() and 0xFF).toByte()
                buffer[bufferIdx++] = ((sample.toInt() shr 8) and 0xFF).toByte()

                if (bufferIdx >= buffer.size) {
                    fos.write(buffer, 0, bufferIdx)
                    bufferIdx = 0
                }
            }

            if (bufferIdx > 0) {
                fos.write(buffer, 0, bufferIdx)
            }
        }
    }
}
