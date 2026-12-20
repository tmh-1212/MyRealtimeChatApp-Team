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
    private var isPrepared = false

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
                try {
                    if (isPrepared && mp.isPlaying) {
                        val current = mp.currentPosition
                        val total = mp.duration
                        _currentPositionMs.value = current
                        _durationMs.value = total
                        if (total > 0) {
                            _progress.value = current.toFloat() / total.toFloat()
                        }
                        handler.postDelayed(this, 100)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun playAudio(url: String, onComplete: () -> Unit) {
        if (currentlyPlayingUrl == url) {
            val mp = player
            if (mp != null) {
                if (!isPrepared) {
                    // Still preparing asynchronously; ignore rapid tapping until prepared
                    return
                }
                try {
                    if (mp.isPlaying) {
                        pauseAudio()
                        return
                    } else {
                        mp.start()
                        handler.post(updateProgressRunnable)
                        return
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    stopAudio()
                }
            }
        }

        stopAudio()
        currentlyPlayingUrl = url
        isPrepared = false
        try {
            val newPlayer = MediaPlayer().apply {
                setDataSource(context, Uri.parse(url))
                setOnPreparedListener { mp ->
                    if (mp != player) {
                        try {
                            mp.release()
                        } catch (_: Exception) {}
                        return@setOnPreparedListener
                    }
                    isPrepared = true
                    mp.start()
                    _durationMs.value = mp.duration
                    handler.post(updateProgressRunnable)
                }
                setOnCompletionListener { mp ->
                    if (mp != player) {
                        return@setOnCompletionListener
                    }
                    currentlyPlayingUrl = null
                    isPrepared = false
                    _progress.value = 0f
                    _currentPositionMs.value = 0
                    handler.removeCallbacks(updateProgressRunnable)
                    onComplete()
                }
                setOnErrorListener { mp, _, _ ->
                    if (mp != player) {
                        return@setOnErrorListener true
                    }
                    stopAudio()
                    true
                }
                prepareAsync()
            }
            player = newPlayer
        } catch (e: Exception) {
            e.printStackTrace()
            stopAudio()
        }
    }

    fun pauseAudio() {
        handler.removeCallbacks(updateProgressRunnable)
        try {
            if (isPrepared) {
                player?.pause()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun stopAudio() {
        handler.removeCallbacks(updateProgressRunnable)
        isPrepared = false
        player?.let { mp ->
            try {
                mp.stop()
            } catch (_: Exception) {}
            try {
                mp.release()
            } catch (_: Exception) {}
        }
        player = null
        currentlyPlayingUrl = null
        _progress.value = 0f
        _currentPositionMs.value = 0
        _durationMs.value = 0
    }

    fun isPlaying(url: String): Boolean {
        return currentlyPlayingUrl == url && isPrepared && try { player?.isPlaying == true } catch (_: Exception) { false }
    }

    fun seekTo(progressFraction: Float) {
        player?.let { mp ->
            try {
                if (isPrepared && mp.duration > 0) {
                    val targetMs = (progressFraction * mp.duration).toInt()
                    mp.seekTo(targetMs)
                    _currentPositionMs.value = targetMs
                    _progress.value = progressFraction
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
