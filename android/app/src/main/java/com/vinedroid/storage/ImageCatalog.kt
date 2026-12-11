package com.vinedroid.storage

import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.SupportedAndroidVersion
import com.vinedroid.domain.model.SystemImageDescriptor

object ImageCatalog {

    /**
     * Built-in catalog describes supported guest profiles and licensing metadata.
     * Because AOSP QEMU virt images are large (~1-3 GB) and require explicit user-verified
     * mirror URLs + SHA-256 manifests, no unverified third-party mirrors are hardcoded.
     * Users enter or import a verified HTTPS image URL + expected SHA-256 checksum, or import
     * an official local image built from AOSP/Cuttlefish.
     */
    fun getSupportedProfiles(): List<SystemImageDescriptor> = listOf(
        SystemImageDescriptor(
            id = "aosp-14-arm64-virt",
            name = "AOSP 14 ARM64 (QEMU virt)",
            androidVersion = SupportedAndroidVersion.ANDROID_14,
            architecture = GuestArchitecture.ARM64_V8A,
            downloadUrl = "",
            expectedSha256 = "",
            sizeBytes = 0L,
            licenseName = "Apache-2.0 (AOSP)",
            sourceLabel = "User-provided HTTPS AOSP build or local .img/.qcow2",
            isLocalOnly = true
        ),
        SystemImageDescriptor(
            id = "aosp-13-arm64-virt",
            name = "AOSP 13 ARM64 (QEMU virt)",
            androidVersion = SupportedAndroidVersion.ANDROID_13,
            architecture = GuestArchitecture.ARM64_V8A,
            downloadUrl = "",
            expectedSha256 = "",
            sizeBytes = 0L,
            licenseName = "Apache-2.0 (AOSP)",
            sourceLabel = "User-provided HTTPS AOSP build or local .img/.qcow2",
            isLocalOnly = true
        ),
        SystemImageDescriptor(
            id = "aosp-12l-arm64-virt",
            name = "AOSP 12L ARM64 (QEMU virt)",
            androidVersion = SupportedAndroidVersion.ANDROID_12L,
            architecture = GuestArchitecture.ARM64_V8A,
            downloadUrl = "",
            expectedSha256 = "",
            sizeBytes = 0L,
            licenseName = "Apache-2.0 (AOSP)",
            sourceLabel = "User-provided HTTPS AOSP build or local .img/.qcow2",
            isLocalOnly = true
        )
    )
}
