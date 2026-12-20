package com.example.myrealtimechatapp.ui.call

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

class AgoraProductionCallEngine(private val context: Context) {

    @Volatile
    var onTokenRefreshRequested: (() -> Unit)? = null

    private var rtcEngine: RtcEngine? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // Official App ID-Only Agora App ID (No Token Required - Unlocked for multi-user channels)
    private val appId = "7d00239001c94928b4efb0f3731c7ffe"

    private val _remoteUid = MutableStateFlow<Int?>(null)
    val remoteUid: StateFlow<Int?> = _remoteUid.asStateFlow()

    private val _isJoined = MutableStateFlow(false)
    val isJoined: StateFlow<Boolean> = _isJoined.asStateFlow()

    private val remoteUserQuitChannel = Channel<Unit>(Channel.BUFFERED)
    val remoteUserQuitEvent: Flow<Unit> = remoteUserQuitChannel.receiveAsFlow()

    private val rtcEventHandler = object : IRtcEngineEventHandler() {

        override fun onTokenPrivilegeWillExpire(token: String?) {
            Log.w("AgoraAudioDiag", "Agora token will expire soon; requesting renewal")
            mainHandler.post {
                onTokenRefreshRequested?.invoke()
            }
        }

        override fun onRequestToken() {
            Log.w("AgoraAudioDiag", "Agora token expired; requesting a new token")
            mainHandler.post {
                onTokenRefreshRequested?.invoke()
            }
        }
        override fun onUserJoined(uid: Int, elapsed: Int) {
            Log.d("AgoraAudioDiag", "onUserJoined: uid=$uid, elapsed=$elapsed")
            mainHandler.post {
                _remoteUid.value = uid
            }
        }

        override fun onFirstRemoteVideoDecoded(uid: Int, width: Int, height: Int, elapsed: Int) {
            Log.d("AgoraAudioDiag", "onFirstRemoteVideoDecoded: uid=$uid, width=$width, height=$height, elapsed=$elapsed")
            mainHandler.post {
                _remoteUid.value = uid
            }
        }

        override fun onRemoteVideoStateChanged(uid: Int, state: Int, reason: Int, elapsed: Int) {
            Log.d("AgoraAudioDiag", "onRemoteVideoStateChanged: uid=$uid, state=$state, reason=$reason, elapsed=$elapsed")
            if (state == Constants.REMOTE_VIDEO_STATE_DECODING || state == Constants.REMOTE_VIDEO_STATE_STARTING) {
                mainHandler.post {
                    _remoteUid.value = uid
                }
            }
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            Log.d("AgoraAudioDiag", "onUserOffline: uid=$uid, reason=$reason")
            mainHandler.post {
                if (_remoteUid.value == uid) {
                    _remoteUid.value = null
                    if (reason == Constants.USER_OFFLINE_QUIT) {
                        Log.d("AgoraAudioDiag", "Emitting remoteUserQuitEvent via Channel for tracked uid=$uid")
                        remoteUserQuitChannel.trySend(Unit)
                    }
                }
            }
        }

        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            Log.d("AgoraAudioDiag", "onJoinChannelSuccess: channel=$channel, uid=$uid, elapsed=$elapsed")
            mainHandler.post {
                _isJoined.value = true
                val speakerRes = rtcEngine?.setEnableSpeakerphone(true) ?: -999
                Log.d("AgoraAudioDiag", "onJoinChannelSuccess -> setEnableSpeakerphone(true) returnCode=$speakerRes")
            }
        }

        override fun onLocalAudioStateChanged(state: Int, error: Int) {
            Log.d("AgoraAudioDiag", "onLocalAudioStateChanged: state=$state, error=$error")
        }

        override fun onRemoteAudioStateChanged(uid: Int, state: Int, reason: Int, elapsed: Int) {
            Log.d("AgoraAudioDiag", "onRemoteAudioStateChanged: uid=$uid, state=$state, reason=$reason, elapsed=$elapsed")
        }

        override fun onAudioPublishStateChanged(channel: String?, oldState: Int, newState: Int, elapseSinceLastState: Int) {
            Log.d("AgoraAudioDiag", "onAudioPublishStateChanged: channel=$channel, oldState=$oldState, newState=$newState, elapsed=$elapseSinceLastState")
        }

        override fun onAudioSubscribeStateChanged(channel: String?, uid: Int, oldState: Int, newState: Int, elapseSinceLastState: Int) {
            Log.d("AgoraAudioDiag", "onAudioSubscribeStateChanged: channel=$channel, uid=$uid, oldState=$oldState, newState=$newState, elapsed=$elapseSinceLastState")
        }

        override fun onFirstRemoteAudioFrame(uid: Int, elapsed: Int) {
            Log.d("AgoraAudioDiag", "onFirstRemoteAudioFrame: uid=$uid, elapsed=$elapsed")
        }

        override fun onAudioRouteChanged(routing: Int) {
            Log.d("AgoraAudioDiag", "onAudioRouteChanged: routing=$routing")
        }

