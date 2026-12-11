package com.vinedroid

import com.vinedroid.compatibility.HostCompatibilityChecker
import com.vinedroid.domain.model.CheckSeverity
import com.vinedroid.domain.model.CompatibilityStatus
import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.HostHardwareSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatibilityCheckerTest {

    private fun base64BitSnapshot(
        availableRamMb: Long = 4096L,
        totalRamMb: Long = 8192L,
        freeStorageBytes: Long = 20L * 1024L * 1024L * 1024L
    ) = HostHardwareSnapshot(
        androidSdkInt = 34,
        androidRelease = "14",
        deviceModel = "Test ARM64 Device",
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        supported64BitAbis = listOf("arm64-v8a"),
        supported32BitAbis = listOf("armeabi-v7a"),
        is64BitUserspace = true,
        cpuHardwareDescription = "ARMv8 | asimd",
        cpuSupportsArmv8OrAarch64 = true,
        cpuCoreCount = 8,
        totalRamMb = totalRamMb,
        availableRamMb = availableRamMb,
        freeStorageBytes = freeStorageBytes,
        kvmDevicePresent = false,
        kvmAccessible = false
    )

    @Test
    fun `64-bit host without engine reports UNSUPPORTED and cannot boot`() {
        val report = HostCompatibilityChecker.evaluate(
            snapshot = base64BitSnapshot(),
            guestArch = GuestArchitecture.ARM64_V8A,
            requestedRamMb = 2048,
            requestedStorageGb = 8,
            engineAvailable = false
        )

        assertEquals(CompatibilityStatus.UNSUPPORTED, report.overallStatus)
        assertFalse(report.canBootSelectedProfile)
        assertTrue(report.summaryMessage.contains("ENGINE_NOT_AVAILABLE"))
    }

    @Test
    fun `64-bit host with QEMU TCG and no KVM reports DEGRADED_TCG_ONLY and can boot`() {
        val report = HostCompatibilityChecker.evaluate(
            snapshot = base64BitSnapshot(),
            guestArch = GuestArchitecture.ARM64_V8A,
            requestedRamMb = 2048,
            requestedStorageGb = 8,
            engineAvailable = true
        )

        assertEquals(CompatibilityStatus.DEGRADED_TCG_ONLY, report.overallStatus)
        assertTrue(report.canBootSelectedProfile)
    }

    @Test
    fun `ARMv8 CPU with 32-bit Android userspace is NOT misclassified as 64-bit`() {
        val thirtyTwoBitUserspace = base64BitSnapshot().copy(
            supportedAbis = listOf("armeabi-v7a", "armeabi"),
            supported64BitAbis = emptyList(),
            supported32BitAbis = listOf("armeabi-v7a", "armeabi"),
            is64BitUserspace = false,
            cpuSupportsArmv8OrAarch64 = true
        )

        val report = HostCompatibilityChecker.evaluate(
            snapshot = thirtyTwoBitUserspace,
            guestArch = GuestArchitecture.ARM64_V8A,
            requestedRamMb = 2048,
            requestedStorageGb = 8,
            engineAvailable = true
        )

        val abiCheck = report.checks.first { it.title == "Userspace & Host ABI" }
        assertEquals(CheckSeverity.FAIL, abiCheck.severity)
        assertEquals(CompatibilityStatus.UNSUPPORTED, report.overallStatus)
        assertFalse(report.canBootSelectedProfile)
    }

    @Test
    fun `insufficient host RAM fails without forcing boot`() {
        val lowRam = base64BitSnapshot(availableRamMb = 1024L, totalRamMb = 2048L)
        val report = HostCompatibilityChecker.evaluate(
            snapshot = lowRam,
            guestArch = GuestArchitecture.ARM64_V8A,
            requestedRamMb = 2048,
            requestedStorageGb = 8,
            engineAvailable = true
        )

        val ramCheck = report.checks.first { it.title == "Host Memory (RAM)" }
        assertEquals(CheckSeverity.FAIL, ramCheck.severity)
        assertFalse(report.canBootSelectedProfile)
    }
}
