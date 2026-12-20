package com.example.myrealtimechatapp.data

import com.example.myrealtimechatapp.MyApplication
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.model.MessageType
import com.example.myrealtimechatapp.util.CryptoHelper
import com.example.myrealtimechatapp.util.LocalStorageHelper
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

interface ChatRepository {
    fun getMessagesFlow(chatRoomId: String): Flow<List<ChatMessage>>
    suspend fun sendMessage(chatRoomId: String, message: ChatMessage)
    suspend fun deleteMessage(chatRoomId: String, messageId: String)
    suspend fun editMessage(chatRoomId: String, messageId: String, newText: String)
    suspend fun markMessagesAsRead(chatRoomId: String, currentUserId: String)
    suspend fun setTypingStatus(chatRoomId: String, userId: String, isTyping: Boolean)
    fun getTypingStatusFlow(chatRoomId: String, otherUserId: String): Flow<Boolean>
    suspend fun setReaction(chatRoomId: String, messageId: String, emoji: String?, userId: String)
}

class ChatRepositoryImpl : ChatRepository {

    private val scope = CoroutineScope(Dispatchers.IO)
    private val localStorageHelper by lazy { LocalStorageHelper(MyApplication.appContext) }

    private val isFirebaseAvailable: Boolean by lazy {
        try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() &&
                    FirebaseFirestore.getInstance() != null
        } catch (e: Exception) {
            false
        }
    }

    private val roomMessagesMap = mutableMapOf<String, MutableStateFlow<List<ChatMessage>>>()
    private val roomListeningSet = mutableSetOf<String>()
    private val mockTypingMap = mutableMapOf<String, MutableStateFlow<Boolean>>()

    private fun getOrCreateRoomFlow(chatRoomId: String): MutableStateFlow<List<ChatMessage>> {
        return roomMessagesMap.getOrPut(chatRoomId) {
            val localCached = localStorageHelper.getMessages(chatRoomId)
            val initial = if (localCached.isNotEmpty()) {
                localCached
            } else {
                listOf(
                    ChatMessage(
                        id = "welcome_msg",
                        senderId = "system_bot",
                        senderName = "🤖 Habesha Chat Bot",
                        text = "🔒 End-to-End Encrypted\nMessages in this chat are secured with AES-256 encryption.",
                        messageType = MessageType.TEXT,
                        timestamp = System.currentTimeMillis() - 600000,
                        isRead = true
                    )
                )
            }
            MutableStateFlow(initial)
        }
    }

    private fun startFirestoreListenerIfNeeded(chatRoomId: String) {
        if (!isFirebaseAvailable || roomListeningSet.contains(chatRoomId)) return
        roomListeningSet.add(chatRoomId)

        try {
            val firestore = FirebaseFirestore.getInstance()
            firestore.collection("chat_rooms")
                .document(chatRoomId)
                .collection("messages")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener

                    val remoteMessages = snapshot.documents.mapNotNull { doc ->
                        val id = doc.id
                        val senderId = doc.getString("senderId") ?: ""
                        val senderName = doc.getString("senderName") ?: ""
                        val senderAvatarUrl = doc.getString("senderAvatarUrl")
                        val encryptedText = doc.getString("text") ?: ""
                        val decryptedText = CryptoHelper.decrypt(encryptedText, chatRoomId)
                        val mediaUrl = doc.getString("mediaUrl")
                        val typeStr = doc.getString("messageType") ?: MessageType.TEXT.name
                        val messageType = try {
                            MessageType.valueOf(typeStr)
                        } catch (e: Exception) {
                            MessageType.TEXT
                        }
                        val timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                        val isRead = doc.getBoolean("isRead") ?: false
                        val isEdited = doc.getBoolean("isEdited") ?: false
                        val isDeleted = doc.getBoolean("isDeleted") ?: false
                        val replyToMessageId = doc.getString("replyToMessageId")
                        val replyToSenderName = doc.getString("replyToSenderName")
                        val encryptedReplyText = doc.getString("replyToText")
                        val decryptedReplyText = encryptedReplyText?.let { CryptoHelper.decrypt(it, chatRoomId) }
                        @Suppress("UNCHECKED_CAST")
                        val reactions = doc.get("reactions") as? Map<String, String> ?: emptyMap()

                        ChatMessage(
                            id = id,
                            senderId = senderId,
                            senderName = senderName,
                            senderAvatarUrl = senderAvatarUrl,
                            text = decryptedText,
                            mediaUrl = mediaUrl,
                            messageType = messageType,
                            timestamp = timestamp,
                            isRead = isRead,
                            isEdited = isEdited,
                            isDeleted = isDeleted,
                            replyToMessageId = replyToMessageId,
                            replyToSenderName = replyToSenderName,
                            replyToText = decryptedReplyText,
                            reactions = reactions
                        )
                    }.sortedBy { it.timestamp }

                    val flow = getOrCreateRoomFlow(chatRoomId)
                    val merged = (remoteMessages + flow.value)
                        .distinctBy { it.id }
                        .sortedBy { it.timestamp }

                    flow.value = merged
                    localStorageHelper.saveMessages(chatRoomId, merged)
                }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun getMessagesFlow(chatRoomId: String): Flow<List<ChatMessage>> {
        startFirestoreListenerIfNeeded(chatRoomId)
        return getOrCreateRoomFlow(chatRoomId).asStateFlow()
    }

    override suspend fun sendMessage(chatRoomId: String, message: ChatMessage) {
        val msgId = if (message.id.isEmpty()) UUID.randomUUID().toString() else message.id
        val newMsg = message.copy(id = msgId)

        // Instantly update local state & save to disk
        val flow = getOrCreateRoomFlow(chatRoomId)
        val updated = (flow.value + newMsg).distinctBy { it.id }.sortedBy { it.timestamp }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)

        if (!isFirebaseAvailable) return

        scope.launch {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val encryptedText = CryptoHelper.encrypt(newMsg.text, chatRoomId)
                val encryptedReplyText = newMsg.replyToText?.let { CryptoHelper.encrypt(it, chatRoomId) }

                val data = hashMapOf(
                    "senderId" to newMsg.senderId,
                    "senderName" to newMsg.senderName,
                    "senderAvatarUrl" to newMsg.senderAvatarUrl,
                    "text" to encryptedText,
                    "mediaUrl" to newMsg.mediaUrl,
                    "messageType" to newMsg.messageType.name,
                    "timestamp" to newMsg.timestamp,
                    "isRead" to false,
                    "isEdited" to false,
                    "isDeleted" to false,
                    "replyToMessageId" to newMsg.replyToMessageId,
                    "replyToSenderName" to newMsg.replyToSenderName,
                    "replyToText" to encryptedReplyText
                )
                firestore.collection("chat_rooms")
                    .document(chatRoomId)
                    .collection("messages")
                    .document(msgId)
                    .set(data)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override suspend fun deleteMessage(chatRoomId: String, messageId: String) {
        val flow = getOrCreateRoomFlow(chatRoomId)
        val updated = flow.value.map { msg ->
            if (msg.id == messageId) msg.copy(isDeleted = true, text = "ይህ መልእክት ተሰርዟል") else msg
        }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)

        if (!isFirebaseAvailable) return

        scope.launch {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val encryptedDeletedText = CryptoHelper.encrypt("ይህ መልእክት ተሰርዟል", chatRoomId)
                firestore.collection("chat_rooms")
                    .document(chatRoomId)
                    .collection("messages")
                    .document(messageId)
                    .update(
                        mapOf(
                            "isDeleted" to true,
                            "text" to encryptedDeletedText
                        )
                    )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override suspend fun editMessage(chatRoomId: String, messageId: String, newText: String) {
        val flow = getOrCreateRoomFlow(chatRoomId)
        val updated = flow.value.map { msg ->
            if (msg.id == messageId) msg.copy(text = newText, isEdited = true) else msg
        }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)

        if (!isFirebaseAvailable) return

        scope.launch {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val encryptedText = CryptoHelper.encrypt(newText, chatRoomId)
                firestore.collection("chat_rooms")
                    .document(chatRoomId)
                    .collection("messages")
                    .document(messageId)
                    .update(
                        mapOf(
                            "text" to encryptedText,
                            "isEdited" to true
                        )
                    )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override suspend fun markMessagesAsRead(chatRoomId: String, currentUserId: String) {
        val flow = getOrCreateRoomFlow(chatRoomId)
        val updated = flow.value.map { msg ->
            if (msg.senderId != currentUserId) msg.copy(isRead = true) else msg
        }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)

        if (!isFirebaseAvailable) return

        scope.launch(Dispatchers.IO) {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val messagesRef = firestore.collection("chat_rooms")
                    .document(chatRoomId)
                    .collection("messages")

                messagesRef.get().addOnSuccessListener { snapshot ->
                    if (snapshot != null) {
                        for (doc in snapshot.documents) {
                            val senderId = doc.getString("senderId") ?: ""
                            val isRead = doc.getBoolean("isRead") ?: false
                            if (senderId.isNotEmpty() && senderId != currentUserId && !isRead) {
                                doc.reference.update("isRead", true)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override suspend fun setTypingStatus(chatRoomId: String, userId: String, isTyping: Boolean) {
        if (chatRoomId.isEmpty() || userId.isEmpty()) return
        val flow = mockTypingMap.getOrPut("${chatRoomId}_$userId") { MutableStateFlow(false) }
        flow.value = isTyping

        if (!isFirebaseAvailable) return

        scope.launch(Dispatchers.IO) {
            try {
                val firestore = FirebaseFirestore.getInstance()
                firestore.collection("chat_rooms")
                    .document(chatRoomId)
                    .collection("typing")
                    .document(userId)
                    .set(mapOf("isTyping" to isTyping))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun getTypingStatusFlow(chatRoomId: String, otherUserId: String): Flow<Boolean> {
        if (chatRoomId.isEmpty() || otherUserId.isEmpty()) {
            return flowOf(false)
        }

        if (!isFirebaseAvailable) {
            val flow = mockTypingMap.getOrPut("${chatRoomId}_$otherUserId") { MutableStateFlow(false) }
            return flow.asStateFlow()
        }

        return callbackFlow {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val subscription = firestore.collection("chat_rooms")
                    .document(chatRoomId)
                    .collection("typing")
                    .document(otherUserId)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            trySend(false)
                            return@addSnapshotListener
                        }
                        val isTyping = snapshot?.getBoolean("isTyping") ?: false
                        trySend(isTyping)
                    }

                awaitClose { subscription.remove() }
            } catch (e: Exception) {
                e.printStackTrace()
                trySend(false)
                awaitClose { }
            }
        }
    }

    override suspend fun setReaction(chatRoomId: String, messageId: String, emoji: String?, userId: String) {
        if (!isFirebaseAvailable || chatRoomId.isEmpty() || messageId.isEmpty() || userId.isEmpty()) return
        try {
            val firestore = FirebaseFirestore.getInstance()
            val msgRef = firestore.collection("chat_rooms")
                .document(chatRoomId)
                .collection("messages")
                .document(messageId)

            if (emoji.isNullOrEmpty()) {
                msgRef.update("reactions.$userId", FieldValue.delete()).await()
            } else {
                msgRef.update("reactions.$userId", emoji).await()
            }
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error setting reaction for message $messageId: ${e.message}", e)
            throw e
        }
    }
}
