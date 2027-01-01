package com.apexstudio.app.data.export

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.StatFs

/**
 * Reads real device values for [ExportPreflightRules.evaluate].
 *
 * Android calls happen in the export controller before an export starts
 * (cheap binder/file reads); results are not cached across exports.
 * Unavailable values are null/0 and are handled by the rules: unknown
 * storage never blocks, unknown battery simply omits the battery-specific
 * advice, and a non-positive RAM figure is treated as "unknown low" so the
 * user gets a warning rather than a silent pass.
 */
internal fun readExportResources(
    context: Context,
    exportPayloadBytes: Long?,
    estimatedDurationMs: Long,
    resolution: String,
): DeviceResources {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memory = ActivityManager.MemoryInfo()
    activityManager?.getMemoryInfo(memory)
    val availableRam = if (memory.totalMem > 0L) memory.availMem else 0L
    val totalRam = memory.totalMem

    val battery = readBattery(context)

    return DeviceResources(
        availableRamBytes = availableRam,
        totalRamBytes = totalRam,
        isLowMemory = memory.lowMemory || availableRam <= 0L,
        freeStorageBytes = readFreeStorageBytes(context),
        exportPayloadBytes = exportPayloadBytes,
        estimatedDurationMs = estimatedDurationMs,
        resolution = resolution,
        battery = battery,
    )
}

private fun readFreeStorageBytes(context: Context): Long? = try {
    val directory = context.getExternalFilesDir(null) ?: context.filesDir
    StatFs(directory.absolutePath).availableBytes.takeIf { it >= 0L }
} catch (_: Exception) {
    null
}

private fun readBattery(context: Context): BatterySnapshot? = try {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val percent = if (level >= 0 && scale > 0) {
        (level * 100 / scale).coerceIn(0, 100)
    } else {
        null
    }
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        .takeIf { it > 0 }
        ?.div(10f)
    BatterySnapshot(levelPercent = percent, isCharging = charging, temperatureCelsius = temperature)
} catch (_: Exception) {
    null
}