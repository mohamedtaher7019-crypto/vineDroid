package com.vinedroid

import com.vinedroid.engine.VineDroidNativeBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ElfInspectionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `parses valid ELF64 AArch64 PIE header`() {
        val hdr = ByteArray(20)
        hdr[0] = 0x7F
        hdr[1] = 'E'.code.toByte()
        hdr[2] = 'L'.code.toByte()
        hdr[3] = 'F'.code.toByte()
        hdr[4] = 2 // ELFCLASS64
        hdr[16] = 3 // ET_DYN (Android PIE)
        hdr[17] = 0
        hdr[18] = (183 and 0xFF).toByte() // EM_AARCH64 = 183
        hdr[19] = 0

        val res = VineDroidNativeBridge.parseElfHeaderBytes(hdr, 8_000_000L, true)
        assertTrue(res.isValidElf)
        assertTrue(res.isPieOrSharedObject)
        assertEquals(64, res.elfBits)
        assertEquals(183, res.machineCode)
        assertEquals("arm64-v8a", res.machineAbi)
        assertTrue(res.isExecutable)
    }

    @Test
    fun `parses valid ELF32 ARM PIE header`() {
        val hdr = ByteArray(20)
        hdr[0] = 0x7F
        hdr[1] = 'E'.code.toByte()
        hdr[2] = 'L'.code.toByte()
        hdr[3] = 'F'.code.toByte()
        hdr[4] = 1 // ELFCLASS32
        hdr[16] = 3 // ET_DYN (Android PIE)
        hdr[17] = 0
        hdr[18] = 40 // EM_ARM = 40
        hdr[19] = 0

        val res = VineDroidNativeBridge.parseElfHeaderBytes(hdr, 7_000_000L, true)
        assertTrue(res.isValidElf)
        assertTrue(res.isPieOrSharedObject)
        assertEquals(32, res.elfBits)
        assertEquals(40, res.machineCode)
        assertEquals("armeabi-v7a", res.machineAbi)
    }

    @Test
    fun `rejects non-ELF text stub file`() {
        val stubFile = tempFolder.newFile("libqemu-system-aarch64.so").apply {
            writeText("#!/bin/sh\necho fake qemu\n")
        }
        val res = VineDroidNativeBridge.inspectBinaryPureKotlin(stubFile)
        assertFalse(res.isValidElf)
        assertEquals("not_elf", res.errorReason)
    }
}
