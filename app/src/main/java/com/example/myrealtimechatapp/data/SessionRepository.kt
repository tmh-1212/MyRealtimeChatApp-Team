package com.example.myrealtimechatapp.data

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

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
                    Log.e("SessionRepository", "Could not load device sessions.", error)
                    close(error)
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
        require(session.userId.isNotBlank() && session.sessionId.isNotBlank()) {
            "A signed-in user and session ID are required."
        }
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
        require(userId.isNotBlank() && sessionId.isNotBlank()) {
            "A user and session ID are required."
        }
        FirebaseFirestore.getInstance()
            .collection("devices").document(userId)
            .collection("sessions").document(sessionId)
            .delete()
            .await()
    }

    companion object {
        fun currentSessionId(context: Context): String {
            val preferences = context.getSharedPreferences("device_session", Context.MODE_PRIVATE)
            preferences.getString("session_id", null)?.let { return it }
            val id = UUID.randomUUID().toString()
            check(preferences.edit().putString("session_id", id).commit()) {
                "Could not persist this device session ID."
            }
            return id
        }

        fun currentDeviceName(): String =
            listOf(Build.MANUFACTURER, Build.MODEL)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" ")
                .ifBlank { "Android device" }
    }
}
