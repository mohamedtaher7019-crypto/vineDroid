package com.vinedroid.engine

import android.content.Context
import com.vinedroid.diagnostics.DiagnosticLogger
import com.vinedroid.domain.model.EngineAvailability
import com.vinedroid.domain.model.EngineBackendType
import com.vinedroid.domain.model.EngineInfo
import com.vinedroid.domain.model.EngineStartResult
import com.vinedroid.domain.model.EngineUnavailableReason
import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.domain.model.VmPipelineStage
import com.vinedroid.domain.model.VmRuntimeState
import com.vinedroid.domain.model.VmStoragePaths
import com.vinedroid.guest.AdbGuestController
import com.vinedroid.guest.VncFrameClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class QemuTcgEngine(
    private val context: Context,
    private val logger: DiagnosticLogger,
    private val detector: QemuEngineDetector = QemuEngineDetector(context)
) : VirtualMachineEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMachine = EngineStateMachine(VmRuntimeState.STOPPED)

    private val _state = MutableStateFlow(VmRuntimeState.STOPPED)
    override val state: StateFlow<VmRuntimeState> = _state.asStateFlow()

    private val _engineInfo = MutableStateFlow(buildInitialEngineInfo())
    override val engineInfo: StateFlow<EngineInfo> = _engineInfo.asStateFlow()

    private var activeProcess: Process? = null
    private var activeVm: VirtualMachineProfile? = null
    private var monitorJob: Job? = null

    private fun buildInitialEngineInfo(): EngineInfo {
        val availability = detector.detect(GuestArchitecture.ARM64_V8A)
        if (availability is EngineAvailability.Unavailable) {
            stateMachine.transitionTo(VmRuntimeState.ENGINE_NOT_AVAILABLE)
            _state.value = stateMachine.currentState
        }
        return EngineInfo(
            name = "QEMU System ARM64 (TCG)",
            backendType = EngineBackendType.QEMU_TCG,
            license = "GPL-2.0-or-later (QEMU)",
            availability = availability,
            accelerationMode = "TCG (Tiny Code Generator — no KVM assumed)"
        )
    }

    override suspend fun probeAvailability(): EngineAvailability = withContext(Dispatchers.IO) {
        val availability = detector.detect(activeVm?.architecture ?: GuestArchitecture.ARM64_V8A)
        _engineInfo.value = _engineInfo.value.copy(availability = availability)
        if (availability is EngineAvailability.Unavailable && activeProcess == null) {
            updateState(VmRuntimeState.ENGINE_NOT_AVAILABLE)
            logger.warn(TAG, "Probe: ENGINE_NOT_AVAILABLE (${availability.reason}): ${availability.detail}")
        } else if (availability is EngineAvailability.Available && _state.value == VmRuntimeState.ENGINE_NOT_AVAILABLE) {
            updateState(VmRuntimeState.STOPPED)
            logger.info(TAG, "Probe: QEMU available at ${availability.executablePath} (${availability.versionOutput})")
        }
        availability
    }

    override suspend fun start(
        vm: VirtualMachineProfile,
        storage: VmStoragePaths
    ): EngineStartResult = withContext(Dispatchers.IO) {
        if (activeProcess?.isAlive == true) {
            return@withContext EngineStartResult.Failed(
                stage = VmPipelineStage.BOOT,
                message = "A VM process is already running."
            )
        }

        updateState(VmRuntimeState.PREPARING)
        logger.info(TAG, "Stage [Configure]: probing QEMU engine for ${vm.architecture.abiName}")

        val availability = detector.detect(vm.architecture)
        _engineInfo.value = _engineInfo.value.copy(availability = availability)

        if (availability is EngineAvailability.Unavailable) {
            updateState(VmRuntimeState.ENGINE_NOT_AVAILABLE)
            logger.error(
                TAG,
                "Cannot boot '${vm.name}': ENGINE_NOT_AVAILABLE (${availability.reason}). Searched: ${availability.searchedPaths.joinToString()}"
            )
            return@withContext EngineStartResult.EngineUnavailable(
                reason = availability.reason,
                message = availability.detail,
                searchedPaths = availability.searchedPaths
            )
        }

        val executable = (availability as EngineAvailability.Available).executablePath
        val systemFile = File(storage.systemImagePath)
        if (!systemFile.exists()) {
            updateState(VmRuntimeState.ERROR)
            val msg = "System image missing at ${storage.systemImagePath}"
            logger.error(TAG, msg)
            return@withContext EngineStartResult.Failed(VmPipelineStage.PREPARE, msg)
        }

        val args = QemuCommandBuilder.buildArguments(executable, vm, storage)
        logger.info(TAG, "Stage [Boot]: launching QEMU command: ${args.joinToString(" ")}")
        updateState(VmRuntimeState.BOOTING)

        return@withContext try {
            val pb = ProcessBuilder(args)
                .directory(File(storage.vmRootDir))
                .redirectErrorStream(true)
            pb.environment()["HOME"] = storage.vmRootDir
            pb.environment()["TMPDIR"] = storage.vmRootDir
            pb.environment()["XDG_RUNTIME_DIR"] = storage.vmRootDir

            val process = pb.start()

            activeProcess = process
            activeVm = vm

            monitorJob?.cancel()
            monitorJob = scope.launch {
                streamProcessOutput(process)
            }

            // Stage [Verify Boot]: verify process stays alive and VNC RFB endpoint answers
            var verified = false
            var lastVncError: String? = null
            repeat(15) {
                if (!process.isAlive) {
                    val code = process.exitValue()
                    updateState(VmRuntimeState.ERROR)
                    val msg = "QEMU exited prematurely during boot with exit code $code."
                    logger.error(TAG, msg)
                    activeProcess = null
                    return@withContext EngineStartResult.Failed(VmPipelineStage.VERIFY_BOOT, msg, code)
                }

                val vncCheck = VncFrameClient.probeRfbHandshake("127.0.0.1", vm.vncPort, timeoutMs = 400)
                if (vncCheck.isSuccess) {
                    verified = true
                    return@repeat
                } else {
                    lastVncError = vncCheck.exceptionOrNull()?.message
                }
                delay(400)
            }

            if (!verified) {
                process.destroy()
                activeProcess = null
                updateState(VmRuntimeState.ERROR)
                val msg = "QEMU process did not expose verified VNC RFB framebuffer on 127.0.0.1:${vm.vncPort}: $lastVncError"
                logger.error(TAG, msg)
                return@withContext EngineStartResult.Failed(VmPipelineStage.VERIFY_BOOT, msg)
            }

            updateState(VmRuntimeState.RUNNING)
            logger.info(TAG, "Stage [Verify Boot]: QEMU process alive and VNC RFB verified on port ${vm.vncPort}.")
            EngineStartResult.Running(
                pid = process.hashCode().toLong(),
                vncHost = "127.0.0.1",
                vncPort = vm.vncPort,
                adbPort = if (vm.forwardAdb) vm.adbPort else null
            )
        } catch (t: Throwable) {
            activeProcess = null
            updateState(VmRuntimeState.ERROR)
            val msg = "Failed to spawn QEMU process: ${t.message}"
            logger.error(TAG, msg)
            EngineStartResult.Failed(VmPipelineStage.BOOT, msg)
        }
    }

    override suspend fun stop(): Result<Unit> = withContext(Dispatchers.IO) {
        val process = activeProcess ?: run {
            val availability = detector.detect(GuestArchitecture.ARM64_V8A)
            updateState(
                if (availability is EngineAvailability.Available) VmRuntimeState.STOPPED
                else VmRuntimeState.ENGINE_NOT_AVAILABLE
            )
            return@withContext Result.success(Unit)
        }

        updateState(VmRuntimeState.STOPPING)
        logger.info(TAG, "Stopping QEMU VM process...")
        return@withContext runCatching {
            process.destroy()
            repeat(10) {
                if (!process.isAlive) return@repeat
                Thread.sleep(200)
            }
            if (process.isAlive) {
                process.destroyForcibly()
            }
            monitorJob?.cancel()
            activeProcess = null
            activeVm = null
            updateState(VmRuntimeState.STOPPED)
            logger.info(TAG, "QEMU VM stopped cleanly.")
        }.onFailure {
            updateState(VmRuntimeState.ERROR)
            logger.error(TAG, "Error stopping QEMU VM: ${it.message}")
        }
    }

    override suspend fun reboot(
        vm: VirtualMachineProfile,
        storage: VmStoragePaths
    ): EngineStartResult {
        stop()
        return start(vm, storage)
    }

    override suspend fun sendKeyEvent(keyCode: Int): Result<Unit> {
        if (_state.value != VmRuntimeState.RUNNING) {
            return Result.failure(IllegalStateException("Cannot send key event: VM is not RUNNING (${_state.value})."))
        }
        return Result.failure(UnsupportedOperationException("QMP input dispatch requires an active QMP Unix socket bridge."))
    }

    override suspend fun installApkInGuest(apkFile: File): Result<String> {
        if (_state.value != VmRuntimeState.RUNNING) {
            return Result.failure(IllegalStateException("Cannot install APK: guest VM is not RUNNING (${_state.value})."))
        }
        val adbPort = activeVm?.adbPort ?: 5555
        return AdbGuestController.installApkOverTcp("127.0.0.1", adbPort, apkFile, logger)
    }

    private suspend fun streamProcessOutput(process: Process) {
        runCatching {
            process.inputStream.bufferedReader().use { reader ->
                while (scope.isActive) {
                    val line = reader.readLine() ?: break
                    logger.info("QEMU", line)
                }
            }
        }
        if (!process.isAlive && _state.value == VmRuntimeState.RUNNING) {
            val code = runCatching { process.exitValue() }.getOrNull()
            logger.error(TAG, "QEMU process terminated unexpectedly (exit=$code).")
            activeProcess = null
            updateState(VmRuntimeState.ERROR)
        }
    }

    private fun updateState(target: VmRuntimeState) {
        if (!stateMachine.transitionTo(target)) {
            logger.warn(TAG, "State transition forced to $target from ${stateMachine.currentState}")
        }
        _state.value = target
    }

    companion object {
        private const val TAG = "QemuTcgEngine"
    }
}
