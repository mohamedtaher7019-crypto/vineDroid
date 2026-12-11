package com.vinedroid.domain.model

enum class EngineBackendType {
    QEMU_TCG
}

enum class EngineUnavailableReason {
    NONE,
    QEMU_BINARY_MISSING,
    QEMU_NOT_EXECUTABLE,
    QEMU_ABI_MISMATCH,
    INVALID_OR_STUB_BINARY,
    MISSING_SHARED_LIBRARIES,
    UNSUPPORTED_HOST_USERSPACE
}

sealed class EngineAvailability {
    data class Available(
        val executablePath: String,
        val resolvedAbi: String,
        val versionOutput: String
    ) : EngineAvailability()

    data class Unavailable(
        val reason: EngineUnavailableReason,
        val searchedPaths: List<String>,
        val detail: String
    ) : EngineAvailability()
}

data class EngineInfo(
    val name: String,
    val backendType: EngineBackendType,
    val license: String,
    val availability: EngineAvailability,
    val accelerationMode: String
)

sealed class EngineStartResult {
    data class Running(
        val pid: Long,
        val vncHost: String,
        val vncPort: Int,
        val adbPort: Int?
    ) : EngineStartResult()

    data class EngineUnavailable(
        val reason: EngineUnavailableReason,
        val message: String,
        val searchedPaths: List<String>
    ) : EngineStartResult()

    data class Failed(
        val stage: VmPipelineStage,
        val message: String,
        val exitCode: Int? = null
    ) : EngineStartResult()
}
