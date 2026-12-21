package com.example.myrealtimechatapp.data

import com.example.myrealtimechatapp.MyApplication
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.model.MessageType
import com.example.myrealtimechatapp.model.MessageDeliveryStatus
import com.example.myrealtimechatapp.model.PollData
import com.example.myrealtimechatapp.model.PollOption
import com.example.myrealtimechatapp.util.CryptoHelper
import com.example.myrealtimechatapp.util.LocalStorageHelper
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.Query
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
    suspend fun retryMessage(chatRoomId: String, message: ChatMessage)
    suspend fun loadOlderMessages(chatRoomId: String, beforeTimestamp: Long, limit: Int = 50): List<ChatMessage>
    suspend fun deleteMessage(chatRoomId: String, messageId: String)
    suspend fun editMessage(chatRoomId: String, messageId: String, newText: String)
    suspend fun markMessagesAsRead(chatRoomId: String, currentUserId: String)
    suspend fun setTypingStatus(chatRoomId: String, userId: String, isTyping: Boolean)
    fun getTypingStatusFlow(chatRoomId: String, otherUserId: String): Flow<Boolean>
    suspend fun setReaction(chatRoomId: String, messageId: String, emoji: String?, userId: String)
    suspend fun forwardMessage(chatRoomId: String, sourceMessage: ChatMessage)
    suspend fun setMessagePinned(chatRoomId: String, messageId: String, pinned: Boolean)
    suspend fun scheduleMessage(chatRoomId: String, message: ChatMessage, sendAt: Long)
    suspend fun sendScheduledMessages(chatRoomId: String)
    suspend fun saveDraft(chatRoomId: String, userId: String, text: String)
    fun getDraftFlow(chatRoomId: String, userId: String): Flow<String>
    suspend fun voteInPoll(chatRoomId: String, messageId: String, optionId: String, userId: String)
    suspend fun closePoll(chatRoomId: String, messageId: String)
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
    private val draftMap = mutableMapOf<String, MutableStateFlow<String>>()

    private fun getOrCreateRoomFlow(chatRoomId: String): MutableStateFlow<List<ChatMessage>> {
        return roomMessagesMap.getOrPut(chatRoomId) {
            val localCached = localStorageHelper.getMessages(chatRoomId)
            MutableStateFlow(localCached)
        }
    }

    private fun startFirestoreListenerIfNeeded(chatRoomId: String) {
        if (!isFirebaseAvailable || roomListeningSet.contains(chatRoomId)) return
        roomListeningSet.add(chatRoomId)

        try {
            val firestore = FirebaseFirestore.getInstance()
            firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .build()
            firestore.collection("chat_rooms")
                .document(chatRoomId)
                .collection("messages")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(50)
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
                        @Suppress("UNCHECKED_CAST")
                        val deliveredTo = doc.get("deliveredTo") as? Map<String, Long> ?: emptyMap()
                        @Suppress("UNCHECKED_CAST")
                        val readBy = doc.get("readBy") as? Map<String, Long> ?: emptyMap()
                        val deliveryStatus = try {
                            MessageDeliveryStatus.valueOf(doc.getString("deliveryStatus") ?: "SENT")
                        } catch (_: Exception) {
                            MessageDeliveryStatus.SENT
                        }
                        val forwardedFromName = doc.getString("forwardedFromName")
                        val forwardedFromMessageId = doc.getString("forwardedFromMessageId")
                        val isPinned = doc.getBoolean("isPinned") ?: false
                        val scheduledAt = doc.getLong("scheduledAt")
                        val disappearAfterSeconds = doc.getLong("disappearAfterSeconds")
                        val expiresAt = doc.getLong("expiresAt")
                        val pollData = (doc.get("poll") as? Map<*, *>)?.let { rawPoll ->
                            val rawOptions = rawPoll["options"] as? List<*> ?: emptyList<Any>()
                            val options = rawOptions.mapNotNull { raw ->
                                val option = raw as? Map<*, *> ?: return@mapNotNull null
                                val voterIds = (option["voterIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                                PollOption(
                                    id = option["id"] as? String ?: "",
                                    text = option["text"] as? String ?: "",
                                    voterIds = voterIds
                                )
                            }
                            PollData(
                                question = rawPoll["question"] as? String ?: "",
                                options = options,
                                allowMultipleAnswers = rawPoll["allowMultipleAnswers"] as? Boolean ?: false,
                                closed = rawPoll["closed"] as? Boolean ?: false
                            )
                        }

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
                            reactions = reactions,
                            deliveryStatus = deliveryStatus,
                            deliveredTo = deliveredTo,
                            readBy = readBy,
                            forwardedFromName = forwardedFromName,
                            forwardedFromMessageId = forwardedFromMessageId,
                            isPinned = isPinned,
                            scheduledAt = scheduledAt,
                            disappearAfterSeconds = disappearAfterSeconds,
                            expiresAt = expiresAt,
                            poll = pollData
                        )
                    }.filter { it.expiresAt == null || it.expiresAt > System.currentTimeMillis() }
                        .sortedBy { it.timestamp }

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
        val newMsg = message.copy(
            id = msgId,
            deliveryStatus = MessageDeliveryStatus.SENDING,
            localError = null
        )

        // Instantly update local state & save to disk
        val flow = getOrCreateRoomFlow(chatRoomId)
        val updated = (flow.value + newMsg).distinctBy { it.id }.sortedBy { it.timestamp }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)

        if (!isFirebaseAvailable) {
            updateDeliveryStatus(chatRoomId, msgId, MessageDeliveryStatus.FAILED, "Offline: message waiting to sync")
            return
        }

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
                "replyToText" to encryptedReplyText,
                "deliveryStatus" to "SENT",
                "deliveredTo" to emptyMap<String, Long>(),
                "readBy" to emptyMap<String, Long>(),
                "forwardedFromName" to newMsg.forwardedFromName,
                "forwardedFromMessageId" to newMsg.forwardedFromMessageId,
                "isPinned" to newMsg.isPinned,
                "scheduledAt" to newMsg.scheduledAt,
                "disappearAfterSeconds" to newMsg.disappearAfterSeconds,
                "expiresAt" to (newMsg.disappearAfterSeconds?.let {
                    newMsg.timestamp + it * 1000
                } ?: newMsg.expiresAt),
                "poll" to newMsg.poll?.let { poll ->
                    mapOf(
                        "question" to poll.question,
                        "allowMultipleAnswers" to poll.allowMultipleAnswers,
                        "closed" to poll.closed,
                        "options" to poll.options.map { option ->
                            mapOf(
                                "id" to option.id,
                                "text" to option.text,
                                "voterIds" to option.voterIds
                            )
                        }
                    )
                }
            )
            firestore.collection("chat_rooms")
                .document(chatRoomId)
                .collection("messages")
                .document(msgId)
                .set(data)
                .await()
            updateDeliveryStatus(chatRoomId, msgId, MessageDeliveryStatus.SENT, null)
        } catch (e: Exception) {
            updateDeliveryStatus(chatRoomId, msgId, MessageDeliveryStatus.FAILED, e.message ?: "Send failed")
            throw e
        }
    }

    override suspend fun retryMessage(chatRoomId: String, message: ChatMessage) {
        sendMessage(chatRoomId, message.copy(deliveryStatus = MessageDeliveryStatus.SENDING, localError = null))
    }

    override suspend fun loadOlderMessages(chatRoomId: String, beforeTimestamp: Long, limit: Int): List<ChatMessage> {
        if (!isFirebaseAvailable) return emptyList()
        val snapshot = FirebaseFirestore.getInstance()
            .collection("chat_rooms")
            .document(chatRoomId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .whereLessThan("timestamp", beforeTimestamp)
            .limit(limit.toLong())
            .get()
            .await()

        return snapshot.documents.mapNotNull { doc ->
            val encryptedText = doc.getString("text") ?: ""
            val encryptedReplyText = doc.getString("replyToText")
            ChatMessage(
                id = doc.id,
                senderId = doc.getString("senderId") ?: "",
                senderName = doc.getString("senderName") ?: "",
                senderAvatarUrl = doc.getString("senderAvatarUrl"),
                text = CryptoHelper.decrypt(encryptedText, chatRoomId),
                mediaUrl = doc.getString("mediaUrl"),
                messageType = try {
                    MessageType.valueOf(doc.getString("messageType") ?: MessageType.TEXT.name)
                } catch (_: Exception) {
                    MessageType.TEXT
                },
                timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                isRead = doc.getBoolean("isRead") ?: false,
                isEdited = doc.getBoolean("isEdited") ?: false,
                isDeleted = doc.getBoolean("isDeleted") ?: false,
                replyToMessageId = doc.getString("replyToMessageId"),
                replyToSenderName = doc.getString("replyToSenderName"),
                replyToText = encryptedReplyText?.let { CryptoHelper.decrypt(it, chatRoomId) },
                reactions = @Suppress("UNCHECKED_CAST") (doc.get("reactions") as? Map<String, String> ?: emptyMap())
            )
        }.sortedBy { it.timestamp }
    }

    private fun updateDeliveryStatus(chatRoomId: String, messageId: String, status: MessageDeliveryStatus, error: String?) {
        val flow = getOrCreateRoomFlow(chatRoomId)
        val updated = flow.value.map { message ->
            if (message.id == messageId) message.copy(deliveryStatus = status, localError = error) else message
        }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)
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
            if (msg.senderId != currentUserId) {
                msg.copy(isRead = true, readBy = msg.readBy + (currentUserId to System.currentTimeMillis()))
            } else msg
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
                                doc.reference.update(
                                    mapOf(
                                        "isRead" to true,
                                        "readBy.$currentUserId" to System.currentTimeMillis()
                                    )
                                )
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

    override suspend fun forwardMessage(chatRoomId: String, sourceMessage: ChatMessage) {
        val forwarded = sourceMessage.copy(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            forwardedFromName = sourceMessage.senderName,
            forwardedFromMessageId = sourceMessage.id,
            isRead = false,
            readBy = emptyMap(),
            deliveredTo = emptyMap(),
            deliveryStatus = MessageDeliveryStatus.SENDING
        )
        sendMessage(chatRoomId, forwarded)
    }

    override suspend fun setMessagePinned(chatRoomId: String, messageId: String, pinned: Boolean) {
        val flow = getOrCreateRoomFlow(chatRoomId)
        val updated = flow.value.map { message ->
            if (message.id == messageId) message.copy(isPinned = pinned) else message
        }
        flow.value = updated
        localStorageHelper.saveMessages(chatRoomId, updated)

        if (isFirebaseAvailable) {
            FirebaseFirestore.getInstance()
                .collection("chat_rooms").document(chatRoomId)
                .collection("messages").document(messageId)
                .update("isPinned", pinned)
                .await()
        }
    }

    override suspend fun scheduleMessage(chatRoomId: String, message: ChatMessage, sendAt: Long) {
        val scheduledId = UUID.randomUUID().toString()
        val scheduled = message.copy(
            id = scheduledId,
            scheduledAt = sendAt,
            deliveryStatus = MessageDeliveryStatus.SENDING
        )
        val flow = getOrCreateRoomFlow(chatRoomId)
        flow.value = (flow.value + scheduled).distinctBy { it.id }.sortedBy { it.timestamp }
        localStorageHelper.saveMessages(chatRoomId, flow.value)

        if (isFirebaseAvailable) {
            val data = hashMapOf(
                "id" to scheduledId,
                "chatRoomId" to chatRoomId,
                "senderId" to scheduled.senderId,
                "senderName" to scheduled.senderName,
                "text" to scheduled.text,
                "messageType" to scheduled.messageType.name,
                "timestamp" to scheduled.timestamp,
                "sendAt" to sendAt,
                "mediaUrl" to scheduled.mediaUrl,
                "status" to "SCHEDULED"
            )
            FirebaseFirestore.getInstance()
                .collection("scheduled_messages").document(scheduledId)
                .set(data)
                .await()
        }
    }

    override suspend fun sendScheduledMessages(chatRoomId: String) {
        if (!isFirebaseAvailable) return
        val now = System.currentTimeMillis()
        val snapshot = FirebaseFirestore.getInstance()
            .collection("scheduled_messages")
            .whereEqualTo("chatRoomId", chatRoomId)
            .whereEqualTo("status", "SCHEDULED")
            .whereLessThanOrEqualTo("sendAt", now)
            .get()
            .await()

        for (doc in snapshot.documents) {
            val message = ChatMessage(
                id = doc.id,
                senderId = doc.getString("senderId") ?: "",
                senderName = doc.getString("senderName") ?: "",
                text = doc.getString("text") ?: "",
                mediaUrl = doc.getString("mediaUrl"),
                messageType = try {
                    MessageType.valueOf(doc.getString("messageType") ?: "TEXT")
                } catch (_: Exception) {
                    MessageType.TEXT
                },
                timestamp = now
            )
            sendMessage(chatRoomId, message)
            doc.reference.update(
                mapOf("status" to "SENT", "sentAt" to now)
            ).await()
        }
    }

    override suspend fun saveDraft(chatRoomId: String, userId: String, text: String) {
        localStorageHelper.saveDraft(chatRoomId, userId, text)
        draftMap.getOrPut("${chatRoomId}_$userId") { MutableStateFlow(text) }.value = text

        if (isFirebaseAvailable) {
            FirebaseFirestore.getInstance()
                .collection("drafts").document(userId)
                .collection("rooms").document(chatRoomId)
                .set(mapOf("text" to text, "updatedAt" to System.currentTimeMillis()))
                .await()
        }
    }

    override fun getDraftFlow(chatRoomId: String, userId: String): Flow<String> {
        val key = "${chatRoomId}_$userId"
        val localDraft = localStorageHelper.getDraft(chatRoomId, userId)
        val flow = draftMap.getOrPut(key) { MutableStateFlow(localDraft) }
        return flow.asStateFlow()
    }

    override suspend fun voteInPoll(chatRoomId: String, messageId: String, optionId: String, userId: String) {
        if (!isFirebaseAvailable) return
        val ref = FirebaseFirestore.getInstance()
            .collection("chat_rooms").document(chatRoomId)
            .collection("messages").document(messageId)
        val snapshot = ref.get().await()
        val pollMap = snapshot.get("poll") as? Map<*, *> ?: return
        val closed = pollMap["closed"] as? Boolean ?: false
        if (closed) return

        @Suppress("UNCHECKED_CAST")
        val rawOptions = pollMap["options"] as? List<Map<String, Any?>> ?: return
        val options = rawOptions.map { raw ->
            val voterIds = ((raw["voterIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList())
                .toMutableList()
            val id = raw["id"] as? String ?: ""
            if (id == optionId) {
                voterIds.remove(userId)
                voterIds.add(userId)
            } else {
                voterIds.remove(userId)
            }
            raw + ("voterIds" to voterIds)
        }
        ref.update("poll.options", options).await()
    }

    override suspend fun closePoll(chatRoomId: String, messageId: String) {
        if (!isFirebaseAvailable) return
        FirebaseFirestore.getInstance()
            .collection("chat_rooms").document(chatRoomId)
            .collection("messages").document(messageId)
            .update("poll.closed", true)
            .await()
    }
}
