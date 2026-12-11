package com.vinedroid

import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.SupportedAndroidVersion
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.storage.VmProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VmProfileRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `saved VM configuration persists across repository restarts`() {
        val dir = tempFolder.newFolder("profiles")
        val writerRepo = VmProfileRepository(dir)

        val profile = VirtualMachineProfile(
            id = "vm-1001",
            name = "AOSP-Test-Phone",
            androidVersion = SupportedAndroidVersion.ANDROID_14,
            architecture = GuestArchitecture.ARM64_V8A,
            imageId = "aosp-14-arm64-virt",
            ramMb = 2048,
            cpuCores = 4,
            storageGb = 8,
            vncPort = 5902,
            adbPort = 5557,
            forwardAdb = true,
            createdAtEpochMs = 1700000000000L,
            lastBootEpochMs = null
        )

        writerRepo.saveProfile(profile)

        val readerRepo = VmProfileRepository(dir)
        val loaded = readerRepo.getProfile("vm-1001")
        assertNotNull(loaded)
        assertEquals("AOSP-Test-Phone", loaded?.name)
        assertEquals(SupportedAndroidVersion.ANDROID_14, loaded?.androidVersion)
        assertEquals(2048, loaded?.ramMb)
        assertEquals(5902, loaded?.vncPort)

        readerRepo.deleteProfile("vm-1001")
        assertNull(readerRepo.getProfile("vm-1001"))
    }
}
