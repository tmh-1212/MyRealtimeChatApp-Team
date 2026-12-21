package com.example.myrealtimechatapp.data

import android.net.Uri
import android.util.Base64
import com.example.myrealtimechatapp.MyApplication
import com.google.firebase.FirebaseApp
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.UUID

interface MediaRepository {
    suspend fun uploadImage(imageUri: Uri): String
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

    override suspend fun uploadImage(imageUri: Uri): String {
        val context = MyApplication.appContext

        val imageBytes = try {
            context.contentResolver.openInputStream(imageUri)?.use { inputStream ->
                val byteBuffer = ByteArrayOutputStream()
                val buffer = ByteArray(1024)
                var len: Int
                while (inputStream.read(buffer).also { len = it } != -1) {
                    byteBuffer.write(buffer, 0, len)
                }
                byteBuffer.toByteArray()
            } ?: return ""
        } catch (e: Exception) {
            e.printStackTrace()
            ByteArray(0)
        }

        if (imageBytes.isEmpty() || !isSupportedImage(imageBytes)) return ""

        val isGif = isGif(imageBytes)
        val extension = if (isGif) "gif" else "jpg"
        val contentType = if (isGif) "image/gif" else "image/jpeg"
        val fallbackPrefix = if (isGif) "data:image/gif;base64" else "data:image/jpeg;base64"

        if (isFirebaseAvailable) {
            try {
                val storageRef = FirebaseStorage.getInstance().reference
                val imageRef = storageRef.child("images/${UUID.randomUUID()}.$extension")
                val metadata = StorageMetadata.Builder()
                    .setContentType(contentType)
                    .build()
                imageRef.putBytes(imageBytes, metadata).await()
                val downloadUrl = imageRef.downloadUrl.await().toString()
                if (downloadUrl.startsWith("http")) {
                    return downloadUrl
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Guaranteed Cross-Device Fallback: Base64 Data String
        val base64String = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        return "$fallbackPrefix,$base64String"
    }

    override suspend fun uploadAudio(audioFile: File): String {
        if (!audioFile.exists() || audioFile.length() == 0L) return ""

        val audioBytes = try {
            FileInputStream(audioFile).use { inputStream ->
                val byteBuffer = ByteArrayOutputStream()
                val buffer = ByteArray(1024)
                var len: Int
                while (inputStream.read(buffer).also { len = it } != -1) {
                    byteBuffer.write(buffer, 0, len)
                }
                byteBuffer.toByteArray()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            ByteArray(0)
        }

        if (audioBytes.isEmpty()) return ""

        if (isFirebaseAvailable) {
            try {
                val storageRef = FirebaseStorage.getInstance().reference
                val audioRef = storageRef.child("audio/${UUID.randomUUID()}.m4a")
                audioRef.putBytes(audioBytes).await()
                val downloadUrl = audioRef.downloadUrl.await().toString()
                if (downloadUrl.startsWith("http")) {
                    return downloadUrl
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        val base64String = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        return "data:audio/m4a;base64,$base64String"
    }

    override suspend fun uploadVideo(videoUri: Uri, displayName: String): String {
        val context = MyApplication.appContext
        val bytes = context.contentResolver.openInputStream(videoUri)?.use { it.readBytes() } ?: return ""
        if (bytes.isEmpty() || bytes.size > 100 * 1024 * 1024) return ""

        if (isFirebaseAvailable) {
            try {
                val ref = FirebaseStorage.getInstance().reference.child("videos/${UUID.randomUUID()}-$displayName")
                val metadata = StorageMetadata.Builder().setContentType("video/mp4").build()
                ref.putBytes(bytes, metadata).await()
                val url = ref.downloadUrl.await().toString()
                if (url.startsWith("http")) return url
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return ""
    }

    override suspend fun uploadDocument(documentUri: Uri, displayName: String): String {
        val context = MyApplication.appContext
        val bytes = context.contentResolver.openInputStream(documentUri)?.use { it.readBytes() } ?: return ""
        if (bytes.isEmpty() || bytes.size > 50 * 1024 * 1024) return ""

        if (isFirebaseAvailable) {
            try {
                val ref = FirebaseStorage.getInstance().reference.child("documents/${UUID.randomUUID()}-$displayName")
                ref.putBytes(bytes).await()
                val url = ref.downloadUrl.await().toString()
                if (url.startsWith("http")) return url
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return ""
    }
}
