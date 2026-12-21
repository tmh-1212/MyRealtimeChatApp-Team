package com.example.myrealtimechatapp.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class DeviceSession(
    val sessionId: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = "ANDROID",
    val lastActiveAt: Long = System.currentTimeMillis()
)

interface SessionRepository {
    fun getSessions(userId: String): Flow<List<DeviceSession>>
    suspend fun registerSession(session: DeviceSession)
    suspend fun revokeSession(userId: String, sessionId: String)
}

class SessionRepositoryImpl : SessionRepository {
    override fun getSessions(userId: String): Flow<List<DeviceSession>> = callbackFlow {
        val subscription = FirebaseFirestore.getInstance()
            .collection("devices").document(userId).collection("sessions")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val sessions = snapshot?.documents?.map {
                    DeviceSession(
                        sessionId = it.id,
                        userId = userId,
                        deviceName = it.getString("deviceName") ?: "",
                        platform = it.getString("platform") ?: "ANDROID",
                        lastActiveAt = it.getLong("lastActiveAt") ?: System.currentTimeMillis()
                    )
                } ?: emptyList()
                trySend(sessions)
            }
        awaitClose { subscription.remove() }
    }

    override suspend fun registerSession(session: DeviceSession) {
        FirebaseFirestore.getInstance()
            .collection("devices").document(session.userId)
            .collection("sessions").document(session.sessionId)
            .set(mapOf(
                "userId" to session.userId,
                "deviceName" to session.deviceName,
                "platform" to session.platform,
                "lastActiveAt" to session.lastActiveAt
            ))
            .await()
    }

    override suspend fun revokeSession(userId: String, sessionId: String) {
        FirebaseFirestore.getInstance()
            .collection("devices").document(userId)
            .collection("sessions").document(sessionId)
            .delete()
            .await()
    }
}
