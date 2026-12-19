package com.example.myrealtimechatapp.data

import android.net.Uri
import android.util.Base64
import com.example.myrealtimechatapp.MyApplication
import com.google.firebase.FirebaseApp
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.UUID

interface MediaRepository {
    suspend fun uploadImage(imageUri: Uri): String
    suspend fun uploadAudio(audioFile: File): String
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

    override suspend fun uploadImage(imageUri: Uri): String {
        val context = MyApplication.appContext
        val imageBytes = try {
            val inputStream = context.contentResolver.openInputStream(imageUri) ?: return ""
            val byteBuffer = ByteArrayOutputStream()
            val buffer = ByteArray(1024)
            var len: Int
            while (inputStream.read(buffer).also { len = it } != -1) {
                byteBuffer.write(buffer, 0, len)
            }
            inputStream.close()
            byteBuffer.toByteArray()
        } catch (e: Exception) {
            e.printStackTrace()
            ByteArray(0)
        }

        if (imageBytes.isEmpty()) return ""

        if (isFirebaseAvailable) {
            try {
                val storageRef = FirebaseStorage.getInstance().reference
                val imageRef = storageRef.child("images/${UUID.randomUUID()}.jpg")
                imageRef.putBytes(imageBytes).await()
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
        return "data:image/jpeg;base64,$base64String"
    }

    override suspend fun uploadAudio(audioFile: File): String {
        if (!audioFile.exists() || audioFile.length() == 0L) return ""

        val audioBytes = try {
            val inputStream = FileInputStream(audioFile)
            val byteBuffer = ByteArrayOutputStream()
            val buffer = ByteArray(1024)
            var len: Int
            while (inputStream.read(buffer).also { len = it } != -1) {
                byteBuffer.write(buffer, 0, len)
            }
            inputStream.close()
            byteBuffer.toByteArray()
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
}
