package com.example.myrealtimechatapp.util

import android.media.AudioManager
import android.media.ToneGenerator

object SoundFXHelper {

    private var toneGen: ToneGenerator? = null

    init {
        try {
            toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun playSentSound() {
        try {
            toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun playReceivedSound() {
        try {
            toneGen?.startTone(ToneGenerator.TONE_PROP_ACK, 100)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
