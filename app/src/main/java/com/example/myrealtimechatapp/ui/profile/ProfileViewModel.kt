package com.example.myrealtimechatapp.ui.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.data.ChatRepository
import com.example.myrealtimechatapp.data.ChatRepositoryImpl
import com.example.myrealtimechatapp.data.MediaRepository
import com.example.myrealtimechatapp.data.MediaRepositoryImpl
import com.example.myrealtimechatapp.data.UserRepository
import com.example.myrealtimechatapp.data.UserRepositoryImpl
import com.example.myrealtimechatapp.model.User
import com.example.myrealtimechatapp.util.LanguageManager
import com.example.myrealtimechatapp.util.LocalStorageHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val userRepository: UserRepository = UserRepositoryImpl(),
    private val mediaRepository: MediaRepository = MediaRepositoryImpl(),
    private val chatRepository: ChatRepository = ChatRepositoryImpl()
) : ViewModel() {

    private val auth: FirebaseAuth? by lazy {
        try { FirebaseAuth.getInstance() } catch (_: Exception) { null }
    }

    val currentUserId: String
        get() = auth?.currentUser?.uid ?: "user_me"

    val userEmail: String
        get() = auth?.currentUser?.email ?: ""

    private val _displayName = MutableStateFlow("")
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _bio = MutableStateFlow("")
    val bio: StateFlow<String> = _bio.asStateFlow()

    private val _avatarUrl = MutableStateFlow<String?>(null)
    val avatarUrl: StateFlow<String?> = _avatarUrl.asStateFlow()

    private val _phoneNumber = MutableStateFlow(auth?.currentUser?.phoneNumber.orEmpty())
    val phoneNumber: StateFlow<String> = _phoneNumber.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isProcessingHistory = MutableStateFlow(false)
    val isProcessingHistory: StateFlow<Boolean> = _isProcessingHistory.asStateFlow()

    private val _historyStatusMessage = MutableStateFlow<String?>(null)
    val historyStatusMessage: StateFlow<String?> = _historyStatusMessage.asStateFlow()

    fun loadUserProfile(context: Context) {
        if (currentUserId.isEmpty()) return

        val localStorageHelper = LocalStorageHelper(context)
        val localUser = localStorageHelper.getProfile(currentUserId)
        if (localUser != null) {
            _displayName.value = localUser.displayName
            _username.value = localUser.username.ifEmpty { defaultUsername(localUser.displayName) }
            _bio.value = if (localUser.bio.isNotEmpty()) localUser.bio else "Habesha Chat User"
            _avatarUrl.value = localUser.avatarUrl
            _phoneNumber.value = auth?.currentUser?.phoneNumber ?: localUser.phoneNumber
        } else {
            val defaultName = userEmail.substringBefore("@")
            _displayName.value = defaultName
            _username.value = defaultUsername(defaultName)
            _bio.value = "Habesha Chat User"
            _phoneNumber.value = auth?.currentUser?.phoneNumber.orEmpty()
        }

        try {
            FirebaseFirestore.getInstance()
                .collection("users")
                .document(currentUserId)
                .get()
                .addOnSuccessListener { doc ->
                    if (doc != null && doc.exists()) {
                        val remoteName = doc.getString("displayName")
                        val remoteUsername = doc.getString("username")
                        val remoteBio = doc.getString("bio")
                        val remoteAvatar = doc.getString("avatarUrl")
                        val remotePhone = doc.getString("phoneNumber")

                        if (!remoteName.isNullOrEmpty()) {
                            _displayName.value = remoteName
                        }
                        if (!remoteUsername.isNullOrEmpty()) {
                            _username.value = remoteUsername
                        }
                        if (!remoteBio.isNullOrEmpty()) {
                            _bio.value = remoteBio
                        }
                        if (!remoteAvatar.isNullOrEmpty()) {
                            _avatarUrl.value = remoteAvatar
                        }
                        _phoneNumber.value = auth?.currentUser?.phoneNumber ?: remotePhone.orEmpty()
                    }
                }
        } catch (e: Exception) {
            _errorMessage.value = e.localizedMessage ?: "Unable to load your profile."
        }
    }

    fun onDisplayNameChanged(name: String) {
        _displayName.value = name
        _successMessage.value = null
        _errorMessage.value = null
    }

    fun onUsernameChanged(uname: String) {
        val cleanUname = if (uname.startsWith("@")) uname else if (uname.isNotEmpty()) "@$uname" else ""
        _username.value = cleanUname
        _successMessage.value = null
        _errorMessage.value = null
    }

    fun onBioChanged(b: String) {
        _bio.value = b
        _successMessage.value = null
        _errorMessage.value = null
    }

    private fun defaultUsername(name: String): String {
        val cleanedName = name.lowercase().replace(Regex("[^a-z0-9_]"), "").take(30)
        return "@${cleanedName.takeIf { it.length >= 3 } ?: "user_${currentUserId.takeLast(8)}"}"
    }

    fun updateAvatarUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val localStorageHelper = LocalStorageHelper(context)
                val persistentPath = localStorageHelper.copyUriToInternalStorage(uri, "${currentUserId}_avatar.jpg")
                _avatarUrl.value = persistentPath

                val uploadedUrl = mediaRepository.uploadImage(uri)
                if (uploadedUrl.startsWith("http")) {
                    _avatarUrl.value = uploadedUrl
                }
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage ?: "Unable to upload your profile photo."
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun saveProfile(context: Context) {
        val name = _displayName.value.trim()
        val uname = _username.value.trim()
        val userBio = _bio.value.trim()
        val normalizedUsername = uname.removePrefix("@").lowercase()

        if (name.isBlank()) {
            _errorMessage.value = "Display name cannot be empty."
            return
        }
        if (!normalizedUsername.matches(Regex("[a-z0-9_]{3,30}"))) {
            _errorMessage.value = "Username must be 3-30 characters and use only letters, numbers, or underscores."
            return
        }

        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            _successMessage.value = null
            try {
                val languageManager = LanguageManager(context)
                val localStorageHelper = LocalStorageHelper(context)
                val user = User(
                    id = currentUserId,
                    email = userEmail,
                    phoneNumber = auth?.currentUser?.phoneNumber ?: _phoneNumber.value,
                    displayName = name.ifEmpty { userEmail.substringBefore("@") },
                    username = "@$normalizedUsername",
                    bio = userBio.ifEmpty { "Habesha Chat User" },
                    avatarUrl = _avatarUrl.value
                )

                _displayName.value = user.displayName
                _username.value = user.username
                _bio.value = user.bio

                userRepository.saveUserProfile(user)
                localStorageHelper.saveProfile(user)
                _successMessage.value = languageManager.getString("profile_saved_success")
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage ?: "Unable to save your profile."
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun deleteSentTextHistory(onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isProcessingHistory.value = true
            _historyStatusMessage.value = null
            try {
                chatRepository.deleteSentTextHistory(currentUserId)
                val msg = "All sent text messages have been deleted."
                _historyStatusMessage.value = msg
                onComplete(msg)
            } catch (e: Exception) {
                e.printStackTrace()
                val msg = "Failed to delete sent text messages."
                _historyStatusMessage.value = msg
                onComplete(msg)
            } finally {
                _isProcessingHistory.value = false
            }
        }
    }

    fun clearAllChatHistory(onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isProcessingHistory.value = true
            _historyStatusMessage.value = null
            try {
                chatRepository.clearAllChatHistory()
                val msg = "All chat history has been cleared."
                _historyStatusMessage.value = msg
                onComplete(msg)
            } catch (e: Exception) {
                e.printStackTrace()
                val msg = "Failed to clear chat history."
                _historyStatusMessage.value = msg
                onComplete(msg)
            } finally {
                _isProcessingHistory.value = false
            }
        }
    }
}
