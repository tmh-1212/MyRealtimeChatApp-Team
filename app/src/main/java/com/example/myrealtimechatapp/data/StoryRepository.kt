package com.example.myrealtimechatapp.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class Story(
    val id: String = "",
    val ownerId: String = "",
    val mediaUrl: String = "",
    val mediaType: String = "IMAGE",
    val caption: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = createdAt + 86_400_000,
    val audience: String = "EVERYONE"
)

interface StoryRepository {
    fun getStories(userIds: List<String>): Flow<List<Story>>
    suspend fun publishStory(story: Story)
    suspend fun recordStoryView(ownerId: String, storyId: String, viewerId: String)
}

class StoryRepositoryImpl : StoryRepository {
    override fun getStories(userIds: List<String>): Flow<List<Story>> = callbackFlow {
        if (userIds.isEmpty()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val subscription = FirebaseFirestore.getInstance()
            .collection("stories")
            .whereIn("ownerId", userIds.take(10))
            .whereGreaterThan("expiresAt", System.currentTimeMillis())
            .orderBy("expiresAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val stories = snapshot?.documents?.mapNotNull { doc ->
                    Story(
                        id = doc.id,
                        ownerId = doc.getString("ownerId") ?: "",
                        mediaUrl = doc.getString("mediaUrl") ?: "",
                        mediaType = doc.getString("mediaType") ?: "IMAGE",
                        caption = doc.getString("caption") ?: "",
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                        expiresAt = doc.getLong("expiresAt") ?: 0,
                        audience = doc.getString("audience") ?: "EVERYONE"
                    )
                } ?: emptyList()
                trySend(stories)
            }
        awaitClose { subscription.remove() }
    }

    override suspend fun publishStory(story: Story) {
        FirebaseFirestore.getInstance()
            .collection("stories").document(story.id.ifEmpty { java.util.UUID.randomUUID().toString() })
            .set(mapOf(
                "ownerId" to story.ownerId,
                "mediaUrl" to story.mediaUrl,
                "mediaType" to story.mediaType,
                "caption" to story.caption,
                "createdAt" to story.createdAt,
                "expiresAt" to story.expiresAt,
                "audience" to story.audience
            ))
            .await()
    }

    override suspend fun recordStoryView(ownerId: String, storyId: String, viewerId: String) {
        FirebaseFirestore.getInstance()
            .collection("stories").document(storyId)
            .collection("views").document(viewerId)
            .set(mapOf("viewedAt" to System.currentTimeMillis()))
            .await()
    }
}
