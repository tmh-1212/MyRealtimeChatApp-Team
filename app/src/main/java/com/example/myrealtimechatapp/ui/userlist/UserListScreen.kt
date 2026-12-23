package com.example.myrealtimechatapp.ui.userlist

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.myrealtimechatapp.model.ChatGroup
import com.example.myrealtimechatapp.model.User
import com.example.myrealtimechatapp.ui.chat.TelegramBlue
import com.example.myrealtimechatapp.util.LanguageManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserListScreen(
    onUserSelected: (User) -> Unit,
    onGroupSelected: (ChatGroup) -> Unit,
    onCreateGroupClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: UserListViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val languageManager = LanguageManager(context)
    val currentLanguage by languageManager.currentLanguage.collectAsState()

    val activeChats by viewModel.activeChats.collectAsState()
    val allUsers by viewModel.users.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val myProfile by viewModel.myProfile.collectAsState()
    val discoveredContacts by viewModel.discoveredContacts.collectAsState()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var showSearchField by remember { mutableStateOf(false) }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var contactInputText by remember { mutableStateOf("") }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.syncDeviceContacts(context)
            Toast.makeText(context, "✅ Synced Contacts", Toast.LENGTH_SHORT).show()
        }
    }

    val publicChatRoom = User(
        id = "public_global_room",
        email = "public@chat.com",
        displayName = languageManager.getString("public_room_title", currentLanguage)
    )

    if (showAddContactDialog) {
        AlertDialog(
            onDismissRequest = { showAddContactDialog = false },
            title = { Text(languageManager.getString("add_contact_dialog_title", currentLanguage)) },
            text = {
                Column {
                    Text(
                        text = languageManager.getString("add_contact_prompt", currentLanguage),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = contactInputText,
                        onValueChange = { contactInputText = it },
                        label = { Text("@username / Phone / Email") },
                        leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null, tint = TelegramBlue) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (contactInputText.isNotBlank()) {
                            val query = contactInputText.trim()
                            showAddContactDialog = false
                            contactInputText = ""
                            viewModel.addContactByQuery(
                                query = query,
                                onSuccess = { user ->
                                    onUserSelected(user)
                                },
                                onError = { err ->
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    },
                    enabled = contactInputText.isNotBlank()
                ) {
                    Text(languageManager.getString("add_and_chat", currentLanguage))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddContactDialog = false }) {
                    Text(languageManager.getString("cancel", currentLanguage))
                }
            }
        )
    }

    // Telegram Side Navigation Drawer
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = if (isDark) Color(0xFF17212B) else Color.White
            ) {
                // Telegram Drawer User Profile Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TelegramBlue)
                        .padding(20.dp)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!myProfile?.avatarUrl.isNullOrEmpty()) {
                                AsyncImage(
                                    model = myProfile?.avatarUrl,
                                    contentDescription = "Avatar",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        val headerUsername = if (!myProfile?.username.isNullOrEmpty()) {
                            if (myProfile?.username!!.startsWith("@")) myProfile?.username!! else "@${myProfile?.username!!}"
                        } else if (!myProfile?.displayName.isNullOrEmpty()) {
                            "@${myProfile?.displayName?.lowercase()?.replace("\\s+".toRegex(), "")}"
                        } else "User"

                        Text(
                            text = headerUsername,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = myProfile?.displayName?.ifEmpty { myProfile?.email?.substringBefore("@") } ?: "User",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                NavigationDrawerItem(
                    label = { Text("👤 ${languageManager.getString("my_profile", currentLanguage)}", fontWeight = FontWeight.SemiBold) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onProfileClick()
                    }
                )

                NavigationDrawerItem(
                    label = { Text("👥 ${languageManager.getString("new_group", currentLanguage)}", fontWeight = FontWeight.SemiBold) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onCreateGroupClick()
                    }
                )

                NavigationDrawerItem(
                    label = { Text(languageManager.getString("sync_contacts_btn", currentLanguage), fontWeight = FontWeight.SemiBold) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED

                        if (hasPermission) {
                            viewModel.syncDeviceContacts(context)
                            Toast.makeText(context, "✅ Synced Contacts", Toast.LENGTH_SHORT).show()
                        } else {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    }
                )

                NavigationDrawerItem(
                    label = { Text("⚙️ ${languageManager.getString("settings", currentLanguage)}", fontWeight = FontWeight.SemiBold) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onSettingsClick()
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                NavigationDrawerItem(
                    label = { Text("🚪 ${languageManager.getString("sign_out", currentLanguage)}", color = Color.Red, fontWeight = FontWeight.Bold) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onSignOut()
                    }
                )
            }
        }
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        if (showSearchField) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = viewModel::onSearchQueryChanged,
                                placeholder = { Text(languageManager.getString("search_placeholder", currentLanguage), color = Color.White.copy(alpha = 0.7f)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaultsColors()
                            )
                        } else {
                            Text(
                                text = languageManager.getString("app_title", currentLanguage),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Menu",
                                tint = Color.White
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSearchField = !showSearchField }) {
                            Icon(
                                imageVector = if (showSearchField) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "Search",
                                tint = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (isDark) Color(0xFF1F2936) else TelegramBlue,
                        titleContentColor = Color.White
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAddContactDialog = true },
                    containerColor = TelegramBlue,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Contact"
                    )
                }
            }
        ) { innerPadding ->
            val displayUsers = if (searchQuery.isNotBlank()) allUsers else activeChats

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Telegram Public Global Chat Row
                item {
                    TelegramChatRow(
                        title = languageManager.getString("public_room_title", currentLanguage),
                        subtitle = languageManager.getString("public_room_subtitle", currentLanguage),
                        iconVector = Icons.Default.Group,
                        isPublic = true,
                        onClick = { onUserSelected(publicChatRoom) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                }

                if (groups.isNotEmpty()) {
                    item {
                        Text(
                            text = languageManager.getString("your_groups", currentLanguage),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TelegramBlue,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                        )
                    }

                    if (searchQuery.isBlank() && discoveredContacts.isNotEmpty()) {
                        item {
                            Text(
                                text = "Contacts on Habesha Chat",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TelegramBlue,
                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                            )
                        }

                        items(discoveredContacts, key = { "discovered_${it.user.id}" }) { contact ->
                            TelegramChatRow(
                                title = contact.user.displayName.ifEmpty { contact.contactName },
                                subtitle = listOf(
                                    contact.user.username.takeIf { it.isNotBlank() },
                                    contact.user.bio.takeIf { it.isNotBlank() },
                                    contact.user.phoneNumber.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                avatarUrl = contact.user.avatarUrl,
                                iconVector = Icons.Default.Person,
                                onClick = {
                                    viewModel.addActiveUser(contact.user)
                                    onUserSelected(contact.user)
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        }
                    }

                    items(groups, key = { "group_${it.id}" }) { group ->
                        TelegramChatRow(
                            title = group.name,
                            subtitle = group.description.ifEmpty { "${group.memberIds.size} members" },
                            iconVector = Icons.Default.Groups,
                            onClick = { onGroupSelected(group) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    }
                }

                item {
                    Text(
                        text = if (searchQuery.isNotBlank()) "Search Results:" else "Active Chats:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TelegramBlue,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                    )
                }

                if (displayUsers.isEmpty()) {
                    item {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching registered users found." else "No active chats yet. Click ➕ to add a contact by @username, phone, or email!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(displayUsers, key = { it.id }) { user ->
                        val displayTitle = if (user.displayName.isNotEmpty()) {
                            user.displayName
                        } else if (user.username.isNotEmpty()) {
                            if (user.username.startsWith("@")) user.username else "@${user.username}"
                        } else if (user.phoneNumber.isNotEmpty()) {
                            user.phoneNumber
                        } else {
                            user.email.substringBefore("@")
                        }
                        val userSubtitle = listOf(
                            user.username.takeIf { it.isNotBlank() },
                            user.bio.takeIf { it.isNotBlank() },
                            user.phoneNumber.takeIf { it.isNotBlank() }
                        ).joinToString(" · ").ifBlank { user.email }

                        TelegramChatRow(
                            title = displayTitle,
                            subtitle = userSubtitle,
                            avatarUrl = user.avatarUrl,
                            iconVector = Icons.Default.Person,
                            onClick = {
                                viewModel.addActiveUser(user)
                                onUserSelected(user)
                            },
                            onDeleteClick = {
                                viewModel.removeActiveUser(user.id)
                                Toast.makeText(context, "🗑 Removed chat", Toast.LENGTH_SHORT).show()
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    }
                }
            }
        }
    }
}

@Composable
fun OutlinedTextFieldDefaultsColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Color.White,
    unfocusedBorderColor = Color.White.copy(alpha = 0.7f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TelegramChatRow(
    title: String,
    subtitle: String,
    avatarUrl: String? = null,
    iconVector: ImageVector,
    isPublic: Boolean = false,
    onClick: () -> Unit,
    onDeleteClick: (() -> Unit)? = null
) {
    var showMenu by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        if (onDeleteClick != null) {
                            showMenu = true
                        }
                    }
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(if (isPublic) TelegramBlue else MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (!avatarUrl.isNullOrEmpty()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = "Avatar",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = if (isPublic) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("🗑 Remove Chat") },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) },
                onClick = {
                    showMenu = false
                    onDeleteClick?.invoke()
                }
            )
        }
    }
}
