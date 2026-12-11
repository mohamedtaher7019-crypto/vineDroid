package com.vinedroid.storage

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

object Sha256Verifier {

    private val hexRegex = Regex("^[0-9a-fA-F]{64}$")

    fun isValidSha256Format(hash: String): Boolean = hexRegex.matches(hash.trim())

    fun computeSha256(file: File): String {
        require(file.exists() && file.isFile) { "File does not exist: ${file.absolutePath}" }
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
        FileInputStream(file).use { input ->
            while (true) {
                val bytesRead = input.read(buffer)
                if (bytesRead <= 0) break
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    fun verifyFile(file: File, expectedSha256: String): VerificationResult {
        val normalizedExpected = expectedSha256.trim().lowercase()
        if (!isValidSha256Format(normalizedExpected)) {
            return VerificationResult.InvalidFormat(expectedSha256)
        }
        if (!file.exists() || !file.isFile) {
            return VerificationResult.FileMissing(file.absolutePath)
        }
        val actual = computeSha256(file).lowercase()
        return if (actual == normalizedExpected) {
            VerificationResult.Matched(actual)
        } else {
            VerificationResult.Mismatch(expected = normalizedExpected, actual = actual)
        }
    }

    sealed class VerificationResult {
        data class Matched(val sha256: String) : VerificationResult()
        data class Mismatch(val expected: String, val actual: String) : VerificationResult()
        data class InvalidFormat(val rawInput: String) : VerificationResult()
        data class FileMissing(val path: String) : VerificationResult()
    }
}
