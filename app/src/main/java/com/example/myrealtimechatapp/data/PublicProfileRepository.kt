package com.example.myrealtimechatapp.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

data class PublicProfile(
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarUrl: String? = null,
    val publicProfile: Boolean = false
)

interface PublicProfileRepository {
    suspend fun savePublicProfile(profile: PublicProfile)
    suspend fun findPublicProfile(username: String): PublicProfile?
}

class PublicProfileRepositoryImpl : PublicProfileRepository {
    override suspend fun savePublicProfile(profile: PublicProfile) {
        FirebaseFirestore.getInstance()
            .collection("public_profiles").document(profile.userId)
            .set(profile, SetOptions.merge())
            .await()
    }

    override suspend fun findPublicProfile(username: String): PublicProfile? {
        val clean = username.removePrefix("@").trim().lowercase()
        val snapshot = FirebaseFirestore.getInstance()
            .collection("public_profiles")
            .whereEqualTo("publicProfile", true)
            .get()
            .await()
        val doc = snapshot.documents.firstOrNull {
            (it.getString("username") ?: "").removePrefix("@").trim().equals(clean, ignoreCase = true)
        } ?: return null
        return PublicProfile(
            userId = doc.id,
            username = doc.getString("username") ?: "",
            displayName = doc.getString("displayName") ?: "",
            bio = doc.getString("bio") ?: "",
            avatarUrl = doc.getString("avatarUrl"),
            publicProfile = doc.getBoolean("publicProfile") ?: false
        )
    }
}
