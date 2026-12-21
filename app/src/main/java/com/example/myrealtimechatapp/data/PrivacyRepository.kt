package com.example.myrealtimechatapp.data

import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

interface PrivacyRepository {
    suspend fun blockUser(blockerId: String, blockedId: String)
    suspend fun unblockUser(blockerId: String, blockedId: String)
    suspend fun reportUser(reporterId: String, targetId: String, reason: String)
    suspend fun updatePrivacy(userId: String, privacy: Map<String, Any>)
    suspend fun deleteAccountData(userId: String)
}

class PrivacyRepositoryImpl : PrivacyRepository {
    private val firestoreAvailable: Boolean
        get() = try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty()
        } catch (_: Exception) {
            false
        }

    override suspend fun blockUser(blockerId: String, blockedId: String) {
        if (!firestoreAvailable) return
        FirebaseFirestore.getInstance()
            .collection("blocks").document(blockerId).collection("users").document(blockedId)
            .set(mapOf("blockedAt" to System.currentTimeMillis()), SetOptions.merge())
            .await()
    }

    override suspend fun unblockUser(blockerId: String, blockedId: String) {
        if (!firestoreAvailable) return
        FirebaseFirestore.getInstance()
            .collection("blocks").document(blockerId).collection("users").document(blockedId)
            .delete()
            .await()
    }

    override suspend fun reportUser(reporterId: String, targetId: String, reason: String) {
        if (!firestoreAvailable) return
        FirebaseFirestore.getInstance().collection("reports").add(
            mapOf(
                "reporterId" to reporterId,
                "targetId" to targetId,
                "reason" to reason.trim().take(500),
                "createdAt" to System.currentTimeMillis(),
                "status" to "open"
            )
        ).await()
    }

    override suspend fun updatePrivacy(userId: String, privacy: Map<String, Any>) {
        if (!firestoreAvailable) return
        FirebaseFirestore.getInstance().collection("privacy").document(userId)
            .set(privacy + ("updatedAt" to System.currentTimeMillis()), SetOptions.merge())
            .await()
    }

    override suspend fun deleteAccountData(userId: String) {
        if (!firestoreAvailable) return
        val db = FirebaseFirestore.getInstance()
        db.collection("users").document(userId).delete().await()
        db.collection("privacy").document(userId).delete().await()
        db.collection("user_chats").document(userId).delete().await()
    }
}
