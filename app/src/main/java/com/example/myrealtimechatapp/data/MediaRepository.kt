package com.example.myrealtimechatapp.data

import android.net.Uri
import com.example.myrealtimechatapp.MyApplication
import com.google.firebase.FirebaseApp
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.UUID

interface MediaRepository {
    suspend fun uploadImage(imageUri: Uri): String
    suspend fun uploadStoryImage(imageUri: Uri, ownerId: String): String
    suspend fun uploadAudio(audioFile: File): String
    suspend fun uploadVideo(videoUri: Uri, displayName: String = "video.mp4"): String
    suspend fun uploadDocument(documentUri: Uri, displayName: String = "document"): String
}

class MediaRepositoryImpl : MediaRepository {

    private val isFirebaseAvailable: Boolean by lazy {
        try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() &&
                    FirebaseStorage.getInstance() != null
        } catch (e: Exception) {
            false
        }
    }

    private fun isGif(bytes: ByteArray): Boolean {
        if (bytes.size < 6) return false
        val headerStr = String(bytes, 0, 6, Charsets.US_ASCII)
        return headerStr.startsWith("GIF87a") || headerStr.startsWith("GIF89a")
    }

    private fun isSupportedImage(bytes: ByteArray): Boolean {
        if (isGif(bytes)) return true
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) return true // JPEG
        if (bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() && bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()) return true // PNG
        return false
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(total + count <= maxBytes) { "Attachment exceeds the allowed size." }
            total += count
            output.write(buffer, 0, count)
        }
        require(total > 0) { "The selected file is empty." }
        return output.toByteArray()
    }

    private fun safeFileName(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(100)
            .ifBlank { "attachment" }

    override suspend fun uploadImage(imageUri: Uri): String {
        val context = MyApplication.appContext
        check(isFirebaseAvailable) { "Image uploads require a Firebase connection." }
        val imageBytes = context.contentResolver.openInputStream(imageUri)?.use {
            readBounded(it, MAX_CHAT_IMAGE_BYTES)
        } ?: throw IllegalArgumentException("The selected image could not be opened.")
        require(isSupportedImage(imageBytes)) { "Choose a JPEG, PNG, or GIF image." }

        val isGif = isGif(imageBytes)
        val extension = if (isGif) "gif" else "jpg"
        val contentType = if (isGif) "image/gif" else "image/jpeg"
        val imageRef = FirebaseStorage.getInstance().reference
            .child("images/${UUID.randomUUID()}.$extension")
        val metadata = StorageMetadata.Builder().setContentType(contentType).build()
        imageRef.putBytes(imageBytes, metadata).await()
        return imageRef.downloadUrl.await().toString().also {
            check(it.startsWith("https://")) { "Image upload did not return a valid URL." }
        }
    }

    override suspend fun uploadStoryImage(imageUri: Uri, ownerId: String): String {
        require(ownerId.matches(Regex("[A-Za-z0-9_-]+"))) { "A valid story owner is required." }

        val context = MyApplication.appContext
        val imageBytes = context.contentResolver.openInputStream(imageUri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var totalBytes = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(count < MAX_STORY_IMAGE_BYTES - totalBytes) {
                    "Story images must be smaller than 15 MB."
                }
                totalBytes += count
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw IllegalArgumentException("The selected image could not be opened.")

        require(imageBytes.isNotEmpty()) { "The selected image is empty." }
        require(isSupportedImage(imageBytes)) { "Choose a JPEG, PNG, or GIF image." }

        val (extension, contentType) = when {
            isGif(imageBytes) -> "gif" to "image/gif"
            imageBytes[0] == 0x89.toByte() -> "png" to "image/png"
            else -> "jpg" to "image/jpeg"
        }
        val storageRef = FirebaseStorage.getInstance().reference
            .child("stories/$ownerId/${UUID.randomUUID()}.$extension")
        val metadata = StorageMetadata.Builder().setContentType(contentType).build()
        storageRef.putBytes(imageBytes, metadata).await()
        val downloadUrl = storageRef.downloadUrl.await().toString()
        check(downloadUrl.startsWith("https://")) { "Story image upload did not return a valid URL." }
        return downloadUrl
    }

    override suspend fun uploadAudio(audioFile: File): String {
        check(isFirebaseAvailable) { "Audio uploads require a Firebase connection." }
        require(audioFile.exists()) { "The recorded audio file is missing." }
        val audioBytes = FileInputStream(audioFile).use { readBounded(it, MAX_AUDIO_BYTES) }
        val audioRef = FirebaseStorage.getInstance().reference.child("audio/${UUID.randomUUID()}.m4a")
        val metadata = StorageMetadata.Builder().setContentType("audio/mp4").build()
        audioRef.putBytes(audioBytes, metadata).await()
        return audioRef.downloadUrl.await().toString().also {
            check(it.startsWith("https://")) { "Audio upload did not return a valid URL." }
        }
    }

    override suspend fun uploadVideo(videoUri: Uri, displayName: String): String {
        val context = MyApplication.appContext
        check(isFirebaseAvailable) { "Video uploads require a Firebase connection." }
        val contentType = context.contentResolver.getType(videoUri) ?: "video/mp4"
        require(contentType.startsWith("video/")) { "Choose a video file." }
        val bytes = context.contentResolver.openInputStream(videoUri)?.use {
            readBounded(it, MAX_VIDEO_BYTES)
        } ?: throw IllegalArgumentException("The selected video could not be opened.")
        val ref = FirebaseStorage.getInstance().reference
            .child("videos/${UUID.randomUUID()}-${safeFileName(displayName)}")
        val metadata = StorageMetadata.Builder().setContentType(contentType).build()
        ref.putBytes(bytes, metadata).await()
        return ref.downloadUrl.await().toString().also {
            check(it.startsWith("https://")) { "Video upload did not return a valid URL." }
        }
    }

    override suspend fun uploadDocument(documentUri: Uri, displayName: String): String {
        val context = MyApplication.appContext
        check(isFirebaseAvailable) { "Document uploads require a Firebase connection." }
        val bytes = context.contentResolver.openInputStream(documentUri)?.use {
            readBounded(it, MAX_DOCUMENT_BYTES)
        } ?: throw IllegalArgumentException("The selected document could not be opened.")
        val contentType = context.contentResolver.getType(documentUri) ?: "application/octet-stream"
        val ref = FirebaseStorage.getInstance().reference
            .child("documents/${UUID.randomUUID()}-${safeFileName(displayName)}")
        val metadata = StorageMetadata.Builder().setContentType(contentType).build()
        ref.putBytes(bytes, metadata).await()
        return ref.downloadUrl.await().toString().also {
            check(it.startsWith("https://")) { "Document upload did not return a valid URL." }
        }
    }

    private companion object {
        const val MAX_STORY_IMAGE_BYTES = 15 * 1024 * 1024
        const val MAX_CHAT_IMAGE_BYTES = 15 * 1024 * 1024
        const val MAX_AUDIO_BYTES = 25 * 1024 * 1024
        const val MAX_VIDEO_BYTES = 100 * 1024 * 1024
        const val MAX_DOCUMENT_BYTES = 50 * 1024 * 1024
    }
}
