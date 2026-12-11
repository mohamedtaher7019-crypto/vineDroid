package com.vinedroid.engine

import android.content.Context
import android.os.Build
import com.vinedroid.domain.model.EngineAvailability
import com.vinedroid.domain.model.EngineUnavailableReason
import com.vinedroid.domain.model.GuestArchitecture
import java.io.File
import java.util.concurrent.TimeUnit

class QemuEngineDetector(private val context: Context) {

    fun detect(architecture: GuestArchitecture = GuestArchitecture.ARM64_V8A): EngineAvailability {
        // QEMU ARM64 guest emulator binary is named libqemu-system-aarch64.so regardless of host ABI
        // so PackageManager extracts it into nativeLibraryDir with executable SELinux context.
        val libName = "libqemu-system-aarch64.so"
        val binName = "qemu-system-aarch64"

        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        val engineDir = File(context.filesDir, "engine").absolutePath
        val candidates = listOf(
            File(nativeLibDir, libName),
            File(engineDir, binName),
            File(engineDir, libName)
        )
        val searchedPaths = candidates.map { it.absolutePath }

        val existing = candidates.firstOrNull { it.exists() && it.isFile }
            ?: return EngineAvailability.Unavailable(
                reason = EngineUnavailableReason.QEMU_BINARY_MISSING,
                searchedPaths = searchedPaths,
                detail = "Missing $libName / $binName. Build QEMU TCG native binary for this host ABI (${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"})."
            )

        // Verify via native C JNI ELF inspector (and fallback Kotlin ELF check) that this is a real Android PIE ELF binary > 512 KB.
        val elf = VineDroidNativeBridge.inspectBinary(existing)
        if (!elf.isValidElf || !elf.isPieOrSharedObject || elf.fileSizeBytes < MIN_VALID_QEMU_BYTES) {
            return EngineAvailability.Unavailable(
                reason = EngineUnavailableReason.INVALID_OR_STUB_BINARY,
                searchedPaths = searchedPaths,
                detail = "Rejected ${existing.absolutePath}: invalid ELF/non-PIE or stub file " +
                    "(validElf=${elf.isValidElf}, elfType=${elf.elfType}, size=${elf.fileSizeBytes} bytes, reason=${elf.errorReason})."
            )
        }

        val hostSupportedAbis = Build.SUPPORTED_ABIS.toList()
        if (elf.machineAbi != "unknown" && hostSupportedAbis.isNotEmpty() && !hostSupportedAbis.contains(elf.machineAbi)) {
            return EngineAvailability.Unavailable(
                reason = EngineUnavailableReason.QEMU_ABI_MISMATCH,
                searchedPaths = searchedPaths,
                detail = "ELF ABI '${elf.machineAbi}' (machine=${elf.machineCode}) is incompatible with host ABIs ${hostSupportedAbis.joinToString()}."
            )
        }

        if (!existing.canExecute()) {
            existing.setExecutable(true)
        }
        if (!existing.canExecute() || !elf.isExecutable) {
            return EngineAvailability.Unavailable(
                reason = EngineUnavailableReason.QEMU_NOT_EXECUTABLE,
                searchedPaths = searchedPaths,
                detail = "Found ${existing.absolutePath} (${elf.machineAbi}, ${elf.fileSizeBytes} bytes) but execute permission is denied."
            )
        }

        val probeResult = runCatching {
            val pb = ProcessBuilder(existing.absolutePath, "--version")
                .redirectErrorStream(true)
            pb.environment()["HOME"] = context.filesDir.absolutePath
            pb.environment()["TMPDIR"] = context.cacheDir.absolutePath

            val process = pb.start()
            val finished = process.waitFor(5, TimeUnit.SECONDS)
            val output = process.inputStream.bufferedReader().readText().trim()
            if (!finished) {
                process.destroyForcibly()
                return@runCatching Result.failure<String>(IllegalStateException("Timed out running QEMU --version"))
            }
            if (process.exitValue() != 0) {
                return@runCatching Result.failure<String>(
                    IllegalStateException("QEMU --version failed (exit ${process.exitValue()}): $output")
                )
            }
            if (!output.contains("QEMU", ignoreCase = true)) {
                return@runCatching Result.failure<String>(
                    IllegalStateException("Unexpected --version output (not genuine QEMU): $output")
                )
            }
            Result.success(output)
        }.getOrElse { Result.failure(it) }

        return probeResult.fold(
            onSuccess = { versionOut ->
                EngineAvailability.Available(
                    executablePath = existing.absolutePath,
                    resolvedAbi = "${elf.machineAbi} (JNI:${VineDroidNativeBridge.getBuildAbi()})",
                    versionOutput = versionOut.lineSequence().firstOrNull().orEmpty()
                )
            },
            onFailure = { error ->
                EngineAvailability.Unavailable(
                    reason = EngineUnavailableReason.MISSING_SHARED_LIBRARIES,
                    searchedPaths = searchedPaths,
                    detail = "QEMU failed startup probe: ${error.message}"
                )
            }
        )
    }

    companion object {
        private const val MIN_VALID_QEMU_BYTES = 512L * 1024L
    }
}
