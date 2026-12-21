package com.example.myrealtimechatapp.data

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.google.gson.Gson

data class ConversationPreference(
    val conversationId: String = "",
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val archived: Boolean = false,
    val deleted: Boolean = false,
    val updatedAt: Long = 0L
)

class ConversationRepository(
    context: Context,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val prefs = context.getSharedPreferences("conversation_preferences", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun getPreference(userId: String, conversationId: String): ConversationPreference =
        getCachedPreferences(userId)[conversationId] ?: ConversationPreference(conversationId)

    fun getPreferenceFlow(userId: String, conversationId: String): Flow<ConversationPreference> =
        getPreferencesFlow(userId).map { it[conversationId] ?: ConversationPreference(conversationId) }

    fun getCachedPreferences(userId: String): Map<String, ConversationPreference> {
        val prefix = "$userId|"
        return prefs.all.entries
            .filter { it.key.startsWith(prefix) }
            .mapNotNull { (key, value) ->
                val json = value as? String ?: return@mapNotNull null
                val preference = try {
                    gson.fromJson(json, ConversationPreference::class.java)
                } catch (error: Exception) {
                    Log.w("ConversationRepository", "Ignoring malformed cached preference.", error)
                    null
                } ?: return@mapNotNull null
                preference.conversationId.takeIf(String::isNotBlank)?.let { it to preference }
            }
            .toMap()
    }

    fun getPreferencesFlow(userId: String): Flow<Map<String, ConversationPreference>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        trySend(getCachedPreferences(userId))
        val subscription = firestore.collection("user_chats").document(userId)
            .collection("preferences")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("ConversationRepository", "Failed to listen for conversation preferences.", error)
                    close(error)
                    return@addSnapshotListener
                }

                val preferences = snapshot?.documents?.mapNotNull { document ->
                    val conversationId = document.getString("conversationId")
                        ?.takeIf { it == document.id }
                        ?: return@mapNotNull null
                    ConversationPreference(
                        conversationId = conversationId,
                        pinned = document.getBoolean("pinned") ?: false,
                        muted = document.getBoolean("muted") ?: false,
                        archived = document.getBoolean("archived") ?: false,
                        deleted = document.getBoolean("deleted") ?: false,
                        updatedAt = document.getLong("updatedAt") ?: 0L
                    )
                }.orEmpty().associateBy { it.conversationId }

                preferences.values.forEach { cachePreference(userId, it) }
                trySend(preferences)
            }
        awaitClose { subscription.remove() }
    }

    suspend fun updatePreference(userId: String, preference: ConversationPreference) {
        require(userId.isNotBlank()) { "A signed-in user is required." }
        require(preference.conversationId.isNotBlank() && preference.conversationId.length <= 256) {
            "A valid conversation ID is required."
        }

        val updated = preference.copy(updatedAt = System.currentTimeMillis())
        firestore.collection("user_chats").document(userId)
            .collection("preferences").document(updated.conversationId)
            .set(
                mapOf(
                    "conversationId" to updated.conversationId,
                    "pinned" to updated.pinned,
                    "muted" to updated.muted,
                    "archived" to updated.archived,
                    "deleted" to updated.deleted,
                    "updatedAt" to updated.updatedAt
                ),
                SetOptions.merge()
            )
            .await()
        cachePreference(userId, updated)
    }

    private fun cachePreference(userId: String, preference: ConversationPreference) {
        prefs.edit()
            .putString("$userId|${preference.conversationId}", gson.toJson(preference))
            .apply()
    }
}
