package com.vinedroid.compatibility

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.StatFs
import com.vinedroid.domain.model.CheckSeverity
import com.vinedroid.domain.model.CompatibilityCheckItem
import com.vinedroid.domain.model.CompatibilityReport
import com.vinedroid.domain.model.CompatibilityStatus
import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.HostHardwareSnapshot
import java.io.File

object HostCompatibilityChecker {

    private const val MIN_ANDROID_SDK = 26 // Android 8.0
    private const val MIN_FREE_RAM_MB = 1536L
    private const val MIN_TOTAL_RAM_MB = 3072L

    fun collectSnapshot(context: Context): HostHardwareSnapshot {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val statFs = StatFs(context.filesDir.absolutePath)
        val freeStorageBytes = statFs.availableBytes

        val cpuInfo = readCpuInfoSummary()
        val kvmFile = File("/dev/kvm")

        return HostHardwareSnapshot(
            androidSdkInt = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            supported64BitAbis = Build.SUPPORTED_64_BIT_ABIS.toList(),
            supported32BitAbis = Build.SUPPORTED_32_BIT_ABIS.toList(),
            is64BitUserspace = Process.is64Bit(),
            cpuHardwareDescription = cpuInfo.summary,
            cpuSupportsArmv8OrAarch64 = cpuInfo.isArm64Capable || Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"),
            cpuCoreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            availableRamMb = memInfo.availMem / (1024L * 1024L),
            freeStorageBytes = freeStorageBytes,
            kvmDevicePresent = kvmFile.exists(),
            kvmAccessible = kvmFile.exists() && kvmFile.canRead() && kvmFile.canWrite()
        )
    }

