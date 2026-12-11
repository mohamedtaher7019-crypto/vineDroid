package com.vinedroid.domain.model

enum class GuestArchitecture(val abiName: String, val qemuMachine: String, val qemuCpu: String) {
    ARM64_V8A("arm64-v8a", "virt", "cortex-a57"),
    ARMEABI_V7A("armeabi-v7a", "virt", "cortex-a15")
}

enum class SupportedAndroidVersion(
    val apiLevel: Int,
    val displayName: String,
    val recommendedRamMb: Int,
    val minStorageGb: Int
) {
    ANDROID_14(34, "Android 14 (AOSP ARM64)", 2048, 8),
    ANDROID_13(33, "Android 13 (AOSP ARM64)", 2048, 8),
    ANDROID_12L(32, "Android 12L (AOSP ARM64)", 1536, 6)
}

enum class VmPipelineStage(val label: String) {
    DOWNLOAD("Download"),
    VERIFY("Verify SHA-256"),
    PREPARE("Prepare Storage"),
    CONFIGURE("Configure VM"),
    BOOT("Boot Engine"),
    VERIFY_BOOT("Verify Boot")
}

enum class VmRuntimeState {
    STOPPED,
    PREPARING,
    BOOTING,
    RUNNING,
    STOPPING,
    ERROR,
    ENGINE_NOT_AVAILABLE
}

data class SystemImageDescriptor(
    val id: String,
    val name: String,
    val androidVersion: SupportedAndroidVersion,
    val architecture: GuestArchitecture,
    val downloadUrl: String,
    val expectedSha256: String,
    val sizeBytes: Long,
    val licenseName: String,
    val sourceLabel: String,
    val isLocalOnly: Boolean = false
)

data class InstalledSystemImage(
    val descriptor: SystemImageDescriptor,
    val localPath: String,
    val verifiedSha256: String,
    val fileSizeBytes: Long,
    val verifiedAtEpochMs: Long
)

data class VirtualMachineProfile(
    val id: String,
    val name: String,
    val androidVersion: SupportedAndroidVersion,
    val architecture: GuestArchitecture,
    val imageId: String?,
    val ramMb: Int,
    val cpuCores: Int,
    val storageGb: Int,
    val vncPort: Int = 5901,
    val adbPort: Int = 5555,
    val forwardAdb: Boolean = true,
    val createdAtEpochMs: Long,
    val lastBootEpochMs: Long? = null
)

data class VmStoragePaths(
    val vmRootDir: String,
    val systemImagePath: String,
    val userdataImagePath: String,
    val cacheImagePath: String,
    val qmpSocketPath: String,
    val serialLogPath: String
)
