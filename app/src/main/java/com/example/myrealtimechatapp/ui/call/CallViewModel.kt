package com.example.myrealtimechatapp.ui.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.data.CallRepository
import com.example.myrealtimechatapp.data.CallRepositoryImpl
import com.example.myrealtimechatapp.model.CallSession
import com.example.myrealtimechatapp.model.CallStatus
import com.example.myrealtimechatapp.model.CallType
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CallViewModel(
    private val callRepository: CallRepository = CallRepositoryImpl()
) : ViewModel() {

    private val auth: FirebaseAuth? by lazy {
        try { FirebaseAuth.getInstance() } catch (_: Exception) { null }
    }

    val currentUserId: String
        get() = auth?.currentUser?.uid ?: "user_me"

    val currentUserName: String
        get() = auth?.currentUser?.email?.substringBefore("@") ?: "እኔ (Me)"

    private val _callSession = MutableStateFlow<CallSession?>(null)
    val callSession: StateFlow<CallSession?> = _callSession.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isVideoEnabled = MutableStateFlow(true)
    val isVideoEnabled: StateFlow<Boolean> = _isVideoEnabled.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    fun initiateCall(
        chatRoomId: String,
        receiverId: String,
        receiverName: String,
        callType: CallType
    ) {
        val session = CallSession(
            chatRoomId = chatRoomId,
            callerId = currentUserId,
            callerName = currentUserName,
            receiverId = receiverId,
            receiverName = receiverName,
            callType = callType,
            status = CallStatus.CALLING
        )

        _callSession.value = session
        viewModelScope.launch {
            val callId = callRepository.startCall(session)
            listenToCallSession(callId)
        }
    }

    fun listenToCallSession(callId: String) {
        viewModelScope.launch {
            callRepository.getCallSessionFlow(callId).collect { session ->
                if (session != null) {
                    _callSession.value = session
                }
            }
        }
    }

    fun acceptCall(incomingSession: CallSession) {
        val acceptedSession = incomingSession.copy(status = CallStatus.ACCEPTED)
        _callSession.value = acceptedSession

        viewModelScope.launch {
            callRepository.updateCallStatus(incomingSession.callId, CallStatus.ACCEPTED)
            listenToCallSession(incomingSession.callId)
        }
    }

    fun rejectCall(callId: String) {
        viewModelScope.launch {
            callRepository.updateCallStatus(callId, CallStatus.REJECTED)
            _callSession.value = null
        }
    }

    fun endCall() {
        val session = _callSession.value
        session?.let {
            viewModelScope.launch {
                callRepository.updateCallStatus(it.callId, CallStatus.ENDED)
                _callSession.value = null
            }
        }
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
    }

    fun toggleVideo() {
        _isVideoEnabled.value = !_isVideoEnabled.value
    }

    fun toggleSpeaker() {
        _isSpeakerOn.value = !_isSpeakerOn.value
    }
}
