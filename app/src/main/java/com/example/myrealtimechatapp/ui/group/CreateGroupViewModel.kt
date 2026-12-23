package com.example.myrealtimechatapp.ui.group

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.data.GroupRepository
import com.example.myrealtimechatapp.data.GroupRepositoryImpl
import com.example.myrealtimechatapp.data.MediaRepository
import com.example.myrealtimechatapp.data.MediaRepositoryImpl
import com.example.myrealtimechatapp.data.UserRepository
import com.example.myrealtimechatapp.data.UserRepositoryImpl
import com.example.myrealtimechatapp.model.ChatGroup
import com.example.myrealtimechatapp.model.User
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CreateGroupViewModel(
    private val groupRepository: GroupRepository = GroupRepositoryImpl(),
    private val userRepository: UserRepository = UserRepositoryImpl(),
    private val mediaRepository: MediaRepository = MediaRepositoryImpl()
) : ViewModel() {

    private val auth: FirebaseAuth? by lazy {
        try { FirebaseAuth.getInstance() } catch (_: Exception) { null }
    }

    val currentUserId: String
        get() = auth?.currentUser?.uid ?: "user_me"

    private val _groupName = MutableStateFlow("")
    val groupName: StateFlow<String> = _groupName.asStateFlow()

    private val _groupDescription = MutableStateFlow("")
    val groupDescription: StateFlow<String> = _groupDescription.asStateFlow()

    private val _groupImageUri = MutableStateFlow<Uri?>(null)
    val groupImageUri: StateFlow<Uri?> = _groupImageUri.asStateFlow()

    private val _selectedMemberIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedMemberIds: StateFlow<Set<String>> = _selectedMemberIds.asStateFlow()

    private val _isCreating = MutableStateFlow(false)
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    val availableUsers: StateFlow<List<User>> = userRepository.getUsersFlow(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun onGroupNameChanged(value: String) {
        _groupName.value = value
    }

    fun onGroupDescriptionChanged(value: String) {
        _groupDescription.value = value
    }

    fun onGroupImageSelected(uri: Uri) {
        _groupImageUri.value = uri
    }

    fun toggleMemberSelection(userId: String) {
        val current = _selectedMemberIds.value.toMutableSet()
        if (current.contains(userId)) {
            current.remove(userId)
        } else {
            current.add(userId)
        }
        _selectedMemberIds.value = current
    }

    fun createGroup(onSuccess: (String) -> Unit) {
        val name = _groupName.value.trim()
        if (name.isEmpty()) return

        viewModelScope.launch {
            _isCreating.value = true
            try {
                val members = (_selectedMemberIds.value + currentUserId).toList()
                val avatarUrl = _groupImageUri.value?.let { mediaRepository.uploadImage(it) }
                val group = ChatGroup(
                    name = name,
                    description = _groupDescription.value.trim(),
                    adminId = currentUserId,
                    memberIds = members,
                    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() }
                )
                val groupId = groupRepository.createGroup(group)
                onSuccess(groupId)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isCreating.value = false
            }
        }
    }
}
