package com.example.myrealtimechatapp.util

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioPlayer(private val context: Context) {

    private var player: MediaPlayer? = null
    private var currentlyPlayingUrl: String? = null

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0)
    val currentPositionMs: StateFlow<Int> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0)
    val durationMs: StateFlow<Int> = _durationMs.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private val updateProgressRunnable = object : Runnable {
        override fun run() {
            player?.let { mp ->
                if (mp.isPlaying) {
                    val current = mp.currentPosition
                    val total = mp.duration
                    _currentPositionMs.value = current
                    _durationMs.value = total
                    if (total > 0) {
                        _progress.value = current.toFloat() / total.toFloat()
                    }
                    handler.postDelayed(this, 100)
                }
            }
        }
    }

    fun playAudio(url: String, onComplete: () -> Unit) {
        if (currentlyPlayingUrl == url && player?.isPlaying == true) {
            pauseAudio()
            return
        }

        stopAudio()
        try {
            player = MediaPlayer().apply {
                setDataSource(context, Uri.parse(url))
                prepareAsync()
                setOnPreparedListener { mp ->
                    mp.start()
                    currentlyPlayingUrl = url
                    _durationMs.value = mp.duration
                    handler.post(updateProgressRunnable)
                }
                setOnCompletionListener {
                    currentlyPlayingUrl = null
                    _progress.value = 0f
                    _currentPositionMs.value = 0
                    handler.removeCallbacks(updateProgressRunnable)
                    onComplete()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun pauseAudio() {
        player?.pause()
        handler.removeCallbacks(updateProgressRunnable)
    }

    fun stopAudio() {
        handler.removeCallbacks(updateProgressRunnable)
        player?.stop()
        player?.release()
        player = null
        currentlyPlayingUrl = null
        _progress.value = 0f
        _currentPositionMs.value = 0
        _durationMs.value = 0
    }

    fun isPlaying(url: String): Boolean {
        return currentlyPlayingUrl == url && player?.isPlaying == true
    }

    fun seekTo(progressFraction: Float) {
        player?.let { mp ->
            if (mp.duration > 0) {
                val targetMs = (progressFraction * mp.duration).toInt()
                mp.seekTo(targetMs)
                _currentPositionMs.value = targetMs
                _progress.value = progressFraction
            }
        }
    }
}
