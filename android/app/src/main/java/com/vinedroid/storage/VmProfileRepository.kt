package com.vinedroid.storage

import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.SupportedAndroidVersion
import com.vinedroid.domain.model.VirtualMachineProfile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties

class VmProfileRepository(private val profilesDir: File) {

    init {
        profilesDir.mkdirs()
    }

    fun listProfiles(): List<VirtualMachineProfile> {
        return profilesDir.listFiles { file -> file.isFile && file.extension == "properties" }
            ?.mapNotNull { readProfile(it) }
            ?.sortedByDescending { it.createdAtEpochMs }
            .orEmpty()
    }

    fun getProfile(vmId: String): VirtualMachineProfile? {
        val file = profileFile(vmId)
        return if (file.exists()) readProfile(file) else null
    }

    fun saveProfile(profile: VirtualMachineProfile) {
        profilesDir.mkdirs()
        val tempFile = File(profilesDir, "${profile.id}.properties.tmp")
        val targetFile = profileFile(profile.id)

        val props = Properties().apply {
            setProperty("id", profile.id)
            setProperty("name", profile.name)
            setProperty("androidVersion", profile.androidVersion.name)
            setProperty("architecture", profile.architecture.name)
            setProperty("imageId", profile.imageId.orEmpty())
            setProperty("ramMb", profile.ramMb.toString())
            setProperty("cpuCores", profile.cpuCores.toString())
            setProperty("storageGb", profile.storageGb.toString())
            setProperty("vncPort", profile.vncPort.toString())
            setProperty("adbPort", profile.adbPort.toString())
            setProperty("forwardAdb", profile.forwardAdb.toString())
            setProperty("createdAtEpochMs", profile.createdAtEpochMs.toString())
            setProperty("lastBootEpochMs", profile.lastBootEpochMs?.toString().orEmpty())
        }

        FileOutputStream(tempFile).use { out ->
            props.store(out, "VineDroid Virtual Machine Profile")
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
    }

    fun deleteProfile(vmId: String): Boolean {
        val file = profileFile(vmId)
        return if (file.exists()) file.delete() else false
    }

    private fun profileFile(vmId: String): File {
        val safeId = vmId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(profilesDir, "$safeId.properties")
    }

    private fun readProfile(file: File): VirtualMachineProfile? = runCatching {
        val props = Properties()
        FileInputStream(file).use { props.load(it) }
        VirtualMachineProfile(
            id = props.getProperty("id"),
            name = props.getProperty("name"),
            androidVersion = SupportedAndroidVersion.valueOf(props.getProperty("androidVersion")),
            architecture = GuestArchitecture.valueOf(props.getProperty("architecture")),
            imageId = props.getProperty("imageId")?.takeIf { it.isNotBlank() },
            ramMb = props.getProperty("ramMb").toInt(),
            cpuCores = props.getProperty("cpuCores").toInt(),
            storageGb = props.getProperty("storageGb").toInt(),
            vncPort = props.getProperty("vncPort", "5901").toInt(),
            adbPort = props.getProperty("adbPort", "5555").toInt(),
            forwardAdb = props.getProperty("forwardAdb", "true").toBoolean(),
            createdAtEpochMs = props.getProperty("createdAtEpochMs").toLong(),
            lastBootEpochMs = props.getProperty("lastBootEpochMs")?.takeIf { it.isNotBlank() }?.toLongOrNull()
        )
    }.getOrNull()
}
