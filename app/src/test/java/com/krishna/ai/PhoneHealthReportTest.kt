package com.krishna.ai

import com.krishna.ai.device.AppUsageItem
import com.krishna.ai.device.BatteryReport
import com.krishna.ai.device.DeviceInfo
import com.krishna.ai.device.NetworkReport
import com.krishna.ai.device.PhoneHealthReportBuilder
import com.krishna.ai.device.StorageReport
import com.krishna.ai.device.UsageAccessReport
import com.krishna.ai.live.LiveAudioEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHealthReportTest {

    @Test
    fun flagsHeatLowBatteryLowStorageLowRamAndHonestUsageAccess() {
        val report = PhoneHealthReportBuilder.build(
            device = DeviceInfo("Pixel", "9", "16", 36, "tensor", isScreenOn = true, isDeviceLocked = false),
            battery = BatteryReport(15, isCharging = false, plugType = "None", temperatureC = 44.5f, voltageMv = 3700, healthLabel = "Overheat"),
            storage = StorageReport(totalGb = 128f, freeGb = 1.8f, usedPercent = 98, isLowSpace = true),
            ramFreeMb = 500L,
            ramTotalMb = 8192L,
            network = NetworkReport("Offline", isConnected = false, bluetoothEnabled = false),
            usage = UsageAccessReport(permissionGranted = false, topApps24h = emptyList())
        )
        assertTrue(report.overallScore < 40)
        assertTrue(report.issues.size >= 4)
        val text = report.toReadableSummary()
        assertTrue(text.contains("Usage Access permission off"))
        assertTrue(text.contains("Power OFF"))
        assertTrue(text.contains("44.5"))
    }

    @Test
    fun summarizesHealthyPhoneWithPermittedUsageApps() {
        val report = PhoneHealthReportBuilder.build(
            device = DeviceInfo("Samsung", "S25", "16", 36, "qcom", isScreenOn = true, isDeviceLocked = false),
            battery = BatteryReport(82, isCharging = true, plugType = "AC", temperatureC = 32f, voltageMv = 4200, healthLabel = "Good"),
            storage = StorageReport(totalGb = 256f, freeGb = 120f, usedPercent = 53, isLowSpace = false),
            ramFreeMb = 4200L,
            ramTotalMb = 12288L,
            network = NetworkReport("Wi-Fi", isConnected = true, bluetoothEnabled = true),
            usage = UsageAccessReport(permissionGranted = true, topApps24h = listOf(AppUsageItem("com.youtube", "YouTube", 200)))
        )
        assertEquals(100, report.overallScore)
        assertTrue(report.issues.isEmpty())
        assertTrue(report.toReadableSummary().contains("YouTube (200m)"))
    }

    @Test
    fun computesNormalizedRmsForSilenceAndLoudSignal() {
        val silence = ByteArray(320)
        assertEquals(0f, LiveAudioEngine.computeRmsNormalized(silence, silence.size), 0.001f)
        val loud = ByteArray(320)
        var i = 0
        while (i + 1 < loud.size) {
            loud[i] = 0x00
            loud[i + 1] = 0x40 // +16384 (~0.5FS)
            i += 2
        }
        assertTrue(LiveAudioEngine.computeRmsNormalized(loud, loud.size) > 0.5f)
    }
}
