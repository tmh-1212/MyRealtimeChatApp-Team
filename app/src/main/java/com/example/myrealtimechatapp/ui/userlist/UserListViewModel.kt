package com.example.myrealtimechatapp.ui.userlist

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.MyApplication
import com.example.myrealtimechatapp.data.GroupRepository
import com.example.myrealtimechatapp.data.GroupRepositoryImpl
import com.example.myrealtimechatapp.data.UserRepository
import com.example.myrealtimechatapp.data.UserRepositoryImpl
import com.example.myrealtimechatapp.model.ChatGroup
import com.example.myrealtimechatapp.model.User
import com.example.myrealtimechatapp.util.ContactsHelper
import com.example.myrealtimechatapp.util.DeviceContact
import com.example.myrealtimechatapp.util.LocalStorageHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiscoveredContact(val contactName: String, val user: User)

class UserListViewModel(
    private val userRepository: UserRepository = UserRepositoryImpl(),
    private val groupRepository: GroupRepository = GroupRepositoryImpl()
) : ViewModel() {

    private val auth: FirebaseAuth? by lazy {
        try { FirebaseAuth.getInstance() } catch (_: Exception) { null }
    }

    val currentUserId: String
        get() = auth?.currentUser?.uid ?: "user_me"

    val currentEmail: String
        get() = auth?.currentUser?.email ?: ""

    private val _myProfile = MutableStateFlow<User?>(null)
    val myProfile: StateFlow<User?> = _myProfile.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _deviceContacts = MutableStateFlow<List<DeviceContact>>(emptyList())
    val deviceContacts: StateFlow<List<DeviceContact>> = _deviceContacts.asStateFlow()

    val discoveredContacts: StateFlow<List<DiscoveredContact>> = combine(
        _deviceContacts,
        userRepository.getUsersFlow(currentUserId)
    ) { contacts, users ->
        val usersByPhone = users
            .filter { it.phoneNumber.isNotBlank() }
            .associateBy { normalizePhoneNumber(it.phoneNumber) }
        contacts.mapNotNull { contact ->
            usersByPhone[normalizePhoneNumber(contact.phoneNumber)]
                ?.let { user -> DiscoveredContact(contact.name, user) }
        }.distinctBy { it.user.id }
            .sortedBy { it.contactName.lowercase() }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        loadMyProfile()
    }

    fun syncDeviceContacts(context: Context) {
        viewModelScope.launch {
            try {
                val list = ContactsHelper.readDeviceContacts(context)
                _deviceContacts.value = list
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun addContactByPhone(phone: String, onSuccess: (User) -> Unit, onError: (String) -> Unit) {
        addContactByQuery(phone, onSuccess, onError)
    }

    fun addContactByQuery(query: String, onSuccess: (User) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            val user = userRepository.addContactByQuery(query)
            if (user != null) {
                userRepository.addActiveChatUser(currentUserId, user)
                onSuccess(user)
            } else {
                onError("❌ ተጠቃሚው አልተገኘም! እባክዎን @username፣ ስልክ ወይም ኢሜይል በትክክል ያስገቡ::")
            }
        }
    }

    fun addActiveUser(user: User) {
        viewModelScope.launch {
            userRepository.addActiveChatUser(currentUserId, user)
        }
    }

    fun removeActiveUser(targetUserId: String) {
        viewModelScope.launch {
            userRepository.removeActiveChatUser(currentUserId, targetUserId)
        }
    }

    fun loadMyProfile() {
        if (currentUserId.isEmpty()) return

        val localStorageHelper = LocalStorageHelper(MyApplication.appContext)
        val localUser = localStorageHelper.getProfile(currentUserId)
        if (localUser != null) {
            _myProfile.value = localUser
        } else {
            _myProfile.value = User(id = currentUserId, email = currentEmail, displayName = currentEmail.substringBefore("@"))
        }

        try {
            FirebaseFirestore.getInstance()
                .collection("users")
                .document(currentUserId)
                .get()
                .addOnSuccessListener { doc ->
                    if (doc != null && doc.exists()) {
                        val name = doc.getString("displayName") ?: currentEmail.substringBefore("@")
                        val username = doc.getString("username") ?: ""
                        val bio = doc.getString("bio") ?: ""
                        val avatar = doc.getString("avatarUrl")
                        val updated = User(
                            id = currentUserId,
                            email = currentEmail,
                            displayName = name,
                            username = username,
                            bio = bio,
                            avatarUrl = avatar
                        )
                        _myProfile.value = updated
                        localStorageHelper.saveProfile(updated)
                    }
                }
        } catch (_: Exception) {}
    }

    val activeChats: StateFlow<List<User>> = combine(
        userRepository.getActiveUserChatsFlow(currentUserId),
        _searchQuery
    ) { chatList, query ->
        if (query.isBlank()) {
            chatList
        } else {
            chatList.filter {
                it.displayName.contains(query, ignoreCase = true) ||
                        it.username.contains(query, ignoreCase = true) ||
                        it.email.contains(query, ignoreCase = true) ||
                        it.phoneNumber.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val users: StateFlow<List<User>> = combine(
        userRepository.getUsersFlow(currentUserId),
        _searchQuery
    ) { userList, query ->
        if (query.isBlank()) {
            userList
        } else {
            userList.filter {
                it.displayName.contains(query, ignoreCase = true) ||
                        it.username.contains(query, ignoreCase = true) ||
                        it.email.contains(query, ignoreCase = true) ||
                        it.phoneNumber.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val groups: StateFlow<List<ChatGroup>> = combine(
        groupRepository.getUserGroupsFlow(currentUserId),
        _searchQuery
    ) { groupList, query ->
        if (query.isBlank()) {
            groupList
        } else {
            groupList.filter {
                it.name.contains(query, ignoreCase = true) ||
                        it.description.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    private fun normalizePhoneNumber(phone: String): String {
        val digits = phone.filter(Char::isDigit)
        return when {
            digits.startsWith("00") -> digits.drop(2)
            digits.startsWith("0") -> "251${digits.drop(1)}"
            else -> digits
        }
    }
}