        override fun onError(err: Int) {
            Log.e("AgoraAudioDiag", "onError: errCode=$err")
        }
    }

    fun initEngine(isVideoCall: Boolean) {
        if (rtcEngine != null) return

        try {
            val config = RtcEngineConfig()
            config.mContext = context.applicationContext
            config.mAppId = appId
            config.mEventHandler = rtcEventHandler
            config.mChannelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION

            val engine = RtcEngine.create(config)
            rtcEngine = engine

            val roleRes = engine.setClientRole(Constants.CLIENT_ROLE_BROADCASTER)
            Log.d("AgoraAudioDiag", "initEngine -> setClientRole returnCode=$roleRes")

            val audioRes = engine.enableAudio()
            Log.d("AgoraAudioDiag", "initEngine -> enableAudio returnCode=$audioRes")

            val speakerRes = engine.setEnableSpeakerphone(true)
            Log.d("AgoraAudioDiag", "initEngine -> setEnableSpeakerphone returnCode=$speakerRes")

            if (isVideoCall) {
                val videoRes = engine.enableVideo()
                Log.d("AgoraAudioDiag", "initEngine -> enableVideo returnCode=$videoRes")

                val localVideoRes = engine.enableLocalVideo(true)
                Log.d("AgoraAudioDiag", "initEngine -> enableLocalVideo returnCode=$localVideoRes")

                val previewRes = engine.startPreview()
                Log.d("AgoraAudioDiag", "initEngine -> startPreview returnCode=$previewRes")
            } else {
                val disableVideoRes = engine.disableVideo()
                Log.d("AgoraAudioDiag", "initEngine -> disableVideo returnCode=$disableVideoRes")
            }
        } catch (e: Exception) {
            Log.e("AgoraAudioDiag", "Error in initEngine: ${e.message}", e)
        }
    }

    fun joinChannel(token: String, rawChannelName: String, isVideoCall: Boolean) {
        initEngine(isVideoCall)

        try {
            val roleRes = rtcEngine?.setClientRole(Constants.CLIENT_ROLE_BROADCASTER) ?: -999
            Log.d("AgoraAudioDiag", "joinChannel -> setClientRole returnCode=$roleRes")

            val audioRes = rtcEngine?.enableAudio() ?: -999
            Log.d("AgoraAudioDiag", "joinChannel -> enableAudio returnCode=$audioRes")

            if (isVideoCall) {
                val videoRes = rtcEngine?.enableVideo() ?: -999
                Log.d("AgoraAudioDiag", "joinChannel -> enableVideo returnCode=$videoRes")

                val localVideoRes = rtcEngine?.enableLocalVideo(true) ?: -999
                Log.d("AgoraAudioDiag", "joinChannel -> enableLocalVideo returnCode=$localVideoRes")

                val previewRes = rtcEngine?.startPreview() ?: -999
                Log.d("AgoraAudioDiag", "joinChannel -> startPreview returnCode=$previewRes")
            }

            val joinRes = rtcEngine?.joinChannel(token, rawChannelName, "", 0) ?: -999
            Log.d("AgoraAudioDiag", "joinChannel -> joinChannel(rawChannelName=$rawChannelName) returnCode=$joinRes")
        } catch (e: Exception) {
            Log.e("AgoraAudioDiag", "Error in joinChannel: ${e.message}", e)
        }
    }

    fun setupLocalVideoView(view: View) {
        try {
            rtcEngine?.enableVideo()
            rtcEngine?.enableLocalVideo(true)
            rtcEngine?.setupLocalVideo(VideoCanvas(view, VideoCanvas.RENDER_MODE_HIDDEN, 0))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setupRemoteVideoView(view: View, uid: Int) {
        try {
            rtcEngine?.setupRemoteVideo(VideoCanvas(view, VideoCanvas.RENDER_MODE_HIDDEN, uid))
            rtcEngine?.muteRemoteVideoStream(uid, false)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun muteLocalAudioStream(isMuted: Boolean) {
        try {
            val res = rtcEngine?.muteLocalAudioStream(isMuted) ?: -999
            Log.d("AgoraAudioDiag", "muteLocalAudioStream($isMuted) returnCode=$res")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun switchCamera() {
        try {
            val res = rtcEngine?.switchCamera() ?: -999
            Log.d("AgoraAudioDiag", "switchCamera returnCode=$res")
        } catch (e: Exception) {
            Log.e("AgoraAudioDiag", "switchCamera failed: ${e.message}", e)
        }
    }

    fun muteLocalVideoStream(isMuted: Boolean) {
        try {
            val res = rtcEngine?.muteLocalVideoStream(isMuted) ?: -999
            Log.d("AgoraAudioDiag", "muteLocalVideoStream($isMuted) returnCode=$res")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setEnableSpeakerphone(isSpeaker: Boolean) {
        try {
            val res = rtcEngine?.setEnableSpeakerphone(isSpeaker) ?: -999
            Log.d("AgoraAudioDiag", "setEnableSpeakerphone($isSpeaker) returnCode=$res")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun renewToken(token: String): Int {
        if (token.isBlank()) {
            Log.e("AgoraAudioDiag", "renewToken: token is blank")
            return -2
        }

        return try {
            val result = rtcEngine?.renewToken(token) ?: -999
            Log.d("AgoraAudioDiag", "renewToken returnCode=$result")
            result
        } catch (e: Exception) {
            Log.e("AgoraAudioDiag", "renewToken failed: ${e.message}", e)
            -999
        }
    }

    fun leaveChannel() {
        try {
            rtcEngine?.stopPreview()
            val res = rtcEngine?.leaveChannel() ?: -999
            Log.d("AgoraAudioDiag", "leaveChannel returnCode=$res")
            mainHandler.post {
                _isJoined.value = false
                _remoteUid.value = null
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun destroy() {
        leaveChannel()
        try {
            RtcEngine.destroy()
            rtcEngine = null
            Log.d("AgoraAudioDiag", "RtcEngine destroyed")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

