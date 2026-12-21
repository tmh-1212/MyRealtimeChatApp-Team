package com.example.myrealtimechatapp.data

import android.util.Log
import com.example.myrealtimechatapp.MyApplication
import com.example.myrealtimechatapp.model.CallSession
import com.example.myrealtimechatapp.model.CallStatus
import com.example.myrealtimechatapp.model.CallType
import com.example.myrealtimechatapp.util.LocalStorageHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

private fun getFingerprint(input: String): String {
    if (input.isEmpty()) return "empty"
    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(input.toByteArray(Charsets.UTF_8))
        hash.take(8).joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        "anon"
    }
}

interface CallRepository {
    suspend fun startCall(call: CallSession): String
    suspend fun updateCallStatus(callId: String, status: CallStatus)
    suspend fun acceptCall(callId: String): Boolean
    suspend fun updateCallStatusByRoom(chatRoomId: String, status: CallStatus)
    fun getIncomingCallsFlow(currentUserId: String, currentEmail: String = "", currentPhone: String = ""): Flow<CallSession?>
    fun getCallSessionFlow(callId: String): Flow<CallSession?>
    fun getCallSessionByRoomFlow(chatRoomId: String): Flow<CallSession?>
}

class CallRepositoryImpl : CallRepository {

    private val localStorageHelper by lazy { LocalStorageHelper(MyApplication.appContext) }

