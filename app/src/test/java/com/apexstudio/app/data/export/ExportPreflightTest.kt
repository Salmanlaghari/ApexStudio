package com.apexstudio.app.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportPreflightTest {

    private fun resources(
        availableRamBytes: Long = 4L * 1024L * 1024L * 1024L,
        isLowMemory: Boolean = false,
        freeStorageBytes: Long? = 8L * 1024L * 1024L * 1024L,
        payloadBytes: Long = 100L * 1024L * 1024L,
        durationMs: Long = 30_000L,
        resolution: String = "720P",
        battery: BatterySnapshot? = BatterySnapshot(
            levelPercent = 80,
            isCharging = true,
            temperatureCelsius = 35f
        )
    ) = DeviceResources(
        availableRamBytes = availableRamBytes,
        totalRamBytes = 8L * 1024L * 1024L * 1024L,
        isLowMemory = isLowMemory,
        freeStorageBytes = freeStorageBytes,
        exportPayloadBytes = payloadBytes,
        estimatedDurationMs = durationMs,
        resolution = resolution,
        battery = battery
    )

    @Test
    fun shortExportWithPlentyResourcesIsClean() {
        val result = ExportPreflightRules.evaluate(resources())
        assertFalse(result.blocked)
        assertTrue(result.warnings.isEmpty())
        assertEquals(null, result.blockReason)
    }

    @Test
    fun lowRamWarnsButAllowsContinuing() {
        val result = ExportPreflightRules.evaluate(
            resources(availableRamBytes = 1_200L * 1024L * 1024L)
        )
        assertFalse(result.blocked)
        assertTrue(result.warnings.any { it.contains("Low memory") })
    }

    @Test
    fun insufficientStorageBlocksWithExplanation() {
        val result = ExportPreflightRules.evaluate(
            resources(freeStorageBytes = 50L * 1024L * 1024L, payloadBytes = 100L * 1024L * 1024L)
        )
        assertTrue(result.blocked)
        assertFalse(result.canContinue)
        assertNotNull(result.blockReason)
        assertTrue(result.blockReason!!.contains("Not enough free storage"))
    }

    @Test
    fun lowButEnoughStorageWarns() {
        val required = ExportPreflightRules.requiredBytes(100L * 1024L * 1024L)
        val free = (required * 1.1).toLong()
        val result = ExportPreflightRules.evaluate(
            resources(freeStorageBytes = free, payloadBytes = 100L * 1024L * 1024L)
        )
        assertFalse(result.blocked)
        assertTrue(result.warnings.any { it.contains("Storage is getting full") })
    }

    @Test
    fun unknownStorageDoesNotBlock() {
        val result = ExportPreflightRules.evaluate(
            resources(freeStorageBytes = null)
        )
        assertFalse(result.blocked)
    }

    @Test
    fun longExportWarnsAboutBatteryAndHeat() {
        val result = ExportPreflightRules.evaluate(
            resources(
                durationMs = 6L * 60L * 1000L,
                resolution = "1080P",
                battery = BatterySnapshot(
                    levelPercent = 15,
                    isCharging = false,
                    temperatureCelsius = 45f
                )
            )
        )
        assertFalse(result.blocked)
        assertTrue(result.warnings.any { it.contains("Long export") })
        assertTrue(result.warnings.any { it.contains("Battery is at 15%") })
        assertTrue(result.warnings.any { it.contains("Device temperature is about 45°C") })
        assertTrue(result.warnings.any { it.contains("plug") })
    }

    @Test
    fun longExportWarnsEvenWhenChargingAndCool() {
        val result = ExportPreflightRules.evaluate(
            resources(
                durationMs = 5L * 60L * 1000L,
                resolution = "720P",
                battery = BatterySnapshot(levelPercent = 80, isCharging = true, temperatureCelsius = 30f)
            )
        )
        assertFalse(result.blocked)
        assertTrue(result.warnings.any { it.contains("Long export") })
        assertTrue(result.warnings.any { it.contains("plug the phone in") })
        assertTrue(result.warnings.none { it.contains("Device temperature") })
    }

    @Test
    fun lowBatteryAloneDoesNotWarnOnAShortExport() {
        val result = ExportPreflightRules.evaluate(
            resources(
                durationMs = 30_000L,
                battery = BatterySnapshot(levelPercent = 5, isCharging = false, temperatureCelsius = 25f)
            )
        )
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun longExportThresholds() {
        assertTrue(ExportPreflightRules.isLongExport(5 * 60_000L + 1, "720P"))
        assertFalse(ExportPreflightRules.isLongExport(4 * 60_000L, "720P"))
        assertTrue(ExportPreflightRules.isLongExport(90_000L, "1080P"))
        assertFalse(ExportPreflightRules.isLongExport(89_999L, "1080P"))
        assertTrue(ExportPreflightRules.isLongExport(2 * 60_000L, "4K"))
        assertFalse(ExportPreflightRules.isLongExport(2 * 60_000L, "720P"))
    }

    @Test
    fun requiredBytesKeepsSixtyFourMegabyteMinimumHeadroom() {
        val payload = 1_000L
        assertEquals(64L * 1024L * 1024L + payload, ExportPreflightRules.requiredBytes(payload))
    }

    @Test
    fun requiredBytesAddsTenPercentAboveMinimumHeadroom() {
        val payload = 1_000L * 1024L * 1024L
        assertEquals(payload + payload / 10L, ExportPreflightRules.requiredBytes(payload))
    }
}