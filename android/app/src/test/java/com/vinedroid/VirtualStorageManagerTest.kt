package com.vinedroid

import com.vinedroid.diagnostics.DiagnosticLogger
import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.SupportedAndroidVersion
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.storage.VirtualStorageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

class VirtualStorageManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `prepareStorage creates virtual disks and preserves existing userdata across runs`() {
        val vmsDir = tempFolder.newFolder("vms")
        val sysImg = tempFolder.newFile("system.img").apply { writeText("system-image-stub") }
        val storageManager = VirtualStorageManager(vmsDir, DiagnosticLogger())

        val vm = VirtualMachineProfile(
            id = "vm-persist",
            name = "PersistTest",
            androidVersion = SupportedAndroidVersion.ANDROID_14,
            architecture = GuestArchitecture.ARM64_V8A,
            imageId = "aosp-14-arm64-virt",
            ramMb = 2048,
            cpuCores = 4,
            storageGb = 1,
            createdAtEpochMs = 1L
        )

        val firstRun = storageManager.prepareStorage(vm, sysImg.absolutePath)
        assertTrue(firstRun.isSuccess)
        val paths = firstRun.getOrThrow()

        // Simulate guest writing data to userdata.img
        val marker = "GUEST_PERSISTED_DATA".toByteArray()
        RandomAccessFile(File(paths.userdataImagePath), "rw").use { raf ->
            raf.seek(0)
            raf.write(marker)
        }

        // Second preparation must preserve userdata.img bytes
        val secondRun = storageManager.prepareStorage(vm, sysImg.absolutePath)
        assertTrue(secondRun.isSuccess)
        val readBack = ByteArray(marker.size)
        RandomAccessFile(File(secondRun.getOrThrow().userdataImagePath), "r").use { raf ->
            raf.seek(0)
            raf.readFully(readBack)
        }
        assertEquals("GUEST_PERSISTED_DATA", String(readBack))
    }
}