    private val isFirebaseAvailable: Boolean by lazy {
        try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() &&
                    FirebaseFirestore.getInstance() != null
        } catch (e: Exception) {
            false
        }
    }

    private val activeCallsMap = mutableMapOf<String, MutableStateFlow<CallSession?>>()
    private val mockIncomingCall = MutableStateFlow<CallSession?>(null)

    override suspend fun startCall(call: CallSession): String {
        val id = if (call.callId.isEmpty()) UUID.randomUUID().toString() else call.callId
        val session = call.copy(callId = id, status = CallStatus.CALLING)

        val flow = activeCallsMap.getOrPut(id) { MutableStateFlow(session) }
        flow.value = session

        if (!isFirebaseAvailable) return id

        try {
            val firestore = FirebaseFirestore.getInstance()
            val data = hashMapOf(
                "callId" to session.callId,
                "chatRoomId" to session.chatRoomId,
                "callerId" to session.callerId,
                "callerName" to session.callerName,
                "receiverId" to session.receiverId,
                "receiverName" to session.receiverName,
                "callType" to session.callType.name,
                "status" to session.status.name,
                "timestamp" to session.timestamp
            )
            firestore.collection("calls").document(id).set(data, SetOptions.merge()).await()
            Log.d("CallRepositoryDiag", "startCall written to Firestore: callIdHash=${getFingerprint(id)}")
            Log.d("CallRepository", "Successfully started call session in Firestore with callId: $id")
        } catch (e: Exception) {
            Log.e("CallRepository", "Error starting call in Firestore: ${e.message}", e)
            throw e
        }
        return id
    }

    override suspend fun acceptCall(callId: String): Boolean {
        if (callId.isEmpty()) {
            Log.w("CallRepository", "acceptCall called with empty callId")
            return false
        }

        if (!isFirebaseAvailable) {
            activeCallsMap[callId]?.let { flow ->
                flow.value = flow.value?.copy(status = CallStatus.ACCEPTED)
            }
            return true
        }

        return try {
            val firestore = FirebaseFirestore.getInstance()
            val docRef = firestore.collection("calls").document(callId)

            val accepted = firestore.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    return@runTransaction false
                }
                val currentStatus = snapshot.getString("status") ?: ""
                if (currentStatus == CallStatus.CALLING.name) {
                    transaction.update(docRef, "status", CallStatus.ACCEPTED.name)
                    true
                } else {
                    Log.w("CallRepository", "acceptCall rejected transition: current status of $callId is $currentStatus")
                    false
                }
            }.await()

            Log.d("CallRepository", "Atomic acceptCall result for $callId: $accepted")
            accepted
        } catch (e: Exception) {
            Log.e("CallRepository", "Error in atomic acceptCall for $callId: ${e.message}", e)
            false
        }
    }

    override suspend fun updateCallStatus(callId: String, status: CallStatus) {
        if (callId.isEmpty()) {
            Log.w("CallRepository", "updateCallStatus called with empty callId")
            return
        }
        activeCallsMap[callId]?.let { flow ->
            flow.value = flow.value?.copy(status = status)
        }

        if (!isFirebaseAvailable) return

        try {
            val firestore = FirebaseFirestore.getInstance()
            firestore.collection("calls").document(callId).set(
                mapOf("status" to status.name),
                SetOptions.merge()
            ).await()
            Log.d("CallRepository", "Successfully updated call $callId status to ${status.name} in Firestore")
        } catch (e: Exception) {
            Log.e("CallRepository", "Error updating call $callId status to ${status.name}: ${e.message}", e)
            throw e
        }
    }

    override suspend fun updateCallStatusByRoom(chatRoomId: String, status: CallStatus) {
        if (chatRoomId.isEmpty() || !isFirebaseAvailable) return

        try {
            val firestore = FirebaseFirestore.getInstance()
            val snapshot = firestore.collection("calls")
                .whereEqualTo("chatRoomId", chatRoomId)
                .get()
                .await()

            for (doc in snapshot.documents) {
                val currentStatus = doc.getString("status")
                if (currentStatus == CallStatus.CALLING.name || currentStatus == CallStatus.ACCEPTED.name) {
                    doc.reference.set(mapOf("status" to status.name), SetOptions.merge()).await()
                    Log.d("CallRepository", "Updated call doc ${doc.id} in room $chatRoomId to status ${status.name}")
                }
            }
        } catch (e: Exception) {
            Log.e("CallRepository", "Error in updateCallStatusByRoom for room $chatRoomId: ${e.message}", e)
        }
    }

    override fun getIncomingCallsFlow(currentUserId: String, currentEmail: String, currentPhone: String): Flow<CallSession?> {
        if (!isFirebaseAvailable) {
            return mockIncomingCall.asStateFlow()
        }

        val myProfile = localStorageHelper.getProfile(currentUserId)
        val cleanPhone = (if (currentPhone.isNotEmpty()) currentPhone else myProfile?.phoneNumber ?: "").replace("\\s+".toRegex(), "")
        val cleanEmail = (if (currentEmail.isNotEmpty()) currentEmail else myProfile?.email ?: "").lowercase().trim()
        val emailPrefix = cleanEmail.substringBefore("@")
        val cleanUsername = (myProfile?.username ?: "").lowercase().trim().removePrefix("@")

        Log.d("CallRepositoryDiag", "0. getIncomingCallsFlow created for userHash=${getFingerprint(currentUserId)}")

        return callbackFlow {
            var subscription: ListenerRegistration? = null

            try {
                val firestore = FirebaseFirestore.getInstance()
                subscription = firestore.collection("calls")
                    .whereEqualTo("status", CallStatus.CALLING.name)
                .whereEqualTo("receiverId", currentUserId)
                    .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                        Log.d("CallRepositoryDiag", "2. addSnapshotListener callback fired: hasError=${error != null}, hasSnapshot=${snapshot != null}")

                        if (error != null || snapshot == null) {
                            val errClass = error?.javaClass?.simpleName ?: "NoError"
                            val errCode = (error as? FirebaseFirestoreException)?.code?.name ?: "None"
                            Log.e("CallRepositoryDiag", "Snapshot error/null: errClass=$errClass, errCode=$errCode")
                            val res = trySend(null)
                            Log.d("CallRepositoryDiag", "Path1 trySend(null): isSuccess=${res.isSuccess}, isFailure=${res.isFailure}")
                            return@addSnapshotListener
                        }

                        Log.d("CallRepositoryDiag", "3. Snapshot received: docCount=${snapshot.documents.size}, isFromCache=${snapshot.metadata.isFromCache}")
                        val now = System.currentTimeMillis()
                        snapshot.documents.forEach { doc ->
                            val timestamp = doc.getLong("timestamp") ?: return@forEach
                            if (now - timestamp < 45000L) return@forEach

                            firestore.runTransaction { transaction ->
                                val currentCall = transaction.get(doc.reference)
                                if (currentCall.getString("status") == CallStatus.CALLING.name
                                    && currentCall.getString("receiverId") == currentUserId
                                    && (currentCall.getLong("timestamp") ?: Long.MAX_VALUE) <= now - 45000L
                                ) {
                                    transaction.update(doc.reference, "status", CallStatus.MISSED.name)
                                }
                            }.addOnFailureListener { e ->
                                Log.e("CallRepository", "Failed to mark expired call ${doc.id} as missed", e)
                            }
                        }

                        val maxTimestamp = snapshot.documents.maxOfOrNull { it.getLong("timestamp") ?: 0L } ?: 0L

                        // Diagnostic evaluation pre-pass (Exact production expressions, zero side-effects)
                        snapshot.documents.forEach { doc ->
                            val rId = (doc.getString("receiverId") ?: "").lowercase().trim()
                            val cId = (doc.getString("callerId") ?: "").lowercase().trim()
                            val room = (doc.getString("chatRoomId") ?: "").lowercase().trim()
                            val timestamp = doc.getLong("timestamp") ?: 0L
                            val statusStr = doc.getString("status") ?: ""
                            val statusIsCalling = statusStr == CallStatus.CALLING.name

                            val diffMs = now - timestamp
                            val isNewest = (timestamp == maxTimestamp) && (timestamp != 0L)

                            val isRecentCall = diffMs in 0..44999L

                            val isNotMeCalling = cId != currentUserId.lowercase() && 
                                    (cleanEmail.isEmpty() || cId != cleanEmail) && 
                                    (cleanPhone.isEmpty() || cId != cleanPhone) &&
                                    (cleanUsername.isEmpty() || cId != cleanUsername)

                            val isTargetById = rId == currentUserId.lowercase()
                            val isTargetByEmail = cleanEmail.isNotEmpty() && (rId == cleanEmail || rId.contains(emailPrefix))
                            val isTargetByUsername = cleanUsername.isNotEmpty() && (rId.contains(cleanUsername) || rId == cleanUsername)
                            val isTargetByPhone = cleanPhone.isNotEmpty() && (rId == cleanPhone || rId.contains(cleanPhone.removePrefix("+251").removePrefix("0")))
                            val isTargetByRoom = room.contains(currentUserId.lowercase()) || 
                                    (emailPrefix.isNotEmpty() && room.contains(emailPrefix)) ||
                                    (cleanUsername.isNotEmpty() && room.contains(cleanUsername))

                            val passesAll = isRecentCall && isNotMeCalling && (isTargetById || isTargetByEmail || isTargetByUsername || isTargetByPhone || isTargetByRoom)

                            Log.d("CallRepositoryDiag", "DocHash=${getFingerprint(doc.id)}: isNewest=$isNewest, timestamp=$timestamp, now=$now, diffMs=$diffMs, statusIsCalling=$statusIsCalling, recent=$isRecentCall, notMe=$isNotMeCalling, targetId=$isTargetById, targetEmail=$isTargetByEmail, targetUser=$isTargetByUsername, targetPhone=$isTargetByPhone, targetRoom=$isTargetByRoom => passesAll=$passesAll")
                        }

                        val incomingDoc = snapshot.documents.firstOrNull { doc ->
                            val rId = (doc.getString("receiverId") ?: "").lowercase().trim()
                            val cId = (doc.getString("callerId") ?: "").lowercase().trim()
                            val room = (doc.getString("chatRoomId") ?: "").lowercase().trim()
                            val timestamp = doc.getLong("timestamp") ?: 0L

                            val isRecentCall = (now - timestamp) in 0..44999L

                            val isNotMeCalling = cId != currentUserId.lowercase() && 
                                    (cleanEmail.isEmpty() || cId != cleanEmail) && 
                                    (cleanPhone.isEmpty() || cId != cleanPhone) &&
                                    (cleanUsername.isEmpty() || cId != cleanUsername)

                            val isTargetById = rId == currentUserId.lowercase()
                            val isTargetByEmail = cleanEmail.isNotEmpty() && (rId == cleanEmail || rId.contains(emailPrefix))
                            val isTargetByUsername = cleanUsername.isNotEmpty() && (rId.contains(cleanUsername) || rId == cleanUsername)
                            val isTargetByPhone = cleanPhone.isNotEmpty() && (rId == cleanPhone || rId.contains(cleanPhone.removePrefix("+251").removePrefix("0")))
                            val isTargetByRoom = room.contains(currentUserId.lowercase()) || 
                                    (emailPrefix.isNotEmpty() && room.contains(emailPrefix)) ||
                                    (cleanUsername.isNotEmpty() && room.contains(cleanUsername))

                            isRecentCall && isNotMeCalling && (isTargetById || isTargetByEmail || isTargetByUsername || isTargetByPhone || isTargetByRoom)
                        }

                        if (incomingDoc != null) {
                            val callId = incomingDoc.id
                            val callerId = incomingDoc.getString("callerId") ?: ""
                            val callerName = incomingDoc.getString("callerName") ?: ""
                            val rName = incomingDoc.getString("receiverName") ?: ""
                            val typeStr = incomingDoc.getString("callType") ?: CallType.VIDEO.name
                            val callType = try { CallType.valueOf(typeStr) } catch (_: Exception) { CallType.VIDEO }
                            val timestamp = incomingDoc.getLong("timestamp") ?: System.currentTimeMillis()

                            val rawRoom = incomingDoc.getString("chatRoomId") ?: ""
                            val chatRoomId = if (rawRoom.isNotEmpty()) rawRoom else {
                                val ids = listOf(callerId, currentUserId).sorted()
                                "${ids[0]}_${ids[1]}"
                            }

                            val session = CallSession(
                                callId = callId,
                                chatRoomId = chatRoomId,
                                callerId = callerId,
                                callerName = callerName,
                                receiverId = currentUserId,
                                receiverName = rName,
                                callType = callType,
                                status = CallStatus.CALLING,
                                timestamp = timestamp
                            )
                            val sendRes = trySend(session)
                            Log.d("CallRepositoryDiag", "Path2 trySend(session callIdHash=${getFingerprint(callId)}): isSuccess=${sendRes.isSuccess}, isFailure=${sendRes.isFailure}")
                        } else {
                            val sendRes = trySend(null)
                            Log.d("CallRepositoryDiag", "Path3 trySend(null): isSuccess=${sendRes.isSuccess}, isFailure=${sendRes.isFailure}")
                        }
                    }

            Log.d("CallRepositoryDiag", "1. Firestore listener registered for userHash=${getFingerprint(currentUserId)}")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val errClass = e.javaClass.simpleName
            Log.e("CallRepositoryDiag", "Error during registration in getIncomingCallsFlow: errClass=$errClass")
            trySend(null)
        }

        awaitClose {
            subscription?.remove()
            Log.d("CallRepositoryDiag", "awaitClose: Firestore listener removed for userHash=${getFingerprint(currentUserId)}")
        }
    }
}

    override fun getCallSessionByRoomFlow(chatRoomId: String): Flow<CallSession?> {
        if (chatRoomId.isEmpty() || !isFirebaseAvailable) return flowOf(null)

        return callbackFlow {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val subscription = firestore.collection("calls")
                    .whereEqualTo("chatRoomId", chatRoomId)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null) {
                            trySend(null)
                            return@addSnapshotListener
                        }
                        val doc = snapshot.documents.maxByOrNull { it.getLong("timestamp") ?: 0L }
                        if (doc != null) {
                            val statusStr = doc.getString("status") ?: CallStatus.CALLING.name
                            val status = try { CallStatus.valueOf(statusStr) } catch (_: Exception) { CallStatus.CALLING }
                            val session = CallSession(
                                callId = doc.id,
                                chatRoomId = chatRoomId,
                                callerId = doc.getString("callerId") ?: "",
                                callerName = doc.getString("callerName") ?: "",
                                receiverId = doc.getString("receiverId") ?: "",
                                receiverName = doc.getString("receiverName") ?: "",
                                callType = CallType.VIDEO,
                                status = status,
                                timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                            )
                            trySend(session)
                        } else {
                            trySend(null)
                        }
                    }

                awaitClose { subscription.remove() }
            } catch (e: Exception) {
                Log.e("CallRepository", "Error in getCallSessionByRoomFlow: ${e.message}", e)
                trySend(null)
                awaitClose { }
            }
        }
    }

    override fun getCallSessionFlow(callId: String): Flow<CallSession?> {
        if (callId.isEmpty()) return flowOf(null)

        if (!isFirebaseAvailable) {
            return activeCallsMap.getOrPut(callId) { MutableStateFlow(null) }.asStateFlow()
        }

        return callbackFlow {
            val firestore = FirebaseFirestore.getInstance()
            val subscription = firestore.collection("calls")
                .document(callId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e(
                            "CallRepository",
                            "Firestore snapshot listener error for $callId: ${error.message}",
                            error
                        )
                        trySend(null)
                        return@addSnapshotListener
                    }

                    if (snapshot == null || !snapshot.exists()) {
                        trySend(null)
                        return@addSnapshotListener
                    }

                    val cId = snapshot.id
                    val chatRoomId = snapshot.getString("chatRoomId") ?: ""
                    val callerId = snapshot.getString("callerId") ?: ""
                    val callerName = snapshot.getString("callerName") ?: ""
                    val receiverId = snapshot.getString("receiverId") ?: ""
                    val receiverName = snapshot.getString("receiverName") ?: ""
                    val typeStr = snapshot.getString("callType") ?: CallType.VIDEO.name
                    val callType = try { CallType.valueOf(typeStr) } catch (_: Exception) { CallType.VIDEO }
                    val statusStr = snapshot.getString("status") ?: CallStatus.CALLING.name
                    val status = try { CallStatus.valueOf(statusStr) } catch (_: Exception) { CallStatus.CALLING }
                    val timestamp = snapshot.getLong("timestamp") ?: System.currentTimeMillis()

                    val session = CallSession(
                        callId = cId,
                        chatRoomId = chatRoomId,
                        callerId = callerId,
                        callerName = callerName,
                        receiverId = receiverId,
                        receiverName = receiverName,
                        callType = callType,
                        status = status,
                        timestamp = timestamp
                    )
                    trySend(session)
                }

            awaitClose {
                subscription.remove()
            }
        }
    }
}
