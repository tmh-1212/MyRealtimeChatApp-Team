package com.example.myrealtimechatapp.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object ImageCompressor {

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

    fun compressImage(context: Context, uri: Uri): Uri {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val byteBuffer = ByteArrayOutputStream()
                val buffer = ByteArray(1024)
                var len: Int
                while (inputStream.read(buffer).also { len = it } != -1) {
                    byteBuffer.write(buffer, 0, len)
                }
                byteBuffer.toByteArray()
            } ?: return uri

            if (!isSupportedImage(bytes)) {
                return uri
            }

            if (isGif(bytes)) {
                val gifFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.gif")
                FileOutputStream(gifFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                }
                return Uri.fromFile(gifFile)
            }

            val originalBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return uri

            // Scale down to max 1080p resolution
            val maxDimension = 1080
            val width = originalBitmap.width
            val height = originalBitmap.height

            val scaledBitmap = if (width > maxDimension || height > maxDimension) {
                val ratio = width.toFloat() / height.toFloat()
                val targetWidth = if (width > height) maxDimension else (maxDimension * ratio).toInt()
                val targetHeight = if (height >= width) maxDimension else (maxDimension / ratio).toInt()
                Bitmap.createScaledBitmap(originalBitmap, targetWidth, targetHeight, true)
            } else {
                originalBitmap
            }

            // Compress to JPEG ~80% quality (~200KB)
            val compressedBytes = ByteArrayOutputStream().use { outputStream ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
                outputStream.toByteArray()
            }

            val compressedFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.jpg")
            FileOutputStream(compressedFile).use { fileOutputStream ->
                fileOutputStream.write(compressedBytes)
                fileOutputStream.flush()
            }

            Uri.fromFile(compressedFile)
        } catch (e: Exception) {
            e.printStackTrace()
            uri
        }
    }
}