    fun evaluate(
        snapshot: HostHardwareSnapshot,
        guestArch: GuestArchitecture,
        requestedRamMb: Int,
        requestedStorageGb: Int,
        engineAvailable: Boolean
    ): CompatibilityReport {
        val checks = mutableListOf<CompatibilityCheckItem>()

        // 1. Android SDK version
        val sdkSeverity = if (snapshot.androidSdkInt >= MIN_ANDROID_SDK) CheckSeverity.PASS else CheckSeverity.FAIL
        checks += CompatibilityCheckItem(
            title = "Android Host SDK",
            actualValue = "Android ${snapshot.androidRelease} (API ${snapshot.androidSdkInt})",
            requirement = "API $MIN_ANDROID_SDK+",
            severity = sdkSeverity,
            detail = if (sdkSeverity == CheckSeverity.PASS) {
                "Host Android API level meets process and storage requirements."
            } else {
                "Host Android API ${snapshot.androidSdkInt} is below minimum API $MIN_ANDROID_SDK."
            }
        )

        // 2. Host ABI & 32-bit vs 64-bit userspace distinction
        val hasArm64Abi = snapshot.supported64BitAbis.contains("arm64-v8a")
        val userspaceCheckSeverity = when {
            snapshot.is64BitUserspace && hasArm64Abi -> CheckSeverity.PASS
            snapshot.cpuSupportsArmv8OrAarch64 && !snapshot.is64BitUserspace -> CheckSeverity.FAIL
            guestArch == GuestArchitecture.ARM64_V8A && !hasArm64Abi -> CheckSeverity.FAIL
            else -> CheckSeverity.WARN
        }
        val userspaceDetail = when {
            snapshot.is64BitUserspace && hasArm64Abi ->
                "64-bit Android userspace active (${snapshot.supported64BitAbis.joinToString()})."
            snapshot.cpuSupportsArmv8OrAarch64 && !snapshot.is64BitUserspace ->
                "Hardware reports ARMv8/AArch64 CPU, but Android OS is running a 32-bit userspace. " +
                    "32-bit userspace cannot execute 64-bit QEMU binaries or allocate >2-3GB VM guest RAM safely."
            else ->
                "Host ABIs: ${snapshot.supportedAbis.joinToString().ifEmpty { "none" }} (64-bit process: ${snapshot.is64BitUserspace})."
        }
        checks += CompatibilityCheckItem(
            title = "Userspace & Host ABI",
            actualValue = if (snapshot.is64BitUserspace) "64-bit (${snapshot.supported64BitAbis.joinToString()})" else "32-bit (${snapshot.supported32BitAbis.joinToString()})",
            requirement = "64-bit arm64-v8a userspace for ARM64 guest",
            severity = userspaceCheckSeverity,
            detail = userspaceDetail
        )

        // 3. CPU capabilities
        val cpuSeverity = if (snapshot.cpuCoreCount >= 4) CheckSeverity.PASS else CheckSeverity.WARN
        checks += CompatibilityCheckItem(
            title = "CPU Capabilities",
            actualValue = "${snapshot.cpuCoreCount} cores — ${snapshot.cpuHardwareDescription}",
            requirement = "4+ cores recommended for QEMU TCG",
            severity = cpuSeverity,
            detail = if (snapshot.cpuCoreCount >= 4) {
                "Sufficient CPU cores for multi-threaded QEMU TCG execution."
            } else {
                "Fewer than 4 CPU cores; TCG emulation will be significantly slower."
            }
        )

        // 4. RAM & 32-bit virtual address space check (do not bypass host memory limits)
        val ramNeededWithOverheadMb = requestedRamMb + 512L
        val exceeds32BitAddressSpace = !snapshot.is64BitUserspace && requestedRamMb > 1024
        val ramSeverity = when {
            exceeds32BitAddressSpace -> CheckSeverity.FAIL
            snapshot.totalRamMb < MIN_TOTAL_RAM_MB -> CheckSeverity.FAIL
            snapshot.availableRamMb < requestedRamMb -> CheckSeverity.FAIL
            snapshot.availableRamMb < ramNeededWithOverheadMb -> CheckSeverity.WARN
            snapshot.availableRamMb < MIN_FREE_RAM_MB -> CheckSeverity.WARN
            else -> CheckSeverity.PASS
        }
        checks += CompatibilityCheckItem(
            title = "Host Memory (RAM)",
            actualValue = "${snapshot.availableRamMb} MB free / ${snapshot.totalRamMb} MB total",
            requirement = ">= ${ramNeededWithOverheadMb} MB free for ${requestedRamMb} MB guest" +
                if (!snapshot.is64BitUserspace) " (32-bit userspace max <=1024 MB)" else "",
            severity = ramSeverity,
            detail = when {
                exceeds32BitAddressSpace ->
                    "32-bit Android userspace limits per-process mmap space (~2-3 GB total); " +
                        "allocating ${requestedRamMb} MB guest RAM + QEMU TCG cache will fail or trigger LMK."
                ramSeverity == CheckSeverity.PASS -> "Enough free RAM for guest allocation plus host overhead."
                ramSeverity == CheckSeverity.WARN -> "Tight memory headroom; Android LMK may terminate background processes."
                else -> "Insufficient host RAM for requested ${requestedRamMb} MB guest VM."
            }
        )

        // 5. Storage check
        val requiredBytes = requestedStorageGb.toLong() * 1024L * 1024L * 1024L + (512L * 1024L * 1024L)
        val freeGb = snapshot.freeStorageBytes / (1024.0 * 1024.0 * 1024.0)
        val storageSeverity = if (snapshot.freeStorageBytes >= requiredBytes) CheckSeverity.PASS else CheckSeverity.FAIL
        checks += CompatibilityCheckItem(
            title = "Internal Storage",
            actualValue = String.format(java.util.Locale.US, "%.2f GB free", freeGb),
            requirement = "${requestedStorageGb}.5 GB free (disk + overhead)",
            severity = storageSeverity,
            detail = if (storageSeverity == CheckSeverity.PASS) {
                "Sufficient internal storage for virtual disk and system images."
            } else {
                "Insufficient storage for ${requestedStorageGb} GB virtual disk."
            }
        )

        // 6. Hardware Virtualization (/dev/kvm) vs QEMU TCG
        val virtSeverity = if (snapshot.kvmAccessible) CheckSeverity.PASS else CheckSeverity.WARN
        checks += CompatibilityCheckItem(
            title = "Virtualization Acceleration",
            actualValue = when {
                snapshot.kvmAccessible -> "/dev/kvm accessible"
                snapshot.kvmDevicePresent -> "/dev/kvm exists (access denied by SELinux/permissions)"
                else -> "No /dev/kvm (QEMU TCG software emulation required)"
            },
            requirement = "QEMU TCG supported without KVM",
            severity = virtSeverity,
            detail = if (snapshot.kvmAccessible) {
                "KVM device node accessible; hardware acceleration may be possible."
            } else {
                "Standard non-rooted Android apps cannot access /dev/kvm; VineDroid targets QEMU TCG."
            }
        )

        // 7. Virtualization Engine availability
        val engineSeverity = if (engineAvailable) CheckSeverity.PASS else CheckSeverity.FAIL
        checks += CompatibilityCheckItem(
            title = "Virtual Machine Engine (QEMU)",
            actualValue = if (engineAvailable) "QEMU binary present & executable" else "ENGINE_NOT_AVAILABLE",
            requirement = "libqemu-system-aarch64.so + runtime libs",
            severity = engineSeverity,
            detail = if (engineAvailable) {
                "QEMU TCG engine binary verified on device."
            } else {
                "Prebuilt QEMU ARM64 Android engine binary is not bundled in this build yet."
            }
        )

        val hasHardHardwareFailure = checks
            .filter { it.title != "Virtual Machine Engine (QEMU)" }
            .any { it.severity == CheckSeverity.FAIL }

        val overallStatus = when {
            hasHardHardwareFailure -> CompatibilityStatus.UNSUPPORTED
            !engineAvailable -> CompatibilityStatus.UNSUPPORTED
            checks.any { it.severity == CheckSeverity.WARN } -> CompatibilityStatus.DEGRADED_TCG_ONLY
            else -> CompatibilityStatus.SUPPORTED
        }

        val canBoot = !hasHardHardwareFailure && engineAvailable

        val summary = when {
            hasHardHardwareFailure ->
                "Device hardware/userspace does not meet requirements for ${guestArch.abiName} virtualization."
            !engineAvailable ->
                "Host device checks passed (${if (snapshot.kvmAccessible) "KVM" else "TCG mode"}), " +
                    "but QEMU engine binary is not installed (ENGINE_NOT_AVAILABLE)."
            else ->
                "Compatible for ${guestArch.abiName} guest boot via QEMU TCG."
        }

        return CompatibilityReport(
            snapshot = snapshot,
            overallStatus = overallStatus,
            checks = checks,
            canBootSelectedProfile = canBoot,
            summaryMessage = summary
        )
    }

