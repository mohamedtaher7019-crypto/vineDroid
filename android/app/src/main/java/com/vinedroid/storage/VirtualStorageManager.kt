package com.vinedroid.storage

import com.vinedroid.diagnostics.DiagnosticLogger
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.domain.model.VmStoragePaths
import java.io.File
import java.io.RandomAccessFile

class VirtualStorageManager(
    private val vmsRootDir: File,
    private val logger: DiagnosticLogger
) {
    init {
        vmsRootDir.mkdirs()
    }

    fun prepareStorage(
        vm: VirtualMachineProfile,
        systemImagePath: String
    ): Result<VmStoragePaths> {
        val sysImg = File(systemImagePath)
        if (!sysImg.exists() || !sysImg.isFile) {
            return Result.failure(IllegalStateException("Verified system image missing at $systemImagePath"))
        }

        val vmDir = File(vmsRootDir, vm.id).apply { mkdirs() }
        val userdataFile = File(vmDir, "userdata.img")
        val cacheFile = File(vmDir, "cache.img")
        val qmpSocket = File(vmDir, "qmp.sock")
        val serialLog = File(vmDir, "serial.log")

        return runCatching {
            val userdataBytes = vm.storageGb.toLong() * 1024L * 1024L * 1024L
            val cacheBytes = 256L * 1024L * 1024L

            ensureSparseDiskImage(userdataFile, userdataBytes)
            ensureSparseDiskImage(cacheFile, cacheBytes)

            if (qmpSocket.exists()) {
                qmpSocket.delete()
            }

            logger.info(
                TAG,
                "Prepared persistent storage for '${vm.name}': userdata=${userdataFile.length() / (1024 * 1024)} MB, cache=${cacheFile.length() / (1024 * 1024)} MB"
            )

            VmStoragePaths(
                vmRootDir = vmDir.absolutePath,
                systemImagePath = sysImg.absolutePath,
                userdataImagePath = userdataFile.absolutePath,
                cacheImagePath = cacheFile.absolutePath,
                qmpSocketPath = qmpSocket.absolutePath,
                serialLogPath = serialLog.absolutePath
            )
        }
    }

    fun getVmDiskUsageBytes(vmId: String): Long {
        val dir = File(vmsRootDir, vmId)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun deleteVmStorage(vmId: String): Boolean {
        val dir = File(vmsRootDir, vmId)
        return if (dir.exists()) dir.deleteRecursively() else true
    }

    private fun ensureSparseDiskImage(file: File, targetSizeBytes: Long) {
        if (file.exists() && file.length() == targetSizeBytes) {
            // Preserve existing user data across reboots.
            return
        }
        if (!file.exists()) {
            file.parentFile?.mkdirs()
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(targetSizeBytes)
            }
        }
    }

    companion object {
        private const val TAG = "VirtualStorageManager"
    }
}
