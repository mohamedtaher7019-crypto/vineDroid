package com.vinedroid.domain.model

enum class DiagnosticLevel {
    INFO,
    WARN,
    ERROR
}

data class DiagnosticEntry(
    val timestampEpochMs: Long,
    val level: DiagnosticLevel,
    val tag: String,
    val message: String
)
