package com.vinedroid

import com.vinedroid.guest.AdbGuestController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AdbProtocolValidatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `rejects non-apk and truncated apk files`() {
        val txt = tempFolder.newFile("notes.txt").apply { writeText("hello") }
        assertTrue(AdbGuestController.validateApkForInstall(txt).isFailure)

        val tinyApk = tempFolder.newFile("tiny.apk").apply { writeBytes(ByteArray(16)) }
        assertTrue(AdbGuestController.validateApkForInstall(tinyApk).isFailure)

        val validStubApk = tempFolder.newFile("sample.apk").apply { writeBytes(ByteArray(512)) }
        assertTrue(AdbGuestController.validateApkForInstall(validStubApk).isSuccess)
    }

    @Test
    fun `formats 4-hex length prefixed ADB transport command`() {
        val packet = AdbGuestController.buildAdbSyncTransportCommand("127.0.0.1", 5555, "host:version")
        assertEquals("000chost:version", String(packet, Charsets.US_ASCII))
    }
}
