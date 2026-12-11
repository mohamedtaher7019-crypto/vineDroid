package com.vinedroid

import com.vinedroid.storage.Sha256Verifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class Sha256VerifierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `verifyFile succeeds when SHA-256 matches`() {
        val file = tempFolder.newFile("test-image.img")
        val content = "VineDroid-AOSP-Test-Payload".toByteArray()
        file.writeBytes(content)
        val expected = Sha256Verifier.computeSha256(content)

        val result = Sha256Verifier.verifyFile(file, expected.uppercase())
        assertTrue(result is Sha256Verifier.VerificationResult.Matched)
        assertEquals(expected, (result as Sha256Verifier.VerificationResult.Matched).sha256)
    }

    @Test
    fun `verifyFile detects mismatch`() {
        val file = tempFolder.newFile("corrupt.img")
        file.writeText("corrupted payload")
        val wrongHash = "0".repeat(64)

        val result = Sha256Verifier.verifyFile(file, wrongHash)
        assertTrue(result is Sha256Verifier.VerificationResult.Mismatch)
    }

    @Test
    fun `verifyFile rejects invalid hash format`() {
        val file = tempFolder.newFile("any.img")
        file.writeText("data")

        val result = Sha256Verifier.verifyFile(file, "not-a-sha256")
        assertTrue(result is Sha256Verifier.VerificationResult.InvalidFormat)
        assertFalse(Sha256Verifier.isValidSha256Format("1234"))
    }

    @Test
    fun `verifyFile reports missing file`() {
        val missing = File(tempFolder.root, "does-not-exist.img")
        val result = Sha256Verifier.verifyFile(missing, "a".repeat(64))
        assertTrue(result is Sha256Verifier.VerificationResult.FileMissing)
    }
}
