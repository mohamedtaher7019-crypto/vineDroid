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
        val libName = when (architecture) {
            GuestArchitecture.ARM64_V8A -> "libqemu-system-aarch64.so"
            GuestArchitecture.ARMEABI_V7A -> "libqemu-system-arm.so"
        }
        val binName = when (architecture) {
            GuestArchitecture.ARM64_V8A -> "qemu-system-aarch64"
            GuestArchitecture.ARMEABI_V7A -> "qemu-system-arm"
        }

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
                detail = "Missing $libName / $binName. Cross-compiled QEMU TCG Android native binaries are not yet packaged in jniLibs or files/engine."
            )

        if (!existing.canExecute()) {
            existing.setExecutable(true)
        }
        if (!existing.canExecute()) {
            return EngineAvailability.Unavailable(
                reason = EngineUnavailableReason.QEMU_NOT_EXECUTABLE,
                searchedPaths = searchedPaths,
                detail = "Found ${existing.absolutePath} but execute permission is denied (Android W^X / SELinux app_data_file restriction requires jniLibs packaging)."
            )
        }

        val probeResult = runCatching {
            val process = ProcessBuilder(existing.absolutePath, "--version")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(3, TimeUnit.SECONDS)
            val output = process.inputStream.bufferedReader().readText().trim()
            if (!finished) {
                process.destroyForcibly()
                return@runCatching Result.failure<String>(IllegalStateException("Timed out probing QEMU binary"))
            }
            if (process.exitValue() != 0) {
                return@runCatching Result.failure<String>(
                    IllegalStateException("QEMU --version failed (exit ${process.exitValue()}): $output")
                )
            }
            Result.success(output)
        }.getOrElse { Result.failure(it) }

        return probeResult.fold(
            onSuccess = { versionOut ->
                EngineAvailability.Available(
                    executablePath = existing.absolutePath,
                    resolvedAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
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
}