    private data class CpuInfoParseResult(
        val summary: String,
        val isArm64Capable: Boolean
    )

    private fun readCpuInfoSummary(): CpuInfoParseResult {
        return runCatching {
            val lines = File("/proc/cpuinfo").readLines()
            val features = lines.firstOrNull { it.startsWith("Features", ignoreCase = true) }
                ?.substringAfter(":")?.trim().orEmpty()
            val hardware = lines.firstOrNull { it.startsWith("Hardware", ignoreCase = true) || it.startsWith("model name", ignoreCase = true) }
                ?.substringAfter(":")?.trim().orEmpty()
            val arch = lines.firstOrNull { it.startsWith("CPU architecture", ignoreCase = true) }
                ?.substringAfter(":")?.trim().orEmpty()
            val isArm64 = arch.contains("8") || features.contains("asimd", ignoreCase = true) ||
                Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a")
            val summary = listOfNotNull(
                hardware.takeIf { it.isNotBlank() },
                arch.takeIf { it.isNotBlank() }?.let { "ARMv$it" },
                features.takeIf { it.isNotBlank() }?.take(64)
            ).joinToString(" | ").ifBlank { Build.HARDWARE }
            CpuInfoParseResult(summary, isArm64)
        }.getOrElse {
            CpuInfoParseResult(Build.HARDWARE, Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"))
        }
    }
}
