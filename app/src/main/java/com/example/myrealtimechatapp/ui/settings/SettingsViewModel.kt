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
import com.example.myrealtimechatapp.util.NotificationPreferences
import com.example.myrealtimechatapp.data.PrivacyRepository
import com.example.myrealtimechatapp.data.PrivacyRepositoryImpl
import com.example.myrealtimechatapp.data.DeviceSession
import com.example.myrealtimechatapp.data.SessionRepository
import com.example.myrealtimechatapp.data.SessionRepositoryImpl
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.collect

class SettingsViewModel : ViewModel() {

    private val languageManager = LanguageManager(MyApplication.appContext)
    private val themeManager = ThemeManager(MyApplication.appContext)
    private val localStorageHelper = LocalStorageHelper(MyApplication.appContext)
    private val privacyRepository: PrivacyRepository = PrivacyRepositoryImpl()
    private val sessionRepository: SessionRepository = SessionRepositoryImpl()

    val currentLanguage: StateFlow<AppLanguage> = languageManager.currentLanguage
    val currentTheme: StateFlow<ThemeMode> = themeManager.currentTheme

    private val _isRestoring = MutableStateFlow(false)
    val isRestoring: StateFlow<Boolean> = _isRestoring.asStateFlow()

    private val _restoreMessage = MutableStateFlow<String?>(null)
    val restoreMessage: StateFlow<String?> = _restoreMessage.asStateFlow()
    private val _showOnlineStatus = MutableStateFlow(true)
    val showOnlineStatus: StateFlow<Boolean> = _showOnlineStatus.asStateFlow()
    private val _showNotificationPreview = MutableStateFlow(
        NotificationPreferences.showPreview(MyApplication.appContext)
    )
    val showNotificationPreview: StateFlow<Boolean> = _showNotificationPreview.asStateFlow()
    private val _settingsError = MutableStateFlow<String?>(null)
    val settingsError: StateFlow<String?> = _settingsError.asStateFlow()
    private val _sessions = MutableStateFlow<List<DeviceSession>>(emptyList())
    val sessions: StateFlow<List<DeviceSession>> = _sessions.asStateFlow()
    private val _sessionError = MutableStateFlow<String?>(null)
    val sessionError: StateFlow<String?> = _sessionError.asStateFlow()
    private val sessionId = SessionRepositoryImpl.currentSessionId(MyApplication.appContext)
    val currentSessionId: String get() = sessionId
    private var sessionsJob: Job? = null

    init {
        refreshPrivacySettings()
    }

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
            _settingsError.value = null
            try {
                privacyRepository.updatePrivacy(uid, mapOf(
                    "showOnlineStatus" to show,
                    "showLastSeen" to show
                ))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _settingsError.value = e.message ?: "Privacy setting could not be saved."
            }
        }
    }

    fun setShowNotificationPreview(show: Boolean) {
        _showNotificationPreview.value = show
        NotificationPreferences.setShowPreview(MyApplication.appContext, show)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        viewModelScope.launch {
            _settingsError.value = null
            try {
                privacyRepository.updatePrivacy(uid, mapOf("showNotificationPreview" to show))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _settingsError.value = e.message ?: "Notification setting could not be synced."
            }
        }
    }

    fun loadSessions() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            _sessionError.value = "Sign in to manage device sessions."
            return
        }
        sessionsJob?.cancel()
        sessionsJob = viewModelScope.launch {
            _sessionError.value = null
            try {
                sessionRepository.registerSession(
                    DeviceSession(
                        sessionId = sessionId,
                        userId = uid,
                        deviceName = SessionRepositoryImpl.currentDeviceName()
                    )
                )
                sessionRepository.getSessions(uid).collect { _sessions.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sessionError.value = e.message ?: "Device sessions could not be loaded."
            }
        }
    }

    fun revokeSession(targetSessionId: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (targetSessionId == sessionId) {
            _sessionError.value = "This device cannot revoke its own active session."
            return
        }
        viewModelScope.launch {
            _sessionError.value = null
            try {
                sessionRepository.revokeSession(uid, targetSessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sessionError.value = e.message ?: "Device session could not be revoked."
            }
        }
    }

    fun refreshPrivacySettings() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        viewModelScope.launch {
            try {
                val data = FirebaseFirestore.getInstance().collection("privacy")
                    .document(uid).get().await()
                _showOnlineStatus.value = data.getBoolean("showOnlineStatus") ?: true
                data.getBoolean("showNotificationPreview")?.let { show ->
                    _showNotificationPreview.value = show
                    NotificationPreferences.setShowPreview(MyApplication.appContext, show)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _settingsError.value = e.message ?: "Privacy settings could not be loaded."
            }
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
