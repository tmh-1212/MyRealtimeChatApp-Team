package com.example.myrealtimechatapp.util

import android.content.Context
import android.net.Uri
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.model.User
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream

class LocalStorageHelper(private val context: Context) {

    private val prefs = context.getSharedPreferences("chat_local_cache", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun addRegisteredPhone(phone: String) {
        val clean = phone.replace("\\s+".toRegex(), "")
        if (clean.isEmpty()) return
        val currentSet = prefs.getStringSet("registered_phones_set", mutableSetOf()) ?: mutableSetOf()
        val newSet = currentSet.toMutableSet()
        newSet.add(clean)
        if (clean.startsWith("0")) {
            newSet.add("+251" + clean.substring(1))
        } else if (clean.startsWith("+251")) {
            newSet.add("0" + clean.substring(4))
        }
        prefs.edit().putStringSet("registered_phones_set", newSet).apply()
    }

    fun removeRegisteredPhone(phone: String) {
        val clean = phone.replace("\\s+".toRegex(), "")
        if (clean.isEmpty()) return
        val currentSet = prefs.getStringSet("registered_phones_set", mutableSetOf()) ?: mutableSetOf()
        val newSet = currentSet.toMutableSet()
        newSet.remove(clean)
        if (clean.startsWith("0")) {
            newSet.remove("+251" + clean.substring(1))
        } else if (clean.startsWith("+251")) {
            newSet.remove("0" + clean.substring(4))
        }
        prefs.edit().putStringSet("registered_phones_set", newSet).apply()
    }

    fun isPhoneRegistered(phone: String): Boolean {
        val clean = phone.replace("\\s+".toRegex(), "")
        if (clean.isEmpty()) return false
        val currentSet = prefs.getStringSet("registered_phones_set", emptySet()) ?: emptySet()
        if (currentSet.contains(clean)) return true
        val altPhone = if (clean.startsWith("0")) "+251" + clean.substring(1) else if (clean.startsWith("+251")) "0" + clean.substring(4) else clean
        return currentSet.contains(altPhone)
    }

    fun setLoggedIn(isLoggedIn: Boolean, userId: String = "") {
        prefs.edit()
            .putBoolean("is_logged_in", isLoggedIn)
            .putString("logged_in_user_id", userId)
            .apply()
    }

    fun isLoggedIn(): Boolean {
        return prefs.getBoolean("is_logged_in", false)
    }

    fun getLoggedInUserId(): String {
        return prefs.getString("logged_in_user_id", "") ?: ""
    }

    fun saveMessages(chatRoomId: String, messages: List<ChatMessage>) {
        try {
            val json = gson.toJson(messages.takeLast(100))
            prefs.edit().putString("chat_history_$chatRoomId", json).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getMessages(chatRoomId: String): List<ChatMessage> {
        return try {
            val json = prefs.getString("chat_history_$chatRoomId", null) ?: return emptyList()
            val type = object : TypeToken<List<ChatMessage>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    fun getAllCachedChatRoomIds(): List<String> {
        return prefs.all.keys
            .filter { it.startsWith("chat_history_") }
            .map { it.removePrefix("chat_history_") }
    }

    fun clearMessages(chatRoomId: String) {
        prefs.edit()
            .remove("chat_history_$chatRoomId")
            .putLong("chat_cleared_at_$chatRoomId", System.currentTimeMillis())
            .apply()
    }

    fun clearAllChatHistory() {
        val editor = prefs.edit()
        prefs.all.keys
            .filter {
                it.startsWith("chat_history_") ||
                    it.startsWith("chat_cleared_at_") ||
                    it.startsWith("chat_restored_at_")
            }
            .forEach { editor.remove(it) }
        val globalClearedAt = maxOf(
            System.currentTimeMillis(),
            prefs.getLong("global_chat_cleared_at", 0L) + 1L
        )
        editor.putLong("global_chat_cleared_at", globalClearedAt)
        editor.apply()
    }

    fun getChatClearedAt(chatRoomId: String): Long {
        val roomClearedAt = prefs.getLong("chat_cleared_at_$chatRoomId", 0L)
        val globalClearedAt = prefs.getLong("global_chat_cleared_at", 0L)
        val restoredAt = prefs.getLong("chat_restored_at_$chatRoomId", 0L)
        if (restoredAt > globalClearedAt && roomClearedAt == 0L) return 0L
        return maxOf(roomClearedAt, globalClearedAt)
    }

    fun resetChatClearedAt(chatRoomId: String) {
        val globalClearedAt = prefs.getLong("global_chat_cleared_at", 0L)
        prefs.edit()
            .remove("chat_cleared_at_$chatRoomId")
            .putLong(
                "chat_restored_at_$chatRoomId",
                maxOf(System.currentTimeMillis(), globalClearedAt + 1L)
            )
            .apply()
    }

    fun isChatMuted(chatRoomId: String): Boolean {
        return prefs.getBoolean("chat_muted_$chatRoomId", false)
    }

    fun setChatMuted(chatRoomId: String, isMuted: Boolean) {
        prefs.edit().putBoolean("chat_muted_$chatRoomId", isMuted).apply()
    }

    fun deleteSentMessagesInLocalCache(
        chatRoomId: String,
        senderId: String,
        deletedPlaceholder: String = "ይህ መልእክት ተሰርዟል",
        textOnly: Boolean = true
    ): List<ChatMessage> {
        val existing = getMessages(chatRoomId)
        if (existing.isEmpty()) return emptyList()
        val updated = existing.map { msg ->
            val matchesType = !textOnly || msg.messageType == com.example.myrealtimechatapp.model.MessageType.TEXT
            if (msg.senderId == senderId && matchesType && !msg.isDeleted) {
                msg.copy(isDeleted = true, text = deletedPlaceholder)
            } else {
                msg
            }
        }
        saveMessages(chatRoomId, updated)
        return updated
    }

    fun saveProfile(user: User) {
        try {
            val json = gson.toJson(user)
            prefs.edit().putString("user_profile_${user.id}", json).apply()
            if (user.phoneNumber.isNotEmpty()) {
                addRegisteredPhone(user.phoneNumber)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getProfile(userId: String): User? {
        return try {
            val json = prefs.getString("user_profile_$userId", null) ?: return null
            gson.fromJson(json, User::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun copyUriToInternalStorage(uri: Uri, filename: String): String {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return uri.toString()
            val dir = File(context.filesDir, "avatars")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, filename)
            val outputStream = FileOutputStream(outFile)
            inputStream.copyTo(outputStream)
            inputStream.close()
            outputStream.close()
            outFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            uri.toString()
        }
    }
}
