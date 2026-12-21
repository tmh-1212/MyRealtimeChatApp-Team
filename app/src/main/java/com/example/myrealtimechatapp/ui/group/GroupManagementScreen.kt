package com.example.myrealtimechatapp.ui.group

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myrealtimechatapp.data.GroupRepository
import com.example.myrealtimechatapp.data.GroupRepositoryImpl
import com.example.myrealtimechatapp.data.UserRepository
import com.example.myrealtimechatapp.data.UserRepositoryImpl
import com.example.myrealtimechatapp.model.ChatGroup
import com.example.myrealtimechatapp.model.User
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupManagementScreen(
    group: ChatGroup,
    onBackClick: () -> Unit,
    onGroupChanged: (ChatGroup) -> Unit,
    groupRepository: GroupRepository = remember { GroupRepositoryImpl() },
    userRepository: UserRepository = remember { UserRepositoryImpl() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUserId = remember { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    var currentGroup by remember(group.id) { mutableStateOf(group) }
    var users by remember { mutableStateOf<List<User>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAddMembers by remember { mutableStateOf(false) }
    var selectedMembers by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isAdmin = currentUserId == currentGroup.adminId
    val availableMembers = users.filter { it.id !in currentGroup.memberIds }

    LaunchedEffect(group.id, currentUserId) {
        launch {
            groupRepository.getUserGroupsFlow(currentUserId)
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    error = "Group details could not be refreshed."
                }
                .collect { updated ->
                    updated.firstOrNull { it.id == group.id }?.let {
                        currentGroup = it
                        onGroupChanged(it)
                    }
                }
        }
        launch {
            userRepository.getUsersFlow(currentUserId)
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    error = "Member list could not be loaded."
                }
                .collect { users = it }
        }
    }

    val isModerator = currentGroup.memberRoles[currentUserId] == "moderator"
    val canInviteMembers = isAdmin || (isModerator && currentGroup.permissions["inviteUsers"] == true)
    val canManageMembers = isAdmin || (isModerator && currentGroup.permissions["manageMembers"] == true)

    fun performGroupAction(action: suspend () -> Unit, onSuccess: (() -> Unit)? = null) {
        if (isBusy) return
        isBusy = true
        error = null
        scope.launch {
            try {
                action()
                onSuccess?.invoke()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = failure.message ?: "Group change could not be saved."
            } finally {
                isBusy = false
            }
        }
    }

    if (showAddMembers) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) showAddMembers = false },
            title = { Text("Add members") },
            text = {
                if (availableMembers.isEmpty()) {
                    Text("There are no other registered users to add.")
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(availableMembers, key = { it.id }) { user ->
                            val selected = user.id in selectedMembers
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedMembers = if (selected) selectedMembers - user.id
                                    else selectedMembers + user.id
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = {
                                        selectedMembers = if (it) selectedMembers + user.id
                                        else selectedMembers - user.id
                                    }
                                )
                                Column {
                                    Text(user.displayName.ifBlank { user.email.substringBefore("@") })
                                    Text(user.email, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        performGroupAction(
                            action = {
                                selectedMembers.forEach { userId ->
                                    groupRepository.addMember(currentGroup.id, userId)
                                }
                            },
                            onSuccess = {
                                selectedMembers = emptySet()
                                showAddMembers = false
                            }
                        )
                    },
                    enabled = selectedMembers.isNotEmpty() && !isBusy
                ) {
                    Text(if (isBusy) "Adding..." else "Add selected")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMembers = false }, enabled = !isBusy) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Group settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(vertical = 12.dp)) {
                    Text(currentGroup.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        currentGroup.description.ifBlank { "${currentGroup.memberIds.size} members" },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
            }

            if (isAdmin) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                        Text("Invite link", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (currentGroup.inviteCode.isBlank()) {
                            Button(
                                onClick = {
                                    performGroupAction(
                                        action = {
                                            val code = groupRepository.generateInviteCode(currentGroup.id)
                                            currentGroup = currentGroup.copy(inviteCode = code)
                                            onGroupChanged(currentGroup)
                                        }
                                    )
                                },
                                enabled = !isBusy
                            ) {
                                if (isBusy) CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp))
                                Text("Create invite code")
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(currentGroup.inviteCode, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Group invite code", currentGroup.inviteCode))
                                    Toast.makeText(context, "Invite code copied", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy invite code")
                                }
                            }
                            TextButton(
                                onClick = {
                                    performGroupAction(
                                        action = {
                                            val code = groupRepository.generateInviteCode(currentGroup.id)
                                            currentGroup = currentGroup.copy(inviteCode = code)
                                            onGroupChanged(currentGroup)
                                        }
                                    )
                                },
                                enabled = !isBusy
                            ) { Text("Regenerate code") }
                        }
                    }
                }
                item { HorizontalDivider() }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Members (${currentGroup.memberIds.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (canInviteMembers) {
                        IconButton(onClick = {
                            selectedMembers = emptySet()
                            showAddMembers = true
                        }) {
                            Icon(Icons.Default.Add, contentDescription = "Add members")
                        }
                    }
                }
            }

            items(currentGroup.memberIds, key = { it }) { memberId ->
                val member = users.firstOrNull { it.id == memberId }
                val role = when {
                    memberId == currentGroup.adminId -> "Owner"
                    currentGroup.memberRoles[memberId] == "moderator" -> "Moderator"
                    else -> "Member"
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (memberId == currentUserId) "You" else
                                member?.displayName?.ifBlank { member.email.substringBefore("@") } ?: memberId,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (memberId != currentGroup.adminId) {
                        if (isAdmin) {
                            TextButton(
                                onClick = {
                                    val nextRole = if (currentGroup.memberRoles[memberId] == "moderator") "member" else "moderator"
                                    performGroupAction(action = {
                                        groupRepository.updateRole(currentGroup.id, memberId, nextRole)
                                    })
                                },
                                enabled = !isBusy
                            ) {
                                Text(if (currentGroup.memberRoles[memberId] == "moderator") "Remove mod" else "Make mod")
                            }
                        }
                        if (canManageMembers) {
                            IconButton(
                                onClick = {
                                    performGroupAction(action = {
                                        groupRepository.removeMember(currentGroup.id, memberId)
                                    })
                                },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove member", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                HorizontalDivider()
            }

            if (isAdmin) {
                item {
                    Column(modifier = Modifier.padding(top = 12.dp, bottom = 24.dp)) {
                        Text("Member permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val permissionLabels = listOf(
                            "sendMessages" to "Send messages",
                            "sendMedia" to "Send media",
                            "inviteUsers" to "Invite members",
                            "pinMessages" to "Pin messages",
                            "manageMembers" to "Manage members"
                        )
                        permissionLabels.forEach { (key, label) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = currentGroup.permissions[key] ?: false,
                                    onCheckedChange = { enabled ->
                                        val updatedPermissions = currentGroup.permissions + (key to enabled)
                                        performGroupAction(
                                            action = { groupRepository.updatePermissions(currentGroup.id, updatedPermissions) },
                                            onSuccess = {
                                                currentGroup = currentGroup.copy(permissions = updatedPermissions)
                                                onGroupChanged(currentGroup)
                                            }
                                        )
                                    },
                                    enabled = !isBusy
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    Spacer(Modifier.height(16.dp))
                    Text("Only the group owner can change member roles and permissions.")
                }
            }
        }
    }
}
