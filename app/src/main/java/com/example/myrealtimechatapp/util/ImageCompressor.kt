package com.example.myrealtimechatapp.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object ImageCompressor {

    fun compressImage(context: Context, uri: Uri): Uri {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return uri
            val originalBitmap = BitmapFactory.decodeStream(inputStream) ?: return uri
            inputStream.close()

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
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
            val bytes = outputStream.toByteArray()

            val compressedFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.jpg")
            val fileOutputStream = FileOutputStream(compressedFile)
            fileOutputStream.write(bytes)
            fileOutputStream.flush()
            fileOutputStream.close()

            Uri.fromFile(compressedFile)
        } catch (e: Exception) {
            e.printStackTrace()
            uri
        }
    }
}
