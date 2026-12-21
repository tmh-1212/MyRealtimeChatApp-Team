package com.example.myrealtimechatapp.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.MyApplication
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.model.MessageType
import com.example.myrealtimechatapp.util.AppLanguage
import com.example.myrealtimechatapp.util.CryptoHelper
import com.example.myrealtimechatapp.util.LanguageManager
import com.example.myrealtimechatapp.util.LocalStorageHelper
import com.example.myrealtimechatapp.util.ThemeManager
import com.example.myrealtimechatapp.util.ThemeMode
import com.example.myrealtimechatapp.data.PrivacyRepository
import com.example.myrealtimechatapp.data.PrivacyRepositoryImpl
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class SettingsViewModel : ViewModel() {

    private val languageManager = LanguageManager(MyApplication.appContext)
    private val themeManager = ThemeManager(MyApplication.appContext)
    private val localStorageHelper = LocalStorageHelper(MyApplication.appContext)
    private val privacyRepository: PrivacyRepository = PrivacyRepositoryImpl()

    val currentLanguage: StateFlow<AppLanguage> = languageManager.currentLanguage
    val currentTheme: StateFlow<ThemeMode> = themeManager.currentTheme

    private val _isRestoring = MutableStateFlow(false)
    val isRestoring: StateFlow<Boolean> = _isRestoring.asStateFlow()

    private val _restoreMessage = MutableStateFlow<String?>(null)
    val restoreMessage: StateFlow<String?> = _restoreMessage.asStateFlow()
    private val _showOnlineStatus = MutableStateFlow(true)
    val showOnlineStatus: StateFlow<Boolean> = _showOnlineStatus.asStateFlow()
    private val _showNotificationPreview = MutableStateFlow(true)
    val showNotificationPreview: StateFlow<Boolean> = _showNotificationPreview.asStateFlow()

    fun setLanguage(language: AppLanguage) {
        languageManager.setLanguage(language)
    }

    fun setThemeMode(mode: ThemeMode) {
        themeManager.setThemeMode(mode)
    }

    fun setShowOnlineStatus(show: Boolean) {
        _showOnlineStatus.value = show
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        viewModelScope.launch {
            privacyRepository.updatePrivacy(uid, mapOf(
                "showOnlineStatus" to show,
                "showLastSeen" to show
            ))
        }
    }

    fun setShowNotificationPreview(show: Boolean) {
        _showNotificationPreview.value = show
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        viewModelScope.launch {
            privacyRepository.updatePrivacy(uid, mapOf("showNotificationPreview" to show))
        }
    }

    fun deleteAccount(onComplete: (Boolean, String) -> Unit) {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser
        val uid = user?.uid
        if (uid == null) {
            onComplete(false, "No signed-in account")
            return
        }
        viewModelScope.launch {
            try {
                privacyRepository.deleteAccountData(uid)
                user.delete().await()
                onComplete(true, "Account deleted")
            } catch (e: Exception) {
                onComplete(false, e.message ?: "Account deletion failed")
            }
        }
    }

    fun getString(key: String): String {
        return languageManager.getString(key)
    }

    fun restoreChatHistory(context: Context) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        viewModelScope.launch {
            _isRestoring.value = true
            _restoreMessage.value = null
            try {
                val firestore = FirebaseFirestore.getInstance()
                firestore.collection("chat_rooms").get().addOnSuccessListener { snapshot ->
                    if (snapshot != null) {
                        for (roomDoc in snapshot.documents) {
                            val roomId = roomDoc.id
                            roomDoc.reference.collection("messages").get().addOnSuccessListener { msgSnap ->
                                if (msgSnap != null) {
                                    val list = msgSnap.documents.mapNotNull { doc ->
                                        val text = doc.getString("text") ?: ""
                                        val decryptedText = CryptoHelper.decrypt(text, roomId)
                                        ChatMessage(
                                            id = doc.id,
                                            senderId = doc.getString("senderId") ?: "",
                                            senderName = doc.getString("senderName") ?: "",
                                            text = decryptedText,
                                            messageType = try { MessageType.valueOf(doc.getString("messageType") ?: "TEXT") } catch (_: Exception) { MessageType.TEXT },
                                            timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                                        )
                                    }
                                    if (list.isNotEmpty()) {
                                        localStorageHelper.saveMessages(roomId, list)
                                    }
                                }
                            }
                        }
                    }
                    _isRestoring.value = false
                    _restoreMessage.value = "✅ ቻቶች በስኬት ከ Cloud ተመልሰዋል!"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _isRestoring.value = false
                _restoreMessage.value = "ኤረር አጋጥሟል"
            }
        }
    }
}
