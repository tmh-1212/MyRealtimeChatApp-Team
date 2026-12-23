package com.example.myrealtimechatapp.ui.chat

import android.content.Context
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
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.model.MessageType
import com.example.myrealtimechatapp.util.ImageCompressor
import com.example.myrealtimechatapp.util.LocalStorageHelper
import com.example.myrealtimechatapp.util.SoundFXHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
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
    private val mediaRepository: MediaRepository = MediaRepositoryImpl()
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

    private val _isChatMuted = MutableStateFlow(false)
    val isChatMuted: StateFlow<Boolean> = _isChatMuted.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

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
    private var onlineStatusJob: Job? = null
    private var messagesJob: Job? = null
    private var typingListenerJob: Job? = null
    private var isCurrentlyTypingInFirestore = false
    private var previousMessageCount = 0

    fun setRecipient(targetUserId: String) {
        onlineStatusJob?.cancel()
        messagesJob?.cancel()
        typingListenerJob?.cancel()
        previousMessageCount = 0
        _editingMessage.value = null
        _replyingMessage.value = null
        _isOtherUserTyping.value = false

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
        _isChatMuted.value = localStorageHelper.isChatMuted(currentChatRoomId)

        viewModelScope.launch(Dispatchers.IO) {
            userRepository.setUserOnlineStatus(currentUserId, true)
            repository.markMessagesAsRead(currentChatRoomId, currentUserId)
        }

        onlineStatusJob = viewModelScope.launch {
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

        messagesJob = viewModelScope.launch {
            repository.getMessagesFlow(currentChatRoomId).collect { msgList ->
                if (previousMessageCount > 0 && msgList.size > previousMessageCount) {
                    val latest = msgList.lastOrNull()
                    if (latest != null && latest.senderId != currentUserId && !_isChatMuted.value) {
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

        typingListenerJob = viewModelScope.launch {
            repository.getTypingStatusFlow(currentChatRoomId, targetUserId).collect { typing ->
                _isOtherUserTyping.value = typing
            }
        }
    }

    fun onInputTextChanged(text: String) {
        _inputText.value = text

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

    fun toggleChatMuted() {
        val isMuted = !_isChatMuted.value
        localStorageHelper.setChatMuted(currentChatRoomId, isMuted)
        _isChatMuted.value = isMuted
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
            SoundFXHelper.playSentSound()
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
            repository.sendMessage(currentChatRoomId, message)
            _inputText.value = ""
            _replyingMessage.value = null
            _isSending.value = false
            isCurrentlyTypingInFirestore = false
            repository.setTypingStatus(currentChatRoomId, currentUserId, false)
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
    fun forwardMessage(message: ChatMessage, recipientIds: List<String>) {
        if (message.isDeleted || recipientIds.isEmpty()) return

        viewModelScope.launch {
            try {
                recipientIds.distinct()
                    .filter { it.isNotBlank() && it != currentUserId }
                    .forEach { recipientId ->

                        val destinationRoomId = when {
                            recipientId.startsWith("group_") -> recipientId

                            currentUserId < recipientId ->
                                "${currentUserId}_${recipientId}"

                            else ->
                                "${recipientId}_${currentUserId}"
                        }

                        val forwardedMessage = message.copy(
                            id = "",
                            senderId = currentUserId,
                            senderName = currentUserName,
                            senderAvatarUrl = currentUserAvatarUrl,
                            timestamp = System.currentTimeMillis(),
                            isRead = false,
                            isEdited = false,
                            isForwarded = true,
                            isDeleted = false,
                            replyToMessageId = null,
                            replyToSenderName = null,
                            replyToText = null,
                            reactions = emptyMap()
                        )

                        repository.sendMessage(
                            destinationRoomId,
                            forwardedMessage
                        )
                    }
            } catch (e: Exception) {
                Log.e("ChatViewModel", "Error forwarding message: ${e.message}", e)
            }
        }
    }
    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(currentChatRoomId, messageId)
        }
    }

    fun clearChatHistory(
        deleteSentForEveryone: Boolean = false,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                repository.clearChatHistory(
                    chatRoomId = currentChatRoomId,
                    deleteSentForEveryone = deleteSentForEveryone,
                    currentUserId = currentUserId
                )
                previousMessageCount = 0
                _editingMessage.value = null
                _replyingMessage.value = null
            } catch (e: Exception) {
                Log.e("ChatViewModel", "Error clearing chat history: ${e.message}", e)
            } finally {
                onComplete()
            }
        }
    }

    fun deleteSentTextInCurrentChat(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.deleteSentMessagesInRoom(
                    chatRoomId = currentChatRoomId,
                    senderId = currentUserId,
                    textOnly = true
                )
            } catch (e: Exception) {
                Log.e("ChatViewModel", "Error deleting sent text messages: ${e.message}", e)
            } finally {
                onComplete()
            }
        }
    }

    fun deleteChat(onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                repository.clearChatHistory(
                    chatRoomId = currentChatRoomId,
                    deleteSentForEveryone = false,
                    currentUserId = currentUserId
                )
                if (otherUserId.isNotEmpty() &&
                    otherUserId != "public_global_room" &&
                    !otherUserId.startsWith("group_")
                ) {
                    userRepository.removeActiveChatUser(currentUserId, otherUserId)
                }
                previousMessageCount = 0
                _inputText.value = ""
                _editingMessage.value = null
                _replyingMessage.value = null
            } catch (e: Exception) {
                Log.e("ChatViewModel", "Error deleting chat: ${e.message}", e)
            } finally {
                onComplete()
            }
        }
    }

    fun sendImageUri(context: Context, rawUri: Uri) {
        viewModelScope.launch {
            try {
                _isUploading.value = true
                SoundFXHelper.playSentSound()
                val compressedUri = ImageCompressor.compressImage(context, rawUri)
                val mediaUrl = try {
                    mediaRepository.uploadImage(compressedUri)
                } catch (e: Exception) {
                    e.printStackTrace()
                    ""
                }

                if (mediaUrl.isEmpty() || mediaUrl.startsWith("file://")) {
                    return@launch
                }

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
                _replyingMessage.value = null
            } finally {
                _isUploading.value = false
            }
        }
    }

    fun sendAudioFile(audioFile: File) {
        viewModelScope.launch {
            _isUploading.value = true
            SoundFXHelper.playSentSound()
            val mediaUrl = try {
                mediaRepository.uploadAudio(audioFile)
            } catch (e: Exception) {
                e.printStackTrace()
                audioFile.absolutePath
            }

            val currentReply = _replyingMessage.value

            val message = ChatMessage(
                senderId = currentUserId,
                senderName = currentUserName,
                senderAvatarUrl = currentUserAvatarUrl,
                text = "🎙 የድምጽ መልእክት",
                mediaUrl = mediaUrl,
                messageType = MessageType.AUDIO,
                timestamp = System.currentTimeMillis(),
                replyToMessageId = currentReply?.id,
                replyToSenderName = currentReply?.senderName,
                replyToText = currentReply?.text
            )
            repository.sendMessage(currentChatRoomId, message)
            _replyingMessage.value = null
            _isUploading.value = false
        }
    }
}
