package com.example.myrealtimechatapp.data

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class PublicChannel(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val description: String = "",
    val createdAt: Long = 0L
)

data class ChannelPost(
    val id: String = "",
    val authorId: String = "",
    val text: String = "",
    val createdAt: Long = 0L
)

interface ChannelRepository {
    fun getPublicChannels(): Flow<List<PublicChannel>>
    fun getPosts(channelId: String): Flow<List<ChannelPost>>
    fun getSubscriptionFlow(channelId: String, userId: String): Flow<Boolean>
    suspend fun createChannel(ownerId: String, name: String, description: String): String
    suspend fun createPost(channelId: String, authorId: String, text: String)
    suspend fun subscribe(channelId: String, userId: String)
    suspend fun unsubscribe(channelId: String, userId: String)
    suspend fun incrementView(channelId: String, postId: String, userId: String)
}

class ChannelRepositoryImpl(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) : ChannelRepository {
    override fun getPublicChannels(): Flow<List<PublicChannel>> = callbackFlow {
        val subscription = firestore.collection("channels")
            .whereEqualTo("public", true)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("ChannelRepository", "Failed to listen for public channels.", error)
                    close(error)
                    return@addSnapshotListener
                }
                val channels = snapshot?.documents?.mapNotNull { doc ->
                    val ownerId = doc.getString("ownerId") ?: return@mapNotNull null
                    val name = doc.getString("name") ?: return@mapNotNull null
                    PublicChannel(
                        id = doc.id,
                        ownerId = ownerId,
                        name = name,
                        description = doc.getString("description") ?: "",
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.orEmpty()
                trySend(channels)
            }
        awaitClose { subscription.remove() }
    }

    override fun getPosts(channelId: String): Flow<List<ChannelPost>> = callbackFlow {
        val subscription = firestore.collection("channels").document(channelId)
            .collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("ChannelRepository", "Failed to listen for channel posts.", error)
                    close(error)
                    return@addSnapshotListener
                }
                val posts = snapshot?.documents?.mapNotNull { doc ->
                    val authorId = doc.getString("authorId") ?: return@mapNotNull null
                    val text = doc.getString("text") ?: return@mapNotNull null
                    ChannelPost(
                        id = doc.id,
                        authorId = authorId,
                        text = text,
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.orEmpty()
                trySend(posts)
            }
        awaitClose { subscription.remove() }
    }

    override fun getSubscriptionFlow(channelId: String, userId: String): Flow<Boolean> = callbackFlow {
        val subscription = firestore.collection("channels").document(channelId)
            .collection("subscribers")
            .document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("ChannelRepository", "Failed to listen for channel subscription.", error)
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.exists() == true)
            }
        awaitClose { subscription.remove() }
    }

    override suspend fun createChannel(ownerId: String, name: String, description: String): String {
        require(ownerId.isNotBlank()) { "A channel owner is required." }
        require(name.trim().length in 2..80) { "Channel name must be between 2 and 80 characters." }
        require(description.trim().length <= 500) { "Channel description must be 500 characters or fewer." }

        val channelId = UUID.randomUUID().toString()
        firestore.collection("channels").document(channelId).set(
            mapOf(
                "ownerId" to ownerId,
                "name" to name.trim(),
                "description" to description.trim(),
                "public" to true,
                "createdAt" to System.currentTimeMillis()
            )
        ).await()
        return channelId
    }

    override suspend fun createPost(channelId: String, authorId: String, text: String) {
        val cleanText = text.trim()
        require(channelId.isNotBlank()) { "A channel is required." }
        require(authorId.isNotBlank()) { "A post author is required." }
        require(cleanText.isNotEmpty() && cleanText.length <= 4_000) {
            "Channel posts must contain between 1 and 4,000 characters."
        }

        firestore.collection("channels").document(channelId).collection("posts")
            .document(UUID.randomUUID().toString())
            .set(
                mapOf(
                    "authorId" to authorId,
                    "text" to cleanText,
                    "createdAt" to System.currentTimeMillis()
                )
            )
            .await()
    }

    override suspend fun subscribe(channelId: String, userId: String) {
        require(channelId.isNotBlank() && userId.isNotBlank()) { "Channel and user are required." }
        val subscriber = firestore.collection("channels").document(channelId)
            .collection("subscribers").document(userId)
        firestore.runTransaction { transaction ->
            if (!transaction.get(subscriber).exists()) {
                transaction.set(subscriber, mapOf("joinedAt" to System.currentTimeMillis()))
            }
        }.await()
    }

    override suspend fun unsubscribe(channelId: String, userId: String) {
        require(channelId.isNotBlank() && userId.isNotBlank()) { "Channel and user are required." }
        val subscriber = firestore.collection("channels").document(channelId)
            .collection("subscribers").document(userId)
        firestore.runTransaction { transaction ->
            if (transaction.get(subscriber).exists()) transaction.delete(subscriber)
        }.await()
    }

    override suspend fun incrementView(channelId: String, postId: String, userId: String) {
        require(channelId.isNotBlank() && postId.isNotBlank() && userId.isNotBlank()) {
            "Channel, post, and viewer are required."
        }
        val view = firestore.collection("channels").document(channelId)
            .collection("posts").document(postId)
            .collection("views").document(userId)
        firestore.runTransaction { transaction ->
            if (!transaction.get(view).exists()) {
                transaction.set(view, mapOf("viewedAt" to System.currentTimeMillis()))
            }
        }.await()
    }
}
