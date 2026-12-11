package com.vinedroid

import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.SupportedAndroidVersion
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.domain.model.VmStoragePaths
import com.vinedroid.engine.QemuCommandBuilder
import org.junit.Assert.assertTrue
import org.junit.Test

class QemuCommandBuilderTest {

    @Test
    fun `builds QEMU TCG command with virt machine, cortex-a57, and VNC loopback`() {
        val vm = VirtualMachineProfile(
            id = "vm-1",
            name = "ARM64-Guest",
            androidVersion = SupportedAndroidVersion.ANDROID_14,
            architecture = GuestArchitecture.ARM64_V8A,
            imageId = "aosp-14-arm64-virt",
            ramMb = 2048,
            cpuCores = 4,
            storageGb = 8,
            vncPort = 5903,
            adbPort = 5555,
            forwardAdb = true,
            createdAtEpochMs = 100L
        )
        val storage = VmStoragePaths(
            vmRootDir = "/tmp/vm-1",
            systemImagePath = "/tmp/images/system.img",
            userdataImagePath = "/tmp/vm-1/userdata.img",
            cacheImagePath = "/tmp/vm-1/cache.img",
            qmpSocketPath = "/tmp/vm-1/qmp.sock",
            serialLogPath = "/tmp/vm-1/serial.log"
        )

        val args = QemuCommandBuilder.buildArguments("/data/app/libqemu-system-aarch64.so", vm, storage)
        val joined = args.joinToString(" ")

        assertTrue(joined.contains("-machine virt"))
        assertTrue(joined.contains("-accel tcg,thread=multi"))
        assertTrue(joined.contains("-cpu cortex-a57"))
        assertTrue(joined.contains("-m 2048"))
        assertTrue(joined.contains("-smp 4"))
        assertTrue(joined.contains("-vnc 127.0.0.1:3"))
        assertTrue(joined.contains("hostfwd=tcp:127.0.0.1:5555-:5555"))
        assertTrue(joined.contains("readonly=on"))
    }
}
