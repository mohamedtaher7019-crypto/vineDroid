package com.vinedroid.domain.model

enum class CompatibilityStatus {
    SUPPORTED,
    DEGRADED_TCG_ONLY,
    UNSUPPORTED
}

enum class CheckSeverity {
    PASS,
    WARN,
    FAIL
}

data class CompatibilityCheckItem(
    val title: String,
    val actualValue: String,
    val requirement: String,
    val severity: CheckSeverity,
    val detail: String
)

data class HostHardwareSnapshot(
    val androidSdkInt: Int,
    val androidRelease: String,
    val deviceModel: String,
    val supportedAbis: List<String>,
    val supported64BitAbis: List<String>,
    val supported32BitAbis: List<String>,
    val is64BitUserspace: Boolean,
    val cpuHardwareDescription: String,
    val cpuSupportsArmv8OrAarch64: Boolean,
    val cpuCoreCount: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeStorageBytes: Long,
    val kvmDevicePresent: Boolean,
    val kvmAccessible: Boolean
)

data class CompatibilityReport(
    val snapshot: HostHardwareSnapshot,
    val overallStatus: CompatibilityStatus,
    val checks: List<CompatibilityCheckItem>,
    val canBootSelectedProfile: Boolean,
    val summaryMessage: String
)
