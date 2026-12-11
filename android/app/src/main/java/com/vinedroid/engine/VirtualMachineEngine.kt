package com.vinedroid.engine

import com.vinedroid.domain.model.EngineAvailability
import com.vinedroid.domain.model.EngineInfo
import com.vinedroid.domain.model.EngineStartResult
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.domain.model.VmRuntimeState
import com.vinedroid.domain.model.VmStoragePaths
import kotlinx.coroutines.flow.StateFlow
import java.io.File

interface VirtualMachineEngine {
    val state: StateFlow<VmRuntimeState>
    val engineInfo: StateFlow<EngineInfo>

    suspend fun probeAvailability(): EngineAvailability

    suspend fun start(
        vm: VirtualMachineProfile,
        storage: VmStoragePaths
    ): EngineStartResult

    suspend fun stop(): Result<Unit>

    suspend fun reboot(
        vm: VirtualMachineProfile,
        storage: VmStoragePaths
    ): EngineStartResult

    suspend fun sendKeyEvent(keyCode: Int): Result<Unit>

    suspend fun installApkInGuest(apkFile: File): Result<String>
}
