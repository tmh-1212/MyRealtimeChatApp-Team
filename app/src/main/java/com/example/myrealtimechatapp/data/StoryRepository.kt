package com.example.myrealtimechatapp.data

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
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
        val ownerIds = userIds.filter(String::isNotBlank).distinct()
        if (ownerIds.isEmpty()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }

        val storiesByOwnerChunk = mutableMapOf<Int, List<Story>>()
        val subscriptions = ownerIds.chunked(10).mapIndexed { index, ownerIdChunk ->
            FirebaseFirestore.getInstance()
                .collection("stories")
                .whereIn("ownerId", ownerIdChunk)
                .whereGreaterThan("expiresAt", System.currentTimeMillis())
                .orderBy("expiresAt", Query.Direction.ASCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e("StoryRepository", "Failed to listen for stories.", error)
                        close(error)
                        return@addSnapshotListener
                    }
                    val stories = snapshot?.documents?.mapNotNull { doc ->
                        val ownerId = doc.getString("ownerId") ?: return@mapNotNull null
                        val mediaUrl = doc.getString("mediaUrl") ?: return@mapNotNull null
                        val createdAt = doc.getLong("createdAt") ?: return@mapNotNull null
                        val expiresAt = doc.getLong("expiresAt") ?: return@mapNotNull null
                        if (expiresAt <= System.currentTimeMillis()) return@mapNotNull null
                        Story(
                            id = doc.id,
                            ownerId = ownerId,
                            mediaUrl = mediaUrl,
                            mediaType = doc.getString("mediaType") ?: "IMAGE",
                            caption = doc.getString("caption") ?: "",
                            createdAt = createdAt,
                            expiresAt = expiresAt,
                            audience = doc.getString("audience") ?: "EVERYONE"
                        )
                    } ?: emptyList()
                    storiesByOwnerChunk[index] = stories
                    trySend(storiesByOwnerChunk.values.flatten().sortedBy { it.createdAt })
                }
        }
        awaitClose { subscriptions.forEach { it.remove() } }
    }

    override suspend fun publishStory(story: Story) {
        require(story.ownerId.isNotBlank()) { "A story owner is required." }
        require(story.mediaType == "IMAGE") { "Only image stories are currently supported." }
        require(story.mediaUrl.startsWith("https://")) { "A successfully uploaded story image is required." }
        require(story.caption.length <= 300) { "Story captions must be 300 characters or fewer." }
        require(story.expiresAt > story.createdAt) { "Story expiry must be after its creation time." }
        require(story.expiresAt <= story.createdAt + 86_400_000L) { "Stories can last at most 24 hours." }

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
            .set(mapOf("viewedAt" to System.currentTimeMillis()), SetOptions.merge())
            .await()
    }
}
