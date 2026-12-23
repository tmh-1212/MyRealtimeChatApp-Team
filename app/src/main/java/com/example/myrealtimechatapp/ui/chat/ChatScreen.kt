
package com.example.myrealtimechatapp.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myrealtimechatapp.model.CallType
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.ui.userlist.UserListViewModel
import com.example.myrealtimechatapp.util.AudioPlayer
import com.example.myrealtimechatapp.util.AudioRecorder
import com.example.myrealtimechatapp.util.NetworkMonitor
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    recipientId: String,
    recipientName: String,
    onCallClick: (CallType) -> Unit = {},
    onBackClick: () -> Unit = {},
    onSignOut: () -> Unit = {},
    viewModel: ChatViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()

    // User list ViewModel for forwarding recipients
    val userListViewModel: UserListViewModel = viewModel()

    val forwardUsers by userListViewModel.users.collectAsState()
    val forwardGroups by userListViewModel.groups.collectAsState()

    val messages by viewModel.messages.collectAsState()
    val recipientOnlineStatus by viewModel.recipientOnlineStatus.collectAsState()
    val isChatMuted by viewModel.isChatMuted.collectAsState()
    val inputText by viewModel.inputText.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val recordingSeconds by viewModel.recordingSeconds.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val isOtherUserTyping by viewModel.isOtherUserTyping.collectAsState()
    val editingMessage by viewModel.editingMessage.collectAsState()
    val replyingMessage by viewModel.replyingMessage.collectAsState()

    val listState = rememberLazyListState()

    var showPaymentModal by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var deleteSentForEveryone by remember { mutableStateOf(false) }
    var showDeleteSentTextDialog by remember { mutableStateOf(false) }
    var showDeleteChatDialog by remember { mutableStateOf(false) }

    // Forward message states
    var selectedForwardMessage by remember {
        mutableStateOf<ChatMessage?>(null)
    }

    var showForwardDialog by remember {
        mutableStateOf(false)
    }

    var selectedForwardRecipientIds by remember {
        mutableStateOf(setOf<String>())
    }

    var forwardSearchQuery by remember {
        mutableStateOf("")
    }

    val isNetworkConnected by remember {
        NetworkMonitor.observeNetwork(context)
    }.collectAsState(initial = true)

    val audioRecorder = remember { AudioRecorder(context) }
    val audioPlayer = remember { AudioPlayer(context) }
    var currentRecordFile by remember { mutableStateOf<File?>(null) }

    val chatWallpaperBg = if (isDark) TelegramDarkBg else TelegramLightBg
    val dotColor = if (isDark) {
        Color.White.copy(alpha = 0.03f)
    } else {
        Color.Black.copy(alpha = 0.03f)
    }

    val formattedRecipientName = remember(recipientName) {
        if (recipientName.length == 10 && recipientName.all { it.isDigit() }) {
            "${recipientName.substring(0, 4)} ${recipientName.substring(4, 7)} ${recipientName.substring(7)}"
        } else {
            recipientName
        }
    }

    LaunchedEffect(recipientId) {
        viewModel.setRecipient(recipientId)
    }

    // Image Picker Launcher
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { viewModel.sendImageUri(context, it) }
    }

    // Audio Permission Launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            val file = File(
                context.cacheDir,
                "voice_${System.currentTimeMillis()}.m4a"
            )
            currentRecordFile = file
            viewModel.setRecordingState(true)
            audioRecorder.startRecording(file)
        }
    }

    val currentIsRecording = rememberUpdatedState(isRecording)

    DisposableEffect(Unit) {
        onDispose {
            audioPlayer.stopAudio()

            if (currentIsRecording.value) {
                audioRecorder.stopRecording()
            }
        }
    }

    // Scroll to latest message
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size - 1)
        }
    }

    // Payment Modal
    if (showPaymentModal) {
        PaymentModal(
            recipientName = recipientName,
            onDismiss = {
                showPaymentModal = false
            },
            onSendPayment = { amount, provider, txId ->
                viewModel.sendPayment(
                    amount,
                    provider.displayName,
                    txId
                )
            }
        )
    }

    // Contact Picker
    if (showContactPicker) {
        ContactPickerDialog(
            onDismiss = {
                showContactPicker = false
            },
            onContactSelected = { name, phone ->
                viewModel.sendContact(name, phone)
            }
        )
    }

    // Forward Message Dialog
    if (showForwardDialog && selectedForwardMessage != null) {

        val filteredForwardUsers = forwardUsers.filter { user ->
            user.id != viewModel.currentUserId &&
                    user.id != recipientId &&
                    (
                            user.displayName.contains(
                                forwardSearchQuery,
                                ignoreCase = true
                            ) ||
                                    user.username.contains(
                                        forwardSearchQuery,
                                        ignoreCase = true
                                    ) ||
                                    user.email.contains(
                                        forwardSearchQuery,
                                        ignoreCase = true
                                    )
                            )
        }

        val filteredForwardGroups = forwardGroups.filter { group ->
            group.id != recipientId &&
                    (
                            group.name.contains(
                                forwardSearchQuery,
                                ignoreCase = true
                            ) ||
                                    group.description.contains(
                                        forwardSearchQuery,
                                        ignoreCase = true
                                    )
                            )
        }

        AlertDialog(
            onDismissRequest = {
                showForwardDialog = false
                selectedForwardMessage = null
                selectedForwardRecipientIds = emptySet()
                forwardSearchQuery = ""
            },
            title = {
                Text(
                    text = "Forward Message",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Select people or groups",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = forwardSearchQuery,
                        onValueChange = {
                            forwardSearchQuery = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text("Search people or groups...")
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search"
                            )
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Selected: ${selectedForwardRecipientIds.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TelegramBlue
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 350.dp)
                            .verticalScroll(rememberScrollState())
                    ) {

                        // Users section
                        if (filteredForwardUsers.isNotEmpty()) {
                            Text(
                                text = "People",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(
                                    vertical = 8.dp
                                )
                            )

                            filteredForwardUsers.forEach { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = selectedForwardRecipientIds.contains(
                                            user.id
                                        ),
                                        onCheckedChange = { checked ->
                                            selectedForwardRecipientIds =
                                                if (checked) {
                                                    selectedForwardRecipientIds + user.id
                                                } else {
                                                    selectedForwardRecipientIds - user.id
                                                }
                                        }
                                    )

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 6.dp)
                                    ) {
                                        Text(
                                            text = user.displayName.ifBlank {
                                                user.username.ifBlank {
                                                    user.email
                                                }
                                            },
                                            fontWeight = FontWeight.Medium
                                        )

                                        if (user.username.isNotBlank()) {
                                            Text(
                                                text = "@${user.username}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Groups section
                        if (filteredForwardGroups.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "Groups",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(
                                    vertical = 8.dp
                                )
                            )

                            filteredForwardGroups.forEach { group ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = selectedForwardRecipientIds.contains(
                                            group.id
                                        ),
                                        onCheckedChange = { checked ->
                                            selectedForwardRecipientIds =
                                                if (checked) {
                                                    selectedForwardRecipientIds + group.id
                                                } else {
                                                    selectedForwardRecipientIds - group.id
                                                }
                                        }
                                    )

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 6.dp)
                                    ) {
                                        Text(
                                            text = group.name,
                                            fontWeight = FontWeight.Medium
                                        )

                                        Text(
                                            text = "Group",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (
                            filteredForwardUsers.isEmpty() &&
                            filteredForwardGroups.isEmpty()
                        ) {
                            Text(
                                text = "No people or groups found.",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedForwardRecipientIds.isNotEmpty(),
                    onClick = {
                        val messageToForward = selectedForwardMessage
                        val recipients = selectedForwardRecipientIds.toList()

                        if (messageToForward != null && recipients.isNotEmpty()) {
                            viewModel.forwardMessage(
                                messageToForward,
                                recipients
                            )

                            Toast.makeText(
                                context,
                                "Forwarding message...",
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        showForwardDialog = false
                        selectedForwardMessage = null
                        selectedForwardRecipientIds = emptySet()
                        forwardSearchQuery = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelegramBlue
                    )
                ) {
                    Text("Forward Message")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showForwardDialog = false
                        selectedForwardMessage = null
                        selectedForwardRecipientIds = emptySet()
                        forwardSearchQuery = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Clear History Dialog
    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = {
                showClearHistoryDialog = false
                deleteSentForEveryone = false
            },
            title = {
                Text("Clear Chat History")
            },
            text = {
                Column {
                    Text(
                        "Are you sure you want to clear all messages in this chat from your history?"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = deleteSentForEveryone,
                            onCheckedChange = {
                                deleteSentForEveryone = it
                            }
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = "Also delete my sent messages for everyone",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val alsoDeleteRemote = deleteSentForEveryone

                        showClearHistoryDialog = false
                        deleteSentForEveryone = false

                        viewModel.clearChatHistory(
                            deleteSentForEveryone = alsoDeleteRemote
                        ) {
                            Toast.makeText(
                                context,
                                "Chat history cleared",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    )
                ) {
                    Text("Clear History")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showClearHistoryDialog = false
                        deleteSentForEveryone = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Sent Text Dialog
    if (showDeleteSentTextDialog) {
        AlertDialog(
            onDismissRequest = {
                showDeleteSentTextDialog = false
            },
            title = {
                Text("Delete Sent Text History")
            },
            text = {
                Text(
                    "Delete all text messages you sent in this conversation? They will be marked as deleted for everyone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteSentTextDialog = false

                        viewModel.deleteSentTextInCurrentChat {
                            Toast.makeText(
                                context,
                                "Sent text messages deleted",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    )
                ) {
                    Text("Delete Sent Text")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteSentTextDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Chat Dialog
    if (showDeleteChatDialog) {
        AlertDialog(
            onDismissRequest = {
                showDeleteChatDialog = false
            },
            title = {
                Text("Delete Chat")
            },
            text = {
                Text(
                    "Clear this chat history and remove it from your active chats?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteChatDialog = false

                        viewModel.deleteChat {
                            Toast.makeText(
                                context,
                                "Chat deleted",
                                Toast.LENGTH_SHORT
                            ).show()

                            onBackClick()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    )
                ) {
                    Text("Delete Chat")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteChatDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val filteredMessages = remember(messages, chatSearchQuery) {
        if (chatSearchQuery.isBlank()) {
            messages
        } else {
            messages.filter {
                it.text.contains(
                    chatSearchQuery,
                    ignoreCase = true
                )
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),

        topBar = {
            TopAppBar(
                title = {
                    if (showInChatSearch) {
                        OutlinedTextField(
                            value = chatSearchQuery,
                            onValueChange = {
                                chatSearchQuery = it
                            },
                            placeholder = {
                                Text(
                                    "Search in chat...",
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.7f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Color.White.copy(alpha = 0.2f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column {
                                Text(
                                    text = formattedRecipientName.ifEmpty {
                                        "Telegram Chat"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Text(
                                    text = if (isOtherUserTyping) {
                                        "✍️ typing..."
                                    } else {
                                        recipientOnlineStatus
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    ),
                                    color = if (
                                        recipientOnlineStatus.contains("online")
                                    ) {
                                        Color(0xFF4CAF50)
                                    } else {
                                        Color.White.copy(alpha = 0.85f)
                                    }
                                )
                            }
                        }
                    }
                },

                navigationIcon = {
                    IconButton(
                        onClick = onBackClick
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },

                actions = {
                    IconButton(
                        onClick = {
                            showInChatSearch = !showInChatSearch

                            if (!showInChatSearch) {
                                chatSearchQuery = ""
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (showInChatSearch) {
                                Icons.Default.Close
                            } else {
                                Icons.Default.Search
                            },
                            contentDescription = "Search Chat",
                            tint = Color.White
                        )
                    }

                    if (
                        !recipientId.startsWith("group_") &&
                        recipientId != "public_global_room"
                    ) {
                        IconButton(
                            onClick = {
                                onCallClick(CallType.AUDIO)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "Voice Call",
                                tint = Color.White
                            )
                        }

                        IconButton(
                            onClick = {
                                onCallClick(CallType.VIDEO)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = "Video Call",
                                tint = Color.White
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = {
                                showMoreMenu = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = Color.White
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = {
                                showMoreMenu = false
                            }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isChatMuted) "Unmute" else "Mute"
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isChatMuted) {
                                            Icons.Default.Notifications
                                        } else {
                                            Icons.Default.NotificationsOff
                                        },
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.toggleChatMuted()

                                    Toast.makeText(
                                        context,
                                        if (isChatMuted) {
                                            "Notifications unmuted"
                                        } else {
                                            "Notifications muted"
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )

                            DropdownMenuItem(
                                text = {
                                    Text("Search")
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showInChatSearch = true
                                }
                            )

                            DropdownMenuItem(
                                text = {
                                    Text("Clear History")
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.CleaningServices,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showClearHistoryDialog = true
                                }
                            )

                            DropdownMenuItem(
                                text = {
                                    Text("Delete My Sent Text")
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.DeleteSweep,
                                        contentDescription = null,
                                        tint = Color.Red
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteSentTextDialog = true
                                }
                            )

                            DropdownMenuItem(
                                text = {
                                    Text("Delete Chat")
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = Color.Red
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteChatDialog = true
                                }
                            )
                        }
                    }
                },

                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TelegramBlue,
                    titleContentColor = Color.White
                )
            )
        },

        bottomBar = {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                if (editingMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isDark) {
                                    Color(0xFF182533)
                                } else {
                                    Color(0xFFE3F2FD)
                                }
                            )
                            .padding(
                                horizontal = 16.dp,
                                vertical = 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "✏️ Editing message...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelegramBlue,
                            modifier = Modifier.weight(1f)
                        )

                        IconButton(
                            onClick = {
                                viewModel.cancelEditing()
                            }
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cancel Edit"
                            )
                        }
                    }
                } else if (replyingMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isDark) {
                                    Color(0xFF182533)
                                } else {
                                    Color(0xFFE3F2FD)
                                }
                            )
                            .padding(
                                horizontal = 16.dp,
                                vertical = 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "↩️ Reply to ${replyingMessage?.senderName}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TelegramBlue
                            )

                            Text(
                                text = replyingMessage?.text ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = {
                                viewModel.cancelReply()
                            }
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cancel Reply"
                            )
                        }
                    }
                }

                ChatInputBar(
                    text = inputText,
                    isRecording = isRecording,
                    recordingSeconds = recordingSeconds,
                    isUploading = isUploading,
                    onTextChanged = viewModel::onInputTextChanged,
                    onSendClicked = viewModel::sendMessage,

                    onImageClicked = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },

                    onDocumentClicked = {
                        Toast.makeText(
                            context,
                            "📄 Document attachment supported",
                            Toast.LENGTH_SHORT
                        ).show()
                    },

                    onContactClicked = {
                        showContactPicker = true
                    },

                    onPaymentClicked = {
                        showPaymentModal = true
                    },

                    onEmojiSelected = { emoji ->
                        viewModel.onInputTextChanged(
                            inputText + emoji
                        )
                    },

                    onGifSelected = { gifUrl ->
                        viewModel.sendGif(gifUrl)
                    },

                    onStickerSelected = { stickerUrl ->
                        viewModel.sendSticker(stickerUrl)
                    },

                    onRecordToggle = {
                        if (isRecording) {
                            viewModel.setRecordingState(false)
                            audioRecorder.stopRecording()

                            currentRecordFile?.let { file ->
                                if (file.exists() && file.length() > 0) {
                                    viewModel.sendAudioFile(file)
                                }
                            }
                        } else {
                            val hasPermission =
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED

                            val file = File(
                                context.cacheDir,
                                "voice_${System.currentTimeMillis()}.m4a"
                            )

                            currentRecordFile = file

                            if (hasPermission) {
                                viewModel.setRecordingState(true)
                                audioRecorder.startRecording(file)
                            } else {
                                permissionLauncher.launch(
                                    Manifest.permission.RECORD_AUDIO
                                )
                            }
                        }
                    }
                )
            }
        },

        content = { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(chatWallpaperBg)
            ) {
                // Telegram Subtle Pattern Wallpaper
                Canvas(
                    modifier = Modifier.fillMaxSize()
                ) {
                    val step = 40.dp.toPx()

                    for (x in 0..size.width.toInt() step step.toInt()) {
                        for (y in 0..size.height.toInt() step step.toInt()) {
                            drawCircle(
                                color = dotColor,
                                radius = 2.dp.toPx(),
                                center = Offset(
                                    x.toFloat(),
                                    y.toFloat()
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Offline Network Status Banner
                    AnimatedVisibility(
                        visible = !isNetworkConnected,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFD32F2F))
                                .padding(
                                    vertical = 8.dp,
                                    horizontal = 16.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "📡 የኢንተርኔት ግንኙነት ተቋርጧል... በመጠበቅ ላይ (Waiting for network)",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 4.dp)
                    ) {
                        itemsIndexed(
                            filteredMessages,
                            key = { _, msg -> msg.id }
                        ) { index, message ->

                            val nextMessage =
                                filteredMessages.getOrNull(index + 1)

                            val isLastInGroup =
                                nextMessage == null ||
                                        nextMessage.senderId != message.senderId

                            MessageBubble(
                                message = message,
                                isMine = message.senderId == viewModel.currentUserId,
                                audioPlayer = audioPlayer,
                                isGroupChat = recipientId.startsWith("group_"),
                                showAvatar = isLastInGroup,
                                currentUserId = viewModel.currentUserId,

                                onReplyClick = {
                                    viewModel.startReply(it)
                                },

                                onEditClick = {
                                    viewModel.startEditing(it)
                                },

                                onDeleteClick = {
                                    viewModel.deleteMessage(it.id)
                                },

                                // Forward message callback
                                onForwardClick = { messageToForward ->
                                    selectedForwardMessage = messageToForward
                                    selectedForwardRecipientIds = emptySet()
                                    forwardSearchQuery = ""
                                    showForwardDialog = true
                                },

                                onReactionSelected = { emoji ->
                                    viewModel.toggleReaction(
                                        message.id,
                                        emoji
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    )
}
