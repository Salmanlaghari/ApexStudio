package com.apexstudio.app.data.export

/**
 * Pure export preflight rules and the device snapshot they consume.
 *
 * Kept free of Android types so every threshold and message is JVM-testable.
 * The Android side reads the real values (ActivityManager/StatFs/
 * BatteryManager) in [readExportResources].
 */

data class BatterySnapshot(
    /** 0..100, or null when the device did not report a level. */
    val levelPercent: Int?,
    val isCharging: Boolean,
    /** Battery temperature in Celsius, or null when unavailable. */
    val temperatureCelsius: Float?,
)

data class DeviceResources(
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val isLowMemory: Boolean,
    /** Null when storage could not be read (never treated as zero). */
    val freeStorageBytes: Long?,
    /** Export payload estimate (video + known audio), or null. */
    val exportPayloadBytes: Long?,
    val estimatedDurationMs: Long,
    val resolution: String,
    val battery: BatterySnapshot?,
)

/** Video + optional audio payload estimate (bytes). Null when unknowable. */
fun estimateExportPayloadBytes(
    durationMs: Long,
    videoBitrateBps: Int,
    audioBitrateBps: Int? = null,
): Long? {
    if (durationMs <= 0L || videoBitrateBps <= 0) return null
    val video = durationMs.toDouble() * videoBitrateBps / 8_000.0
    val audio = audioBitrateBps?.let { durationMs.toDouble() * it / 8_000.0 }
    val total = if (audio == null) video else video + audio
    if (!total.isFinite() || total > Long.MAX_VALUE.toDouble()) return null
    return total.toLong().coerceAtLeast(0L)
}

/** Parameters of an export waiting on the user's answer to [ExportPreflight]. */
data class ExportRequest(
    val resolution: String,
    val fps: Int,
    val quality: String,
    val aspectRatio: String,
    val bitrateMbps: Int,
    val wholeProject: Boolean,
)

data class ExportPreflight(
    val warnings: List<String>,
    val blocked: Boolean,
    val blockReason: String?,
) {
    val canContinue: Boolean get() = !blocked
}

object ExportPreflightRules {
    /** Warn (never block) below this much available RAM for a normal export. */
    const val LOW_RAM_AVAILABLE_BYTES = 1_500L * 1024L * 1024L

    /** Warn about battery/heat at/above this export length. */
    const val LONG_EXPORT_THRESHOLD_MS = 5L * 60L * 1000L

    /** Higher resolutions get the long-export warning earlier. */
    const val HIGH_RESOLUTION_LONG_EXPORT_THRESHOLD_MS = 90L * 1000L

    val HIGH_RESOLUTIONS = setOf("1080P", "1440P", "4K", "8K")

    const val LOW_BATTERY_PERCENT = 20
    const val HOT_DEVICE_TEMP_C = 40f

    /** Extra storage headroom that triggers a "getting full" warning. */
    const val STORAGE_HEADROOM_WARNING_RATIO = 1.25f

    private const val MIN_HEADROOM_BYTES = 64L * 1024L * 1024L

    fun isLongExport(durationMs: Long, resolution: String): Boolean =
        durationMs >= LONG_EXPORT_THRESHOLD_MS ||
            (resolution in HIGH_RESOLUTIONS && durationMs >= HIGH_RESOLUTION_LONG_EXPORT_THRESHOLD_MS)

    fun requiredBytes(payloadBytes: Long): Long {
        val headroom = maxOf(MIN_HEADROOM_BYTES, payloadBytes / 10L)
        return if (payloadBytes > Long.MAX_VALUE - headroom) Long.MAX_VALUE else payloadBytes + headroom
    }

    fun evaluate(resources: DeviceResources): ExportPreflight {
        val warnings = mutableListOf<String>()

        if (resources.availableRamBytes > 0L &&
            resources.availableRamBytes < LOW_RAM_AVAILABLE_BYTES
        ) {
            warnings += "Low memory: about ${formatBytes(resources.availableRamBytes)} of RAM is available. " +
                "Close other apps before exporting if you can; you can still continue."
        }
        if (resources.isLowMemory) {
            warnings += "Android reports low memory for this app. Export may be slower or fail; you can still continue."
        }

        val free = resources.freeStorageBytes
        val payload = resources.exportPayloadBytes
        if (free != null && payload != null) {
            val required = requiredBytes(payload)
            if (free < required) {
                return ExportPreflight(
                    warnings = warnings,
                    blocked = true,
                    blockReason = "Not enough free storage for this export. " +
                        "Estimated payload plus safety margin: ${formatBytes(required)}; " +
                        "available: ${formatBytes(free)}. Choose a lower resolution/bitrate " +
                        "or free storage, then try again."
                )
            }
            if (free < required * STORAGE_HEADROOM_WARNING_RATIO) {
                warnings += "Storage is getting full: ${formatBytes(free)} free for about " +
                    "${formatBytes(required)} needed. The export can continue, but free " +
                    "space if you can."
            }
        }

        if (isLongExport(resources.estimatedDurationMs, resources.resolution)) {
            warnings += longExportAdvice(resources.estimatedDurationMs, resources.resolution)
            val battery = resources.battery
            if (battery != null) {
                val chargingText = if (battery.isCharging) "charging" else "not charging"
                val level = battery.levelPercent?.let { "${it}% " } ?: ""
                if (battery.levelPercent != null && battery.levelPercent < LOW_BATTERY_PERCENT) {
                    warnings += "Battery is at ${battery.levelPercent}% and $chargingText. " +
                        "Plug the phone in and keep it cool before a long export when possible."
                } else {
                    warnings += "Battery is $level$chargingText. A long export drains battery and " +
                        "generates heat; plug the phone in and keep it cool when possible."
                }
                val temp = battery.temperatureCelsius
                if (temp != null && temp >= HOT_DEVICE_TEMP_C) {
                    warnings += "Device temperature is about ${String.format("%.0f", temp)}°C. " +
                        "Remove the case, keep it out of direct sun, and do not charge while exporting if the phone is hot."
                }
            }
        }

        return ExportPreflight(warnings = warnings, blocked = false, blockReason = null)
    }

    private fun longExportAdvice(durationMs: Long, resolution: String): String {
        val minutes = (durationMs / 60_000L) + 1
        return "Long export: about ${minutes} min at $resolution. " +
            "This can drain the battery and heat the phone. Keep it cool, " +
            "and plug it in if you can; you can still continue or cancel."
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "unknown"
        if (bytes == 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1000.0 && unit < units.lastIndex) {
            value /= 1000.0
            unit++
        }
        return if (unit == 0) "$bytes B" else String.format(java.util.Locale.US, "%.1f %s", value, units[unit])
    }
}