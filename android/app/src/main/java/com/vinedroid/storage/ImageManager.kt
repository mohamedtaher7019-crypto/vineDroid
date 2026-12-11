package com.vinedroid.storage

import com.vinedroid.diagnostics.DiagnosticLogger
import com.vinedroid.domain.model.InstalledSystemImage
import com.vinedroid.domain.model.SystemImageDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Properties

data class ImageTransferProgress(
    val imageId: String,
    val phase: String,
    val bytesProcessed: Long,
    val totalBytes: Long
)

class ImageManager(
    private val imagesRootDir: File,
    private val logger: DiagnosticLogger
) {
    private val _installedImages = MutableStateFlow<List<InstalledSystemImage>>(emptyList())
    val installedImages: StateFlow<List<InstalledSystemImage>> = _installedImages.asStateFlow()

    private val _transferProgress = MutableStateFlow<ImageTransferProgress?>(null)
    val transferProgress: StateFlow<ImageTransferProgress?> = _transferProgress.asStateFlow()

    init {
        imagesRootDir.mkdirs()
        reloadInstalledImages()
    }

    fun reloadInstalledImages() {
        val loaded = imagesRootDir.listFiles { file -> file.isDirectory }
            ?.mapNotNull { dir -> readImageMetadata(dir) }
            ?.sortedByDescending { it.verifiedAtEpochMs }
            .orEmpty()
        _installedImages.value = loaded
    }

    suspend fun downloadAndVerifyImage(
        descriptor: SystemImageDescriptor,
        httpsUrl: String,
        expectedSha256: String
    ): Result<InstalledSystemImage> = withContext(Dispatchers.IO) {
        val trimmedUrl = httpsUrl.trim()
        val trimmedHash = expectedSha256.trim().lowercase()

        if (!trimmedUrl.startsWith("https://", ignoreCase = true)) {
            val msg = "Refusing insecure download URL; only HTTPS sources are allowed."
            logger.error(TAG, msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }
        if (!Sha256Verifier.isValidSha256Format(trimmedHash)) {
            val msg = "Invalid SHA-256 format. A 64-character hex checksum is required before download."
            logger.error(TAG, msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        val targetDir = File(imagesRootDir, descriptor.id).apply { mkdirs() }
        val partFile = File(targetDir, "system.img.part")
        val finalFile = File(targetDir, "system.img")

        try {
            logger.info(TAG, "Downloading ${descriptor.name} from $trimmedUrl")
            val connection = (URL(trimmedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("HTTP $responseCode ${connection.responseMessage}")
            }

            val totalBytes = connection.contentLengthLong
            var downloaded = 0L
            val buffer = ByteArray(64 * 1024)

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        _transferProgress.value = ImageTransferProgress(
                            imageId = descriptor.id,
                            phase = "Downloading",
                            bytesProcessed = downloaded,
                            totalBytes = totalBytes
                        )
                    }
                }
            }

            _transferProgress.value = ImageTransferProgress(
                imageId = descriptor.id,
                phase = "Verifying SHA-256",
                bytesProcessed = downloaded,
                totalBytes = downloaded
            )
            logger.info(TAG, "Verifying SHA-256 checksum for ${partFile.name} ($downloaded bytes)")

            when (val verification = Sha256Verifier.verifyFile(partFile, trimmedHash)) {
                is Sha256Verifier.VerificationResult.Matched -> {
                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }
                    val installed = persistVerifiedImage(
                        descriptor = descriptor.copy(
                            downloadUrl = trimmedUrl,
                            expectedSha256 = verification.sha256,
                            sizeBytes = finalFile.length()
                        ),
                        imageFile = finalFile,
                        verifiedSha256 = verification.sha256
                    )
                    logger.info(TAG, "Image verified and stored: ${finalFile.absolutePath}")
                    reloadInstalledImages()
                    Result.success(installed)
                }

                is Sha256Verifier.VerificationResult.Mismatch -> {
                    partFile.delete()
                    val msg = "SHA-256 mismatch! Expected ${verification.expected}, got ${verification.actual}. File deleted."
                    logger.error(TAG, msg)
                    Result.failure(SecurityException(msg))
                }

                else -> {
                    partFile.delete()
                    val msg = "Verification failed: $verification"
                    logger.error(TAG, msg)
                    Result.failure(IllegalStateException(msg))
                }
            }
        } catch (t: Throwable) {
            partFile.delete()
            logger.error(TAG, "Download/verification failed: ${t.message}")
            Result.failure(t)
        } finally {
            _transferProgress.value = null
        }
    }

    suspend fun importAndVerifyStream(
        descriptor: SystemImageDescriptor,
        inputStreamProvider: () -> InputStream,
        expectedSha256: String
    ): Result<InstalledSystemImage> = withContext(Dispatchers.IO) {
        val trimmedHash = expectedSha256.trim().lowercase()
        if (!Sha256Verifier.isValidSha256Format(trimmedHash)) {
            return@withContext Result.failure(
                IllegalArgumentException("A valid 64-character SHA-256 checksum is required to import an image.")
            )
        }

        val targetDir = File(imagesRootDir, descriptor.id).apply { mkdirs() }
        val partFile = File(targetDir, "system.img.part")
        val finalFile = File(targetDir, "system.img")

        try {
            var copied = 0L
            val buffer = ByteArray(64 * 1024)
            inputStreamProvider().use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        _transferProgress.value = ImageTransferProgress(
                            imageId = descriptor.id,
                            phase = "Importing",
                            bytesProcessed = copied,
                            totalBytes = -1L
                        )
                    }
                }
            }

            _transferProgress.value = ImageTransferProgress(
                imageId = descriptor.id,
                phase = "Verifying SHA-256",
                bytesProcessed = copied,
                totalBytes = copied
            )

            when (val verification = Sha256Verifier.verifyFile(partFile, trimmedHash)) {
                is Sha256Verifier.VerificationResult.Matched -> {
                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }
                    val installed = persistVerifiedImage(
                        descriptor = descriptor.copy(
                            expectedSha256 = verification.sha256,
                            sizeBytes = finalFile.length()
                        ),
                        imageFile = finalFile,
                        verifiedSha256 = verification.sha256
                    )
                    logger.info(TAG, "Imported & verified image ${descriptor.name} (${finalFile.length()} bytes)")
                    reloadInstalledImages()
                    Result.success(installed)
                }

                is Sha256Verifier.VerificationResult.Mismatch -> {
                    partFile.delete()
                    val msg = "Imported file rejected: SHA-256 mismatch (expected ${verification.expected}, actual ${verification.actual})."
                    logger.error(TAG, msg)
                    Result.failure(SecurityException(msg))
                }

                else -> {
                    partFile.delete()
                    Result.failure(IllegalStateException("Import verification failed: $verification"))
                }
            }
        } catch (t: Throwable) {
            partFile.delete()
            logger.error(TAG, "Image import failed: ${t.message}")
            Result.failure(t)
        } finally {
            _transferProgress.value = null
        }
    }

    fun deleteImage(imageId: String): Boolean {
        val dir = File(imagesRootDir, imageId)
        val deleted = if (dir.exists()) dir.deleteRecursively() else false
        if (deleted) {
            logger.info(TAG, "Deleted image directory: $imageId")
            reloadInstalledImages()
        }
        return deleted
    }

    fun getInstalledImage(imageId: String): InstalledSystemImage? =
        _installedImages.value.firstOrNull { it.descriptor.id == imageId }

    private fun persistVerifiedImage(
        descriptor: SystemImageDescriptor,
        imageFile: File,
        verifiedSha256: String
    ): InstalledSystemImage {
        val now = System.currentTimeMillis()
        val props = Properties().apply {
            setProperty("id", descriptor.id)
            setProperty("name", descriptor.name)
            setProperty("androidVersion", descriptor.androidVersion.name)
            setProperty("architecture", descriptor.architecture.name)
            setProperty("downloadUrl", descriptor.downloadUrl)
            setProperty("verifiedSha256", verifiedSha256)
            setProperty("fileSizeBytes", imageFile.length().toString())
            setProperty("licenseName", descriptor.licenseName)
            setProperty("sourceLabel", descriptor.sourceLabel)
            setProperty("verifiedAtEpochMs", now.toString())
        }
        val metaFile = File(imageFile.parentFile, "image.properties")
        FileOutputStream(metaFile).use { props.store(it, "VineDroid Verified System Image") }

        return InstalledSystemImage(
            descriptor = descriptor,
            localPath = imageFile.absolutePath,
            verifiedSha256 = verifiedSha256,
            fileSizeBytes = imageFile.length(),
            verifiedAtEpochMs = now
        )
    }

    private fun readImageMetadata(dir: File): InstalledSystemImage? {
        val metaFile = File(dir, "image.properties")
        val imageFile = File(dir, "system.img")
        if (!metaFile.exists() || !imageFile.exists()) return null
        return runCatching {
            val props = Properties()
            FileInputStream(metaFile).use { props.load(it) }
            val descriptor = SystemImageDescriptor(
                id = props.getProperty("id"),
                name = props.getProperty("name"),
                androidVersion = com.vinedroid.domain.model.SupportedAndroidVersion.valueOf(props.getProperty("androidVersion")),
                architecture = com.vinedroid.domain.model.GuestArchitecture.valueOf(props.getProperty("architecture")),
                downloadUrl = props.getProperty("downloadUrl").orEmpty(),
                expectedSha256 = props.getProperty("verifiedSha256"),
                sizeBytes = props.getProperty("fileSizeBytes").toLong(),
                licenseName = props.getProperty("licenseName").orEmpty(),
                sourceLabel = props.getProperty("sourceLabel").orEmpty(),
                isLocalOnly = props.getProperty("downloadUrl").isNullOrBlank()
            )
            InstalledSystemImage(
                descriptor = descriptor,
                localPath = imageFile.absolutePath,
                verifiedSha256 = props.getProperty("verifiedSha256"),
                fileSizeBytes = imageFile.length(),
                verifiedAtEpochMs = props.getProperty("verifiedAtEpochMs").toLong()
            )
        }.getOrNull()
    }

    companion object {
        private const val TAG = "ImageManager"
    }
}
