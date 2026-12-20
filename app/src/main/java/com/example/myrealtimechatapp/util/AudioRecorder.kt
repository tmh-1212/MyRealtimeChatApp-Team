package com.example.myrealtimechatapp.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.io.FileOutputStream

class AudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var fos: FileOutputStream? = null

    private fun createRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    @Synchronized
    fun startRecording(outputFile: File) {
        if (recorder != null) {
            return
        }

        var stream: FileOutputStream? = null
        var rec: MediaRecorder? = null
        try {
            stream = FileOutputStream(outputFile)
            fos = stream

            rec = createRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(stream.fd)
                prepare()
                start()
            }
            recorder = rec
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                rec?.release()
            } catch (_: Exception) {}
            try {
                stream?.close()
            } catch (_: Exception) {}
            recorder = null
            fos = null
        }
    }

    @Synchronized
    fun stopRecording() {
        val rec = recorder
        recorder = null
        try {
            rec?.stop()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            try {
                rec?.release()
            } catch (_: Exception) {}
        }

        val stream = fos
        fos = null
        try {
            stream?.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
