package com.example.myrealtimechatapp.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class ConversationPreference(
    val conversationId: String = "",
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val archived: Boolean = false,
    val deleted: Boolean = false
)

class ConversationRepository(context: Context) {
    private val prefs = context.getSharedPreferences("conversation_preferences", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun getPreference(conversationId: String): ConversationPreference {
        val json = prefs.getString("conversation_$conversationId", null) ?: return ConversationPreference(conversationId)
        return runCatching {
            gson.fromJson(json, ConversationPreference::class.java)?.copy(conversationId = conversationId)
                ?: ConversationPreference(conversationId)
        }.getOrDefault(ConversationPreference(conversationId))
    }

    fun updatePreference(preference: ConversationPreference) {
        prefs.edit()
            .putString("conversation_${preference.conversationId}", gson.toJson(preference))
            .apply()
    }
}
