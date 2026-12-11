package com.vinedroid

import android.app.Application
import com.vinedroid.diagnostics.DiagnosticLogger
import com.vinedroid.engine.QemuTcgEngine
import com.vinedroid.engine.VirtualMachineEngine
import com.vinedroid.storage.ImageManager
import com.vinedroid.storage.VirtualStorageManager
import com.vinedroid.storage.VmProfileRepository
import java.io.File

class VineDroidApp : Application() {

    lateinit var diagnosticLogger: DiagnosticLogger
        private set
    lateinit var profileRepository: VmProfileRepository
        private set
    lateinit var imageManager: ImageManager
        private set
    lateinit var storageManager: VirtualStorageManager
        private set
    lateinit var vmEngine: VirtualMachineEngine
        private set

    override fun onCreate() {
        super.onCreate()
        val logsFile = File(filesDir, "logs/vinedroid.log")
        diagnosticLogger = DiagnosticLogger(logFile = logsFile)
        profileRepository = VmProfileRepository(File(filesDir, "vms/profiles"))
        imageManager = ImageManager(File(filesDir, "images"), diagnosticLogger)
        storageManager = VirtualStorageManager(File(filesDir, "vms/instances"), diagnosticLogger)
        vmEngine = QemuTcgEngine(applicationContext, diagnosticLogger)

        diagnosticLogger.info("VineDroidApp", "Initialized VineDroid host application (filesDir=${filesDir.absolutePath}).")
    }
}
