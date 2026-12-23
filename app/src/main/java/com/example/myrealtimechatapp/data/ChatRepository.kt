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
import java.util.concurrent.ConcurrentHashMap

interface ChatRepository {
    fun getMessagesFlow(chatRoomId: String): Flow<List<ChatMessage>>
    suspend fun sendMessage(chatRoomId: String, message: ChatMessage)
    suspend fun deleteMessage(chatRoomId: String, messageId: String)
    suspend fun editMessage(chatRoomId: String, messageId: String, newText: String)
    suspend fun markMessagesAsRead(chatRoomId: String, currentUserId: String)
    suspend fun setTypingStatus(chatRoomId: String, userId: String, isTyping: Boolean)
    fun getTypingStatusFlow(chatRoomId: String, otherUserId: String): Flow<Boolean>
    suspend fun setReaction(chatRoomId: String, messageId: String, emoji: String?, userId: String)
    suspend fun clearChatHistory(chatRoomId: String, deleteSentForEveryone: Boolean = false, currentUserId: String = "")
    suspend fun deleteSentMessagesInRoom(chatRoomId: String, senderId: String, textOnly: Boolean = true)
    suspend fun deleteSentTextHistory(currentUserId: String)
    suspend fun clearAllChatHistory()
    fun restoreRoomMessages(chatRoomId: String, messages: List<ChatMessage>)
}

class ChatRepositoryImpl : ChatRepository {

    companion object {
        private const val DELETED_MESSAGE_PLACEHOLDER = "ይህ መልእክት ተሰርዟል"
        private val roomMessagesMap = ConcurrentHashMap<String, MutableStateFlow<List<ChatMessage>>>()
        private val roomListeningSet = ConcurrentHashMap.newKeySet<String>()
        private val mockTypingMap = ConcurrentHashMap<String, MutableStateFlow<Boolean>>()
    }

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

    private fun getOrCreateRoomFlow(chatRoomId: String): MutableStateFlow<List<ChatMessage>> {
        return roomMessagesMap.getOrPut(chatRoomId) {
            val clearedAt = localStorageHelper.getChatClearedAt(chatRoomId)
            val localCached = localStorageHelper.getMessages(chatRoomId)
                .filter { (it.id == "welcome_msg" && clearedAt == 0L) || it.timestamp > clearedAt }
            val initial = if (localCached.isNotEmpty()) {
                localCached
            } else if (clearedAt == 0L) {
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
            } else {
                emptyList()
            }
            MutableStateFlow(initial)
        }
    }

    private fun startFirestoreListenerIfNeeded(chatRoomId: String) {
        if (!isFirebaseAvailable || !roomListeningSet.add(chatRoomId)) return

        try {
            val firestore = FirebaseFirestore.getInstance()
            firestore.collection("chat_rooms")
                .document(chatRoomId)
                .collection("messages")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener

                    val clearedAt = localStorageHelper.getChatClearedAt(chatRoomId)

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
                        val timestamp = doc.getLong("timestamp")
                            ?: if (clearedAt == 0L) System.currentTimeMillis() else 0L
                        val isRead = doc.getBoolean("isRead") ?: false
                        val isEdited = doc.getBoolean("isEdited") ?: false
                        val isForwarded = doc.getBoolean("isForwarded") ?: false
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
                            isForwarded = isForwarded,
                            isDeleted = isDeleted,
                            replyToMessageId = replyToMessageId,
                            replyToSenderName = replyToSenderName,
                            replyToText = decryptedReplyText,
                            reactions = reactions
                        )
                    }.filter { it.timestamp > clearedAt }
                        .sortedBy { it.timestamp }

                    val flow = getOrCreateRoomFlow(chatRoomId)
                    val localDeletedIds = flow.value.filter { it.isDeleted }.map { it.id }.toSet()
                    val validLocalMessages = flow.value.filter {
                        (it.id == "welcome_msg" && clearedAt == 0L) || it.timestamp > clearedAt
                    }

                    val merged = (remoteMessages + validLocalMessages)
                        .distinctBy { it.id }
                        .map { msg ->
                            if (localDeletedIds.contains(msg.id) && !msg.isDeleted) {
                                msg.copy(isDeleted = true, text = DELETED_MESSAGE_PLACEHOLDER)
                            } else {
                                msg
                            }
                        }
                        .sortedBy { it.timestamp }

