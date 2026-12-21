package com.example.myrealtimechatapp.ui.chat

import android.content.Context
import android.provider.OpenableColumns
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.MyApplication
import com.example.myrealtimechatapp.data.ChatRepository
import com.example.myrealtimechatapp.data.ChatRepositoryImpl
import com.example.myrealtimechatapp.data.MediaRepository
import com.example.myrealtimechatapp.data.MediaRepositoryImpl
import com.example.myrealtimechatapp.data.UserRepository
import com.example.myrealtimechatapp.data.UserRepositoryImpl
import com.example.myrealtimechatapp.data.PrivacyRepository
import com.example.myrealtimechatapp.data.PrivacyRepositoryImpl
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.model.MessageType
import com.example.myrealtimechatapp.model.PollData
import com.example.myrealtimechatapp.model.PollOption
import com.example.myrealtimechatapp.util.ImageCompressor
import com.example.myrealtimechatapp.util.LocalStorageHelper
import com.example.myrealtimechatapp.util.SoundFXHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatViewModel(
    private val repository: ChatRepository = ChatRepositoryImpl(),
    private val userRepository: UserRepository = UserRepositoryImpl(),
    private val mediaRepository: MediaRepository = MediaRepositoryImpl(),
    private val privacyRepository: PrivacyRepository = PrivacyRepositoryImpl()
) : ViewModel() {

    private val firebaseAuth: FirebaseAuth? by lazy {
        try { FirebaseAuth.getInstance() } catch (_: Exception) { null }
    }

    private val localStorageHelper by lazy { LocalStorageHelper(MyApplication.appContext) }

    val currentUserId: String
        get() = firebaseAuth?.currentUser?.uid ?: "user_me"

    val currentUserName: String
        get() {
            val profile = localStorageHelper.getProfile(currentUserId)
            return profile?.displayName?.ifEmpty { firebaseAuth?.currentUser?.email?.substringBefore("@") } ?: "እኔ (Me)"
        }

    val currentUserAvatarUrl: String?
        get() = localStorageHelper.getProfile(currentUserId)?.avatarUrl

    private var currentChatRoomId: String = "global_public_room"
    private var otherUserId: String = ""

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _recipientOnlineStatus = MutableStateFlow("offline")
    val recipientOnlineStatus: StateFlow<String> = _recipientOnlineStatus.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _sendError = MutableStateFlow<String?>(null)
    val sendError: StateFlow<String?> = _sendError.asStateFlow()

    private val _isLoadingOlder = MutableStateFlow(false)
    val isLoadingOlder: StateFlow<Boolean> = _isLoadingOlder.asStateFlow()
    private var hasMoreOlderMessages = true

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    private val _isOtherUserTyping = MutableStateFlow(false)
    val isOtherUserTyping: StateFlow<Boolean> = _isOtherUserTyping.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _replyingMessage = MutableStateFlow<ChatMessage?>(null)
    val replyingMessage: StateFlow<ChatMessage?> = _replyingMessage.asStateFlow()

    private var typingJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var isCurrentlyTypingInFirestore = false
    private var previousMessageCount = 0

    fun setRecipient(targetUserId: String) {
        if (otherUserId != targetUserId) {
            hasMoreOlderMessages = true
            previousMessageCount = 0
        }
        otherUserId = targetUserId
        val myId = currentUserId
        currentChatRoomId = if (targetUserId == "public_global_room") {
            "global_public_room"
        } else if (targetUserId.startsWith("group_")) {
            targetUserId
        } else if (myId < targetUserId) {
            "${myId}_${targetUserId}"
        } else {
            "${targetUserId}_${myId}"
        }

        viewModelScope.launch(Dispatchers.IO) {
            userRepository.setUserOnlineStatus(currentUserId, true)
            repository.markMessagesAsRead(currentChatRoomId, currentUserId)
            repository.sendScheduledMessages(currentChatRoomId)
        }

        viewModelScope.launch {
            userRepository.getUserOnlineStatusFlow(targetUserId).collect { (isOnline, lastSeen) ->
                val now = System.currentTimeMillis()
                if (isOnline && (now - lastSeen < 120000L)) {
                    _recipientOnlineStatus.value = "🟢 online"
                } else {
                    val formattedTime = try {
                        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(lastSeen))
                    } catch (_: Exception) {
                        "offline"
                    }
                    _recipientOnlineStatus.value = "last seen at $formattedTime"
                }
            }
        }

        viewModelScope.launch {
            repository.getMessagesFlow(currentChatRoomId).collect { msgList ->
                if (previousMessageCount > 0 && msgList.size > previousMessageCount) {
                    val latest = msgList.lastOrNull()
                    if (latest != null && latest.senderId != currentUserId) {
                        SoundFXHelper.playReceivedSound()
                    }
                }
                previousMessageCount = msgList.size
                _messages.value = msgList

                val hasUnreadFromOthers = msgList.any { !it.isRead && it.senderId != currentUserId }
                if (hasUnreadFromOthers) {
                    viewModelScope.launch(Dispatchers.IO) {
                        repository.markMessagesAsRead(currentChatRoomId, currentUserId)
                    }
                }
            }
        }

        viewModelScope.launch {
            repository.getTypingStatusFlow(currentChatRoomId, targetUserId).collect { typing ->
                _isOtherUserTyping.value = typing
            }
        }

        viewModelScope.launch {
            repository.getDraftFlow(currentChatRoomId, currentUserId).collect { draft ->
                if (_editingMessage.value == null) {
                    _inputText.value = draft
                }
            }
        }
    }

    fun onInputTextChanged(text: String) {
        _inputText.value = text
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveDraft(currentChatRoomId, currentUserId, text)
        }

        val hasText = text.isNotEmpty()
        if (hasText && !isCurrentlyTypingInFirestore) {
            isCurrentlyTypingInFirestore = true
            viewModelScope.launch(Dispatchers.IO) {
                repository.setTypingStatus(currentChatRoomId, currentUserId, true)
            }
        }

        typingJob?.cancel()
        typingJob = viewModelScope.launch(Dispatchers.IO) {
            delay(3000)
            if (isCurrentlyTypingInFirestore) {
                isCurrentlyTypingInFirestore = false
                repository.setTypingStatus(currentChatRoomId, currentUserId, false)
            }
        }
    }

    fun setRecordingState(recording: Boolean) {
        _isRecording.value = recording
        recordingTimerJob?.cancel()

        if (recording) {
            _recordingSeconds.value = 0
            recordingTimerJob = viewModelScope.launch {
                while (_isRecording.value) {
                    delay(1000)
                    _recordingSeconds.value += 1
                }
            }
        } else {
            _recordingSeconds.value = 0
        }
    }

    fun startEditing(message: ChatMessage) {
        if (message.senderId == currentUserId && !message.isDeleted) {
            _editingMessage.value = message
            _inputText.value = message.text
            _replyingMessage.value = null
        }
    }

    fun cancelEditing() {
        _editingMessage.value = null
        _inputText.value = ""
    }

    fun startReply(message: ChatMessage) {
        if (!message.isDeleted) {
            val summaryText = when (message.messageType) {
                MessageType.IMAGE -> "🖼 Photo"
                MessageType.VIDEO -> "🎬 Video"
                MessageType.AUDIO -> "🎵 Voice note"
                MessageType.DOCUMENT -> "📄 Document"
                MessageType.PAYMENT -> "💸 Payment"
                else -> message.text.ifEmpty { "Message" }
            }
            _replyingMessage.value = message.copy(text = summaryText)
            _editingMessage.value = null
        }
    }

    fun cancelReply() {
        _replyingMessage.value = null
    }

    fun sendMessage() {
        val textToSend = _inputText.value.trim()
        if (textToSend.isEmpty()) return

        val currentEdit = _editingMessage.value
        if (currentEdit != null) {
            viewModelScope.launch {
                repository.editMessage(currentChatRoomId, currentEdit.id, textToSend)
                _editingMessage.value = null
                _inputText.value = ""
                isCurrentlyTypingInFirestore = false
                repository.setTypingStatus(currentChatRoomId, currentUserId, false)
            }
            return
        }

        val currentReply = _replyingMessage.value

        viewModelScope.launch {
            _isSending.value = true
            _sendError.value = null
            val message = ChatMessage(
                senderId = currentUserId,
                senderName = currentUserName,
                senderAvatarUrl = currentUserAvatarUrl,
                text = textToSend,
                messageType = MessageType.TEXT,
                timestamp = System.currentTimeMillis(),
                replyToMessageId = currentReply?.id,
                replyToSenderName = currentReply?.senderName,
                replyToText = currentReply?.text
            )
            try {
                repository.sendMessage(currentChatRoomId, message)
                SoundFXHelper.playSentSound()
                _inputText.value = ""
                _replyingMessage.value = null
                isCurrentlyTypingInFirestore = false
                try {
                    repository.setTypingStatus(currentChatRoomId, currentUserId, false)
                } catch (failure: Exception) {
                    Log.w("ChatViewModel", "Message sent, but typing status did not sync.", failure)
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                _sendError.value = failure.message ?: "Message could not be sent. Tap retry on it."
                Log.e("ChatViewModel", "Failed to send message.", failure)
            } finally {
                _isSending.value = false
            }
        }
    }

    fun toggleReaction(messageId: String, emoji: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val currentMsg = _messages.value.find { it.id == messageId } ?: return@launch
                val existingEmoji = currentMsg.reactions[currentUserId]
                val newEmoji = if (existingEmoji == emoji) null else emoji
                repository.setReaction(currentChatRoomId, messageId, newEmoji, currentUserId)
            } catch (e: Exception) {
                Log.e("ChatViewModel", "Error toggling reaction for message $messageId: ${e.message}", e)
            }
        }
    }

    fun sendPayment(amount: Double, providerName: String, transactionId: String) {
        viewModelScope.launch {
            SoundFXHelper.playSentSound()
            val message = ChatMessage(
                senderId = currentUserId,
                senderName = currentUserName,
                senderAvatarUrl = currentUserAvatarUrl,
                text = "💸 ${amount} ETB (${providerName}) • ID: ${transactionId}",
                messageType = MessageType.PAYMENT,
                timestamp = System.currentTimeMillis()
            )
            repository.sendMessage(currentChatRoomId, message)
        }
    }

    fun sendSticker(stickerUrl: String) {
        viewModelScope.launch {
            SoundFXHelper.playSentSound()
            val message = ChatMessage(
                senderId = currentUserId,
                senderName = currentUserName,
                senderAvatarUrl = currentUserAvatarUrl,
                text = "🌟 Sticker",
                mediaUrl = stickerUrl,
                messageType = MessageType.STICKER,
                timestamp = System.currentTimeMillis()
            )
            repository.sendMessage(currentChatRoomId, message)
        }
    }

    fun sendGif(gifUrl: String) {
        viewModelScope.launch {
            SoundFXHelper.playSentSound()
            val message = ChatMessage(
                senderId = currentUserId,
                senderName = currentUserName,
                senderAvatarUrl = currentUserAvatarUrl,
                text = "🎞 GIF",
                mediaUrl = gifUrl,
                messageType = MessageType.IMAGE,
                timestamp = System.currentTimeMillis()
            )
            repository.sendMessage(currentChatRoomId, message)
        }
    }

    fun sendContact(name: String, phoneNumber: String) {
        viewModelScope.launch {
            SoundFXHelper.playSentSound()
            val message = ChatMessage(
                senderId = currentUserId,
                senderName = currentUserName,
                senderAvatarUrl = currentUserAvatarUrl,
                text = "👤 Contact: $name ($phoneNumber)",
                messageType = MessageType.CONTACT,
                timestamp = System.currentTimeMillis()
            )
            repository.sendMessage(currentChatRoomId, message)
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(currentChatRoomId, messageId)
        }
    }

    fun blockRecipient(onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                privacyRepository.blockUser(currentUserId, otherUserId)
                onComplete(true)
            } catch (_: Exception) {
                onComplete(false)
            }
        }
    }

    fun reportRecipient(reason: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                privacyRepository.reportUser(currentUserId, otherUserId, reason)
                onComplete(true)
            } catch (_: Exception) {
                onComplete(false)
            }
        }
    }

    fun retryMessage(message: ChatMessage) {
        viewModelScope.launch {
            _sendError.value = null
            try {
                repository.retryMessage(currentChatRoomId, message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sendError.value = e.message ?: "Message retry failed."
                Log.e("ChatViewModel", "Failed to retry message ${message.id}", e)
            }
        }
    }

    fun forwardMessage(message: ChatMessage) {
        viewModelScope.launch {
            repository.forwardMessage(currentChatRoomId, message)
        }
    }

    fun togglePinned(message: ChatMessage) {
        viewModelScope.launch {
            repository.setMessagePinned(currentChatRoomId, message.id, !message.isPinned)
        }
    }

    fun scheduleMessage(sendAt: Long) {
        val text = _inputText.value.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            repository.scheduleMessage(
                currentChatRoomId,
                ChatMessage(
                    senderId = currentUserId,
                    senderName = currentUserName,
                    senderAvatarUrl = currentUserAvatarUrl,
                    text = text,
                    messageType = MessageType.TEXT,
                    timestamp = System.currentTimeMillis()
                ),
                sendAt
            )
            _inputText.value = ""
            repository.saveDraft(currentChatRoomId, currentUserId, "")
        }
    }

    fun sendPoll(question: String, options: List<String>, allowMultiple: Boolean) {
        if (question.isBlank() || options.size < 2) return
        viewModelScope.launch {
            val poll = PollData(
                question = question.trim(),
                options = options.filter { it.isNotBlank() }.mapIndexed { index, text ->
                    PollOption(id = "option_$index", text = text.trim())
                },
                allowMultipleAnswers = allowMultiple
            )
            repository.sendMessage(
                currentChatRoomId,
                ChatMessage(
                    senderId = currentUserId,
                    senderName = currentUserName,
                    senderAvatarUrl = currentUserAvatarUrl,
                    text = question.trim(),
                    messageType = MessageType.POLL,
                    timestamp = System.currentTimeMillis(),
                    poll = poll
                )
            )
        }
    }

    fun voteInPoll(message: ChatMessage, optionId: String) {
        viewModelScope.launch {
            repository.voteInPoll(currentChatRoomId, message.id, optionId, currentUserId)
        }
    }

    fun closePoll(message: ChatMessage) {
        viewModelScope.launch {
            repository.closePoll(currentChatRoomId, message.id)
        }
    }

    suspend fun loadOlderMessages(limit: Int = 50) {
        if (_isLoadingOlder.value || !hasMoreOlderMessages) return
        val oldestTimestamp = _messages.value.minOfOrNull { it.timestamp } ?: return
        _isLoadingOlder.value = true
        try {
            val older = repository.loadOlderMessages(currentChatRoomId, oldestTimestamp, limit)
            hasMoreOlderMessages = older.size >= limit
            if (older.isNotEmpty()) {
                _messages.value = (older + _messages.value).distinctBy { it.id }.sortedBy { it.timestamp }
                localStorageHelper.saveMessages(currentChatRoomId, _messages.value)
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            _sendError.value = failure.message ?: "Older messages could not be loaded."
            Log.e("ChatViewModel", "Failed to load older messages.", failure)
        } finally {
            _isLoadingOlder.value = false
        }
    }

    fun clearSendError() {
        _sendError.value = null
    }

    fun sendImageUri(context: Context, rawUri: Uri) {
        viewModelScope.launch {
            try {
                _isUploading.value = true
                _sendError.value = null
                val compressedUri = ImageCompressor.compressImage(context, rawUri)
                val mediaUrl = mediaRepository.uploadImage(compressedUri)

                val currentReply = _replyingMessage.value

                val message = ChatMessage(
                    senderId = currentUserId,
                    senderName = currentUserName,
                    senderAvatarUrl = currentUserAvatarUrl,
                    text = "🖼 ፎቶ",
                    mediaUrl = mediaUrl,
                    messageType = MessageType.IMAGE,
                    timestamp = System.currentTimeMillis(),
                    replyToMessageId = currentReply?.id,
                    replyToSenderName = currentReply?.senderName,
                    replyToText = currentReply?.text
                )
                repository.sendMessage(currentChatRoomId, message)
                SoundFXHelper.playSentSound()
                _replyingMessage.value = null
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                _sendError.value = failure.message ?: "Image could not be uploaded."
                Log.e("ChatViewModel", "Failed to send image.", failure)
            } finally {
                _isUploading.value = false
            }
        }
    }

    fun sendVideoUri(context: Context, uri: Uri) {
        sendAttachment(context, uri, MessageType.VIDEO, "Video")
    }

    fun sendDocumentUri(context: Context, uri: Uri) {
        sendAttachment(context, uri, MessageType.DOCUMENT, "Document")
    }

    private fun sendAttachment(context: Context, uri: Uri, type: MessageType, label: String) {
        viewModelScope.launch {
            _isUploading.value = true
            _sendError.value = null
            try {
                val displayName = context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }?.takeIf { it.isNotBlank() } ?: "$label attachment"
                val mediaUrl = when (type) {
                    MessageType.VIDEO -> mediaRepository.uploadVideo(uri, displayName)
                    MessageType.DOCUMENT -> mediaRepository.uploadDocument(uri, displayName)
                    else -> error("Unsupported attachment type.")
                }
                val currentReply = _replyingMessage.value
                repository.sendMessage(
                    currentChatRoomId,
                    ChatMessage(
                        senderId = currentUserId,
                        senderName = currentUserName,
                        senderAvatarUrl = currentUserAvatarUrl,
                        text = displayName,
                        mediaUrl = mediaUrl,
                        messageType = type,
                        timestamp = System.currentTimeMillis(),
                        replyToMessageId = currentReply?.id,
                        replyToSenderName = currentReply?.senderName,
                        replyToText = currentReply?.text
                    )
                )
                SoundFXHelper.playSentSound()
                _replyingMessage.value = null
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                _sendError.value = failure.message ?: "$label could not be uploaded."
                Log.e("ChatViewModel", "Failed to send $label attachment.", failure)
            } finally {
                _isUploading.value = false
            }
        }
    }

    fun sendAudioFile(audioFile: File) {
        viewModelScope.launch {
            _isUploading.value = true
            _sendError.value = null
            try {
                val mediaUrl =
                mediaRepository.uploadAudio(audioFile)
                val currentReply = _replyingMessage.value
                val message = ChatMessage(
                    senderId = currentUserId,
                    senderName = currentUserName,
                    senderAvatarUrl = currentUserAvatarUrl,
                    text = "🎙 Voice message",
                    mediaUrl = mediaUrl,
                    messageType = MessageType.AUDIO,
                    timestamp = System.currentTimeMillis(),
                    replyToMessageId = currentReply?.id,
                    replyToSenderName = currentReply?.senderName,
                    replyToText = currentReply?.text
                )
                repository.sendMessage(currentChatRoomId, message)
                SoundFXHelper.playSentSound()
                _replyingMessage.value = null
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                _sendError.value = failure.message ?: "Voice message could not be uploaded."
                Log.e("ChatViewModel", "Failed to send voice message.", failure)
            } finally {
                _isUploading.value = false
            }
        }
    }
}
