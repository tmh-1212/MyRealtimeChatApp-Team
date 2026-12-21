package com.example.myrealtimechatapp.ui.group

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.data.GroupRepository
import com.example.myrealtimechatapp.data.GroupRepositoryImpl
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class CreateGroupViewModel(
    private val groupRepository: GroupRepository = GroupRepositoryImpl(),
    private val userRepository: UserRepository = UserRepositoryImpl()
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

    private val _selectedMemberIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedMemberIds: StateFlow<Set<String>> = _selectedMemberIds.asStateFlow()

    private val _isCreating = MutableStateFlow(false)
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    private val _isJoining = MutableStateFlow(false)
    val isJoining: StateFlow<Boolean> = _isJoining.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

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
        if (name.length !in 2..80) {
            _error.value = "Group name must be between 2 and 80 characters."
            return
        }

        viewModelScope.launch {
            _isCreating.value = true
            _error.value = null
            try {
                val members = (_selectedMemberIds.value + currentUserId).toList()
                val group = ChatGroup(
                    name = name,
                    description = _groupDescription.value.trim(),
                    adminId = currentUserId,
                    memberIds = members
                )
                val groupId = groupRepository.createGroup(group)
                onSuccess(groupId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "Group could not be created."
            } finally {
                _isCreating.value = false
            }
        }
    }

    fun joinByInviteCode(inviteCode: String, onSuccess: (String) -> Unit) {
        if (_isJoining.value) return
        viewModelScope.launch {
            _isJoining.value = true
            _error.value = null
            try {
                val groupId = groupRepository.joinByInviteCode(inviteCode, currentUserId)
                onSuccess(groupId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "Could not join this group."
            } finally {
                _isJoining.value = false
            }
        }
    }
}
