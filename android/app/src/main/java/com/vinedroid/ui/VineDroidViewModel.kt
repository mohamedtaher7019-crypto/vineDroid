package com.vinedroid.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vinedroid.VineDroidApp
import com.vinedroid.compatibility.HostCompatibilityChecker
import com.vinedroid.domain.model.CompatibilityReport
import com.vinedroid.domain.model.DiagnosticEntry
import com.vinedroid.domain.model.EngineAvailability
import com.vinedroid.domain.model.EngineInfo
import com.vinedroid.domain.model.EngineStartResult
import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.InstalledSystemImage
import com.vinedroid.domain.model.SupportedAndroidVersion
import com.vinedroid.domain.model.SystemImageDescriptor
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.domain.model.VmPipelineStage
import com.vinedroid.domain.model.VmRuntimeState
import com.vinedroid.storage.ImageCatalog
import com.vinedroid.storage.ImageTransferProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class VineDroidUiState(
    val vms: List<VirtualMachineProfile> = emptyList(),
    val selectedVmId: String? = null,
    val vmState: VmRuntimeState = VmRuntimeState.STOPPED,
    val engineInfo: EngineInfo? = null,
    val catalogProfiles: List<SystemImageDescriptor> = ImageCatalog.getSupportedProfiles(),
    val installedImages: List<InstalledSystemImage> = emptyList(),
    val transferProgress: ImageTransferProgress? = null,
    val compatibilityReport: CompatibilityReport? = null,
    val logs: List<DiagnosticEntry> = emptyList(),
    val activeStage: VmPipelineStage? = null,
    val statusBanner: String? = null,
    val lastError: String? = null
) {
    val selectedVm: VirtualMachineProfile?
        get() = vms.firstOrNull { it.id == selectedVmId } ?: vms.firstOrNull()
}

class VineDroidViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VineDroidApp
    private val logger = app.diagnosticLogger
    private val profileRepo = app.profileRepository
    private val imageManager = app.imageManager
    private val storageManager = app.storageManager
    private val engine = app.vmEngine

    private val _vms = MutableStateFlow<List<VirtualMachineProfile>>(emptyList())
    private val _selectedVmId = MutableStateFlow<String?>(null)
    private val _compatibilityReport = MutableStateFlow<CompatibilityReport?>(null)
    private val _activeStage = MutableStateFlow<VmPipelineStage?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _lastError = MutableStateFlow<String?>(null)

    private data class LocalMeta(
        val vms: List<VirtualMachineProfile>,
        val selectedVmId: String?,
        val compatibilityReport: CompatibilityReport?,
        val activeStage: VmPipelineStage?,
        val statusBanner: String?,
        val lastError: String?
    )

    private val localMetaFlow = combine(
        _vms,
        _selectedVmId,
        _compatibilityReport,
        _activeStage,
        _statusBanner
    ) { vms, selectedId, compat, stage, banner ->
        LocalMeta(vms, selectedId, compat, stage, banner, _lastError.value)
    }

    val uiState: StateFlow<VineDroidUiState> = combine(
        localMetaFlow,
        _lastError,
        engine.state,
        engine.engineInfo,
        imageManager.installedImages,
        imageManager.transferProgress,
        logger.entries
    ) { values ->
        val meta = values[0] as LocalMeta
        val err = values[1] as String?
        val vmState = values[2] as VmRuntimeState
        val engInfo = values[3] as EngineInfo
        @Suppress("UNCHECKED_CAST")
        val images = values[4] as List<InstalledSystemImage>
        val progress = values[5] as ImageTransferProgress?
        @Suppress("UNCHECKED_CAST")
        val logs = values[6] as List<DiagnosticEntry>

        VineDroidUiState(
            vms = meta.vms,
            selectedVmId = meta.selectedVmId,
            vmState = vmState,
            engineInfo = engInfo,
            catalogProfiles = ImageCatalog.getSupportedProfiles(),
            installedImages = images,
            transferProgress = progress,
            compatibilityReport = meta.compatibilityReport,
            logs = logs,
            activeStage = meta.activeStage,
            statusBanner = meta.statusBanner,
            lastError = err
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VineDroidUiState()
    )

    init {
        reloadProfiles()
        refreshEngineAndCompatibility()
    }

    fun reloadProfiles() {
        val loaded = profileRepo.listProfiles()
        _vms.value = loaded
        if (_selectedVmId.value == null || loaded.none { it.id == _selectedVmId.value }) {
            _selectedVmId.value = loaded.firstOrNull()?.id
        }
    }

    fun selectVm(vmId: String) {
        _selectedVmId.value = vmId
        refreshCompatibility()
    }

    fun refreshEngineAndCompatibility() {
        viewModelScope.launch(Dispatchers.IO) {
            engine.probeAvailability()
            refreshCompatibilityInternal()
        }
    }

    fun refreshCompatibility() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshCompatibilityInternal()
        }
    }

    private fun refreshCompatibilityInternal() {
        val vm = _vms.value.firstOrNull { it.id == _selectedVmId.value } ?: _vms.value.firstOrNull()
        val snapshot = HostCompatibilityChecker.collectSnapshot(app)
        val engineAvailable = engine.engineInfo.value.availability is EngineAvailability.Available
        val report = HostCompatibilityChecker.evaluate(
            snapshot = snapshot,
            guestArch = vm?.architecture ?: GuestArchitecture.ARM64_V8A,
            requestedRamMb = vm?.ramMb ?: 2048,
            requestedStorageGb = vm?.storageGb ?: 8,
            engineAvailable = engineAvailable
        )
        _compatibilityReport.value = report
    }

    fun createVm(
        name: String,
        androidVersion: SupportedAndroidVersion,
        architecture: GuestArchitecture,
        ramMb: Int,
        cpuCores: Int,
        storageGb: Int,
        imageId: String?
    ) {
        val profile = VirtualMachineProfile(
            id = "vm-${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "VineDroid-${androidVersion.apiLevel}" },
            androidVersion = androidVersion,
            architecture = architecture,
            imageId = imageId,
            ramMb = ramMb,
            cpuCores = cpuCores,
            storageGb = storageGb,
            createdAtEpochMs = System.currentTimeMillis()
        )
        profileRepo.saveProfile(profile)
        logger.info(TAG, "Created VM '${profile.name}' (${profile.androidVersion.displayName}, ${profile.ramMb} MB RAM, ${profile.storageGb} GB disk).")
        reloadProfiles()
        _selectedVmId.value = profile.id
        _lastError.value = null
        _statusBanner.value = "Created virtual device '${profile.name}'."
        refreshCompatibility()
    }

    fun updateVmSettings(updated: VirtualMachineProfile) {
        profileRepo.saveProfile(updated)
        logger.info(TAG, "Updated settings for '${updated.name}' (RAM=${updated.ramMb}MB, CPU=${updated.cpuCores}, Disk=${updated.storageGb}GB).")
        reloadProfiles()
        _statusBanner.value = "Saved configuration for '${updated.name}'."
        refreshCompatibility()
    }

    fun deleteVm(vmId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_selectedVmId.value == vmId && engine.state.value == VmRuntimeState.RUNNING) {
                engine.stop()
            }
            profileRepo.deleteProfile(vmId)
            storageManager.deleteVmStorage(vmId)
            logger.info(TAG, "Deleted VM $vmId and its virtual storage.")
            reloadProfiles()
            refreshCompatibilityInternal()
        }
    }

    fun downloadAndVerifyImage(
        descriptor: SystemImageDescriptor,
        httpsUrl: String,
        expectedSha256: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _lastError.value = null
            _activeStage.value = VmPipelineStage.DOWNLOAD
            _statusBanner.value = "Downloading ${descriptor.name}..."
            val result = imageManager.downloadAndVerifyImage(descriptor, httpsUrl, expectedSha256)
            _activeStage.value = null
            result.fold(
                onSuccess = { installed ->
                    _statusBanner.value = "Verified ${installed.descriptor.name} (SHA-256 OK)."
                    attachImageToSelectedVmIfUnassigned(installed.descriptor.id)
                },
                onFailure = { error ->
                    _lastError.value = error.message ?: "Download or SHA-256 verification failed."
                    _statusBanner.value = null
                }
            )
        }
    }

    fun importLocalImage(
        descriptor: SystemImageDescriptor,
        uri: Uri,
        expectedSha256: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _lastError.value = null
            _activeStage.value = VmPipelineStage.VERIFY
            _statusBanner.value = "Importing & verifying ${descriptor.name}..."
            val result = imageManager.importAndVerifyStream(
                descriptor = descriptor,
                inputStreamProvider = {
                    app.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot open selected file URI.")
                },
                expectedSha256 = expectedSha256
            )
            _activeStage.value = null
            result.fold(
                onSuccess = { installed ->
                    _statusBanner.value = "Imported & verified ${installed.descriptor.name}."
                    attachImageToSelectedVmIfUnassigned(installed.descriptor.id)
                },
                onFailure = { error ->
                    _lastError.value = error.message ?: "Image import failed."
                    _statusBanner.value = null
                }
            )
        }
    }

    fun deleteImage(imageId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            imageManager.deleteImage(imageId)
            _statusBanner.value = "Deleted system image '$imageId'."
        }
    }

    fun startSelectedVm() {
        val vm = uiState.value.selectedVm ?: run {
            _lastError.value = "Create a virtual device first."
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _lastError.value = null

            // Step 1: Verify compatibility & engine availability
            _activeStage.value = VmPipelineStage.CONFIGURE
            val availability = engine.probeAvailability()
            refreshCompatibilityInternal()
            if (availability is EngineAvailability.Unavailable) {
                _activeStage.value = null
                _lastError.value = "ENGINE_NOT_AVAILABLE: ${availability.detail}"
                _statusBanner.value = "Boot blocked: QEMU engine binary not available."
                return@launch
            }

            // Step 2: Verify selected system image
            _activeStage.value = VmPipelineStage.VERIFY
            val imageId = vm.imageId ?: run {
                _activeStage.value = null
                _lastError.value = "No verified system image assigned to '${vm.name}'. Open Images tab to download or import one."
                return@launch
            }
            val installedImage = imageManager.getInstalledImage(imageId) ?: run {
                _activeStage.value = null
                _lastError.value = "Assigned system image '$imageId' is missing from local storage."
                return@launch
            }

            // Step 3: Prepare persistent virtual storage
            _activeStage.value = VmPipelineStage.PREPARE
            val storageResult = storageManager.prepareStorage(vm, installedImage.localPath)
            val storagePaths = storageResult.getOrElse { err ->
                _activeStage.value = null
                _lastError.value = "Storage preparation failed: ${err.message}"
                return@launch
            }

            // Step 4 & 5: Boot & Verify Boot
            _activeStage.value = VmPipelineStage.BOOT
            when (val startResult = engine.start(vm, storagePaths)) {
                is EngineStartResult.Running -> {
                    _activeStage.value = VmPipelineStage.VERIFY_BOOT
                    profileRepo.saveProfile(vm.copy(lastBootEpochMs = System.currentTimeMillis()))
                    reloadProfiles()
                    _statusBanner.value = "Guest VM running on VNC 127.0.0.1:${startResult.vncPort}"
                    _activeStage.value = null
                }

                is EngineStartResult.EngineUnavailable -> {
                    _activeStage.value = null
                    _lastError.value = "ENGINE_NOT_AVAILABLE: ${startResult.message}"
                }

                is EngineStartResult.Failed -> {
                    _activeStage.value = null
                    _lastError.value = "Boot failed at ${startResult.stage.label}: ${startResult.message}"
                }
            }
        }
    }

    fun stopSelectedVm() {
        viewModelScope.launch(Dispatchers.IO) {
            engine.stop()
            _statusBanner.value = "Virtual device stopped."
        }
    }

    fun rebootSelectedVm() {
        viewModelScope.launch(Dispatchers.IO) {
            stopSelectedVm()
            startSelectedVm()
        }
    }

    fun clearLogs() {
        logger.clear()
    }

    fun exportLogsText(): String = logger.exportAsText()

    private fun attachImageToSelectedVmIfUnassigned(imageId: String) {
        val selected = uiState.value.selectedVm ?: return
        if (selected.imageId == null) {
            profileRepo.saveProfile(selected.copy(imageId = imageId))
            reloadProfiles()
        }
    }

    companion object {
        private const val TAG = "VineDroidVM"
    }
}
