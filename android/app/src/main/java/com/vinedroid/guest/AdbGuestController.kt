package com.vinedroid.guest

import com.vinedroid.diagnostics.DiagnosticLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

object AdbGuestController {

    fun validateApkForInstall(apkFile: File): Result<Unit> {
        if (!apkFile.exists() || !apkFile.isFile) {
            return Result.failure(IllegalArgumentException("APK file not found: ${apkFile.absolutePath}"))
        }
        if (!apkFile.name.endsWith(".apk", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Selected file is not an .apk package: ${apkFile.name}"))
        }
        if (apkFile.length() < 100L) {
            return Result.failure(IllegalArgumentException("APK file appears truncated (${apkFile.length()} bytes)."))
        }
        return Result.success(Unit)
    }

    fun buildAdbSyncTransportCommand(host: String, port: Int, command: String): ByteArray {
        val payload = command.toByteArray(Charsets.UTF_8)
        val header = String.format("%04x", payload.size).toByteArray(Charsets.US_ASCII)
        return header + payload
    }

    suspend fun probeGuestAdbPort(
        host: String = "127.0.0.1",
        port: Int = 5555,
        timeoutMs: Int = 1000
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
        }
    }

    suspend fun installApkOverTcp(
        host: String,
        port: Int,
        apkFile: File,
        logger: DiagnosticLogger
    ): Result<String> = withContext(Dispatchers.IO) {
        val validation = validateApkForInstall(apkFile)
        if (validation.isFailure) {
            return@withContext Result.failure(validation.exceptionOrNull()!!)
        }

        val portCheck = probeGuestAdbPort(host, port)
        if (portCheck.isFailure) {
            val msg = "Guest ADB port $host:$port is not reachable: ${portCheck.exceptionOrNull()?.message}"
            logger.error("AdbGuestController", msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        // Full ADB RSA key auth + CNXN/OPEN/WRTE/CLSE sync protocol requires an ADB client binary or full ADB protocol implementation.
        val msg = "Guest ADB TCP port $host:$port is open, and APK '${apkFile.name}' (${apkFile.length()} bytes) is validated, " +
            "but RSA-authenticated ADB sync push requires an embedded adb client binary."
        logger.warn("AdbGuestController", msg)
        Result.failure(UnsupportedOperationException(msg))
    }
}
