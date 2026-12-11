package com.vinedroid.engine

import java.io.File
import java.io.FileInputStream

data class ElfInspectionResult(
    val isValidElf: Boolean,
    val elfBits: Int,
    val elfType: Int,
    val machineCode: Int,
    val machineAbi: String,
    val fileSizeBytes: Long,
    val isExecutable: Boolean,
    val errorReason: String? = null
) {
    val isPieOrSharedObject: Boolean
        get() = elfType == 3
}

object VineDroidNativeBridge {

    private val libraryLoaded: Boolean = try {
        System.loadLibrary("vinedroid_qemu")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    fun isJniLoaded(): Boolean = libraryLoaded

    fun getBuildAbi(): String {
        return if (libraryLoaded) nativeGetBuildAbi() else "jni_not_loaded"
    }

    fun inspectBinary(file: File): ElfInspectionResult {
        if (libraryLoaded) {
            val raw = nativeInspectQemuBinary(file.absolutePath)
            parseNativeInspection(raw, file.length(), file.canExecute())?.let { return it }
        }
        return inspectBinaryPureKotlin(file)
    }

    fun inspectBinaryPureKotlin(file: File): ElfInspectionResult {
        if (!file.exists() || !file.isFile) {
            return ElfInspectionResult(false, 0, 0, 0, "unknown", 0L, false, "missing_file")
        }
        val size = file.length()
        if (size < 20L) {
            return ElfInspectionResult(false, 0, 0, 0, "unknown", size, file.canExecute(), "truncated_header")
        }
        val hdr = ByteArray(20)
        FileInputStream(file).use { input ->
            val read = input.read(hdr)
            if (read < 20) {
                return ElfInspectionResult(false, 0, 0, 0, "unknown", size, file.canExecute(), "truncated_header")
            }
        }
        return parseElfHeaderBytes(hdr, size, file.canExecute())
    }

    fun parseElfHeaderBytes(
        hdr: ByteArray,
        fileSizeBytes: Long,
        isExecutable: Boolean
    ): ElfInspectionResult {
        if (hdr.size < 20) {
            return ElfInspectionResult(false, 0, 0, 0, "unknown", fileSizeBytes, isExecutable, "truncated_header")
        }
        val isElf = hdr[0] == 0x7F.toByte() &&
            hdr[1] == 'E'.code.toByte() &&
            hdr[2] == 'L'.code.toByte() &&
            hdr[3] == 'F'.code.toByte()
        if (!isElf) {
            return ElfInspectionResult(false, 0, 0, 0, "unknown", fileSizeBytes, isExecutable, "not_elf")
        }

        val elfClass = hdr[4].toInt() and 0xFF
        val elfBits = when (elfClass) {
            1 -> 32
            2 -> 64
            else -> 0
        }
        val elfType = (hdr[16].toInt() and 0xFF) or ((hdr[17].toInt() and 0xFF) shl 8)
        val machine = (hdr[18].toInt() and 0xFF) or ((hdr[19].toInt() and 0xFF) shl 8)
        val machineAbi = when (machine) {
            183 -> "arm64-v8a"
            40 -> "armeabi-v7a"
            62 -> "x86_64"
            3 -> "x86"
            else -> "unknown"
        }
        return ElfInspectionResult(
            isValidElf = true,
            elfBits = elfBits,
            elfType = elfType,
            machineCode = machine,
            machineAbi = machineAbi,
            fileSizeBytes = fileSizeBytes,
            isExecutable = isExecutable
        )
    }

    private fun parseNativeInspection(
        raw: String,
        fallbackSize: Long,
        fallbackExec: Boolean
    ): ElfInspectionResult? {
        if (raw.startsWith("ERR|")) {
            val reason = raw.removePrefix("ERR|")
            return ElfInspectionResult(false, 0, 0, 0, "unknown", fallbackSize, fallbackExec, reason)
        }
        if (!raw.startsWith("OK|")) return null
        val fields = raw.split("|").drop(1).associate { token ->
            val idx = token.indexOf('=')
            if (idx > 0) token.substring(0, idx) to token.substring(idx + 1) else token to ""
        }
        val elfClass = fields["elfClass"]?.toIntOrNull() ?: 0
        val elfBits = if (elfClass == 2) 64 else if (elfClass == 1) 32 else 0
        return ElfInspectionResult(
            isValidElf = true,
            elfBits = elfBits,
            elfType = fields["elfType"]?.toIntOrNull() ?: 0,
            machineCode = fields["machine"]?.toIntOrNull() ?: 0,
            machineAbi = fields["machineAbi"] ?: "unknown",
            fileSizeBytes = fields["size"]?.toLongOrNull() ?: fallbackSize,
            isExecutable = fields["exec"] == "true"
        )
    }

    private external fun nativeGetBuildAbi(): String
    private external fun nativeInspectQemuBinary(binaryPath: String): String
}
