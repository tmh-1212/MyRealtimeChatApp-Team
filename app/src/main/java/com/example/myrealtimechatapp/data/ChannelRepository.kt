package com.example.myrealtimechatapp.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

interface ChannelRepository {
    fun getPublicChannels(): Flow<List<Map<String, Any?>>>
    fun getSubscriberIds(channelId: String): Flow<List<String>>
    suspend fun subscribe(channelId: String, userId: String)
    suspend fun unsubscribe(channelId: String, userId: String)
    suspend fun incrementView(channelId: String, postId: String, userId: String)
}

class ChannelRepositoryImpl : ChannelRepository {
    override fun getPublicChannels(): Flow<List<Map<String, Any?>>> = callbackFlow {
        val subscription = FirebaseFirestore.getInstance()
            .collection("channels")
            .whereEqualTo("public", true)
            .orderBy("subscriberCount", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(snapshot?.documents?.map { doc ->
                    (doc.data ?: emptyMap()) + ("id" to doc.id)
                } ?: emptyList())
            }
        awaitClose { subscription.remove() }
    }

    override fun getSubscriberIds(channelId: String): Flow<List<String>> = callbackFlow {
        val subscription = FirebaseFirestore.getInstance()
            .collection("channels").document(channelId)
            .collection("subscribers")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(snapshot?.documents?.map { it.id } ?: emptyList())
            }
        awaitClose { subscription.remove() }
    }

    override suspend fun subscribe(channelId: String, userId: String) {
        val db = FirebaseFirestore.getInstance()
        db.collection("channels").document(channelId)
            .collection("subscribers").document(userId)
            .set(mapOf("joinedAt" to System.currentTimeMillis()))
            .await()
        db.collection("channels").document(channelId)
            .update("subscriberCount", com.google.firebase.firestore.FieldValue.increment(1))
            .await()
    }

    override suspend fun unsubscribe(channelId: String, userId: String) {
        val db = FirebaseFirestore.getInstance()
        db.collection("channels").document(channelId)
            .collection("subscribers").document(userId)
            .delete()
            .await()
        db.collection("channels").document(channelId)
            .update("subscriberCount", com.google.firebase.firestore.FieldValue.increment(-1))
            .await()
    }

    override suspend fun incrementView(channelId: String, postId: String, userId: String) {
        val ref = FirebaseFirestore.getInstance()
            .collection("channels").document(channelId)
            .collection("posts").document(postId)
            .collection("views").document(userId)
        if (!ref.get().await().exists()) {
            ref.set(mapOf("viewedAt" to System.currentTimeMillis())).await()
        }
    }
}
