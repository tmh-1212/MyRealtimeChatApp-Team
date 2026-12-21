package com.example.myrealtimechatapp.model

enum class CallType {
    AUDIO,
    VIDEO
}

enum class CallStatus {
    CALLING,
    ACCEPTED,
    REJECTED,
    MISSED,
    ENDED
}

data class CallSession(
    val callId: String = "",
    val chatRoomId: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val receiverId: String = "",
    val receiverName: String = "",
    val callType: CallType = CallType.VIDEO,
    val status: CallStatus = CallStatus.CALLING,
    val timestamp: Long = System.currentTimeMillis()
)