                    flow.value = merged
                    localStorageHelper.saveMessages(chatRoomId, merged)
                }
        } catch (e: Exception) {
            roomListeningSet.remove(chatRoomId)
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
                    "isEdited" to newMsg.isEdited,
                    "isForwarded" to newMsg.isForwarded,
                    "isDeleted" to newMsg.isDeleted,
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
            if (msg.id == messageId) msg.copy(isDeleted = true, text = DELETED_MESSAGE_PLACEHOLDER) else msg
        }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)

        if (!isFirebaseAvailable || messageId == "welcome_msg") return

        scope.launch {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val encryptedDeletedText = CryptoHelper.encrypt(DELETED_MESSAGE_PLACEHOLDER, chatRoomId)
                firestore.collection("chat_rooms")
                    .document(chatRoomId)
                    .collection("messages")
                    .document(messageId)
                    .update(
                        mapOf(
                            "isDeleted" to true,
                            "text" to encryptedDeletedText
                        )
                    ).await()
            } catch (e: Exception) {
                Log.e("ChatRepository", "Error deleting message $messageId in $chatRoomId: ${e.message}", e)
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

    override suspend fun clearChatHistory(
        chatRoomId: String,
        deleteSentForEveryone: Boolean,
        currentUserId: String
    ) {
        if (chatRoomId.isEmpty()) return

        if (deleteSentForEveryone && currentUserId.isNotEmpty() && isFirebaseAvailable) {
            softDeleteUserMessagesInFirestore(chatRoomId, currentUserId, textOnly = false)
        }

        localStorageHelper.clearMessages(chatRoomId)
        roomMessagesMap[chatRoomId]?.value = emptyList()
    }

    override suspend fun deleteSentMessagesInRoom(
        chatRoomId: String,
        senderId: String,
        textOnly: Boolean
    ) {
        if (chatRoomId.isEmpty() || senderId.isEmpty()) return

        val updatedLocal = localStorageHelper.deleteSentMessagesInLocalCache(
            chatRoomId = chatRoomId,
            senderId = senderId,
            deletedPlaceholder = DELETED_MESSAGE_PLACEHOLDER,
            textOnly = textOnly
        )

        val flow = roomMessagesMap[chatRoomId]
        if (flow != null) {
            flow.value = flow.value.map { msg ->
                val matchesType = !textOnly || msg.messageType == MessageType.TEXT
                if (msg.senderId == senderId && matchesType && !msg.isDeleted) {
                    msg.copy(isDeleted = true, text = DELETED_MESSAGE_PLACEHOLDER)
                } else {
                    msg
                }
            }
            if (updatedLocal.isEmpty() && flow.value.isNotEmpty()) {
                localStorageHelper.saveMessages(chatRoomId, flow.value)
            }
        }

        if (isFirebaseAvailable) {
            softDeleteUserMessagesInFirestore(chatRoomId, senderId, textOnly = textOnly)
        }
    }

    override suspend fun deleteSentTextHistory(currentUserId: String) {
        if (currentUserId.isEmpty()) return

        val roomIds = mutableSetOf<String>()
        roomIds.addAll(localStorageHelper.getAllCachedChatRoomIds())
        roomIds.addAll(roomMessagesMap.keys)
        roomIds.add("global_public_room")

        if (isFirebaseAvailable) {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val activeChatsSnapshot = firestore.collection("user_chats")
                    .document(currentUserId)
                    .collection("active_chats")
                    .get()
                    .await()
                for (doc in activeChatsSnapshot.documents) {
                    val otherId = doc.id
                    if (otherId.isNotEmpty()) {
                        val roomId = if (currentUserId < otherId) "${currentUserId}_$otherId" else "${otherId}_$currentUserId"
                        roomIds.add(roomId)
                    }
                }
            } catch (e: Exception) {
                Log.e("ChatRepository", "Failed to fetch active_chats for sent text cleanup: ${e.message}", e)
            }

            try {
                val firestore = FirebaseFirestore.getInstance()
                val groupsSnapshot = firestore.collection("groups")
                    .whereArrayContains("memberIds", currentUserId)
                    .get()
                    .await()
                for (doc in groupsSnapshot.documents) {
                    roomIds.add("group_${doc.id}")
                }
            } catch (e: Exception) {
                Log.e("ChatRepository", "Failed to fetch groups for sent text cleanup: ${e.message}", e)
            }
        }

        for (roomId in roomIds) {
            deleteSentMessagesInRoom(roomId, currentUserId, textOnly = true)
        }
    }

    override suspend fun clearAllChatHistory() {
        localStorageHelper.clearAllChatHistory()
        roomMessagesMap.values.forEach { flow ->
            flow.value = emptyList()
        }
    }

    override fun restoreRoomMessages(chatRoomId: String, messages: List<ChatMessage>) {
        if (chatRoomId.isEmpty()) return
        val sorted = messages.sortedBy { it.timestamp }
        localStorageHelper.resetChatClearedAt(chatRoomId)
        localStorageHelper.saveMessages(chatRoomId, sorted)
        roomMessagesMap[chatRoomId]?.value = sorted
    }

    private suspend fun softDeleteUserMessagesInFirestore(
        chatRoomId: String,
        senderId: String,
        textOnly: Boolean
    ) {
        try {
            val firestore = FirebaseFirestore.getInstance()
            val snapshot = firestore.collection("chat_rooms")
                .document(chatRoomId)
                .collection("messages")
                .whereEqualTo("senderId", senderId)
                .get()
                .await()

            val encryptedDeletedText = CryptoHelper.encrypt(DELETED_MESSAGE_PLACEHOLDER, chatRoomId)
            val docsToUpdate = snapshot.documents.filter { doc ->
                val isDeleted = doc.getBoolean("isDeleted") ?: false
                val msgType = doc.getString("messageType") ?: MessageType.TEXT.name
                !isDeleted && (!textOnly || msgType == MessageType.TEXT.name)
            }

            for (chunk in docsToUpdate.chunked(450)) {
                val batch = firestore.batch()
                for (doc in chunk) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "isDeleted" to true,
                            "text" to encryptedDeletedText
                        )
                    )
                }
                batch.commit().await()
            }
        } catch (e: Exception) {
            Log.e("ChatRepository", "Error soft-deleting sent messages in $chatRoomId: ${e.message}", e)
        }
    }
}
