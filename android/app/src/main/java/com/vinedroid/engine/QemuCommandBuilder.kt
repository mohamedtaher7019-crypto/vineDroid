package com.vinedroid.engine

import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.domain.model.VmStoragePaths

object QemuCommandBuilder {

    fun buildArguments(
        executablePath: String,
        vm: VirtualMachineProfile,
        storage: VmStoragePaths
    ): List<String> {
        require(executablePath.isNotBlank()) { "QEMU executable path must not be blank." }
        require(vm.ramMb >= 512) { "Guest RAM must be at least 512 MB." }
        require(vm.cpuCores in 1..8) { "Guest CPU cores must be between 1 and 8." }
        require(vm.vncPort >= 5900) { "VNC port must be >= 5900." }

        val vncDisplayNumber = vm.vncPort - 5900
        val netdevSpec = buildString {
            append("user,id=net0")
            if (vm.forwardAdb) {
                append(",hostfwd=tcp:127.0.0.1:${vm.adbPort}-:5555")
            }
        }

        val cpuSpec = when (vm.architecture) {
            GuestArchitecture.ARM64_V8A -> "cortex-a57"
            GuestArchitecture.ARMEABI_V7A -> "cortex-a15"
        }

        return listOf(
            executablePath,
            "-machine", vm.architecture.qemuMachine,
            "-accel", "tcg,thread=multi",
            "-cpu", cpuSpec,
            "-smp", vm.cpuCores.toString(),
            "-m", vm.ramMb.toString(),
            "-nographic",
            "-device", "virtio-gpu-pci",
            "-device", "qemu-xhci",
            "-device", "usb-kbd",
            "-device", "usb-tablet",
            "-drive", "if=none,id=sys0,format=raw,file=${storage.systemImagePath},readonly=on",
            "-device", "virtio-blk-pci,drive=sys0",
            "-drive", "if=none,id=usr0,format=raw,file=${storage.userdataImagePath}",
            "-device", "virtio-blk-pci,drive=usr0",
            "-drive", "if=none,id=cache0,format=raw,file=${storage.cacheImagePath}",
            "-device", "virtio-blk-pci,drive=cache0",
            "-netdev", netdevSpec,
            "-device", "virtio-net-pci,netdev=net0",
            "-vnc", "127.0.0.1:$vncDisplayNumber",
            "-qmp", "unix:${storage.qmpSocketPath},server,nowait",
            "-serial", "file:${storage.serialLogPath}"
        )
    }
}
