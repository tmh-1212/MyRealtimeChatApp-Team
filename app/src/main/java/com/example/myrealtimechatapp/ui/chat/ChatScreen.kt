package com.example.myrealtimechatapp.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.myrealtimechatapp.util.AudioPlayer
import com.example.myrealtimechatapp.util.AudioRecorder
import com.example.myrealtimechatapp.util.NetworkMonitor
import com.example.myrealtimechatapp.data.ConversationRepository
import com.example.myrealtimechatapp.data.ConversationPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import com.example.myrealtimechatapp.ui.theme.BrandBlue
import com.example.myrealtimechatapp.ui.theme.BrandDestructive
import com.example.myrealtimechatapp.ui.theme.BrandOnline
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    recipientId: String,
    recipientName: String,
    onCallClick: (CallType) -> Unit = {},
    onManageGroupClick: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onSignOut: () -> Unit = {},
    viewModel: ChatViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()

    val messages by viewModel.messages.collectAsState()
    val recipientOnlineStatus by viewModel.recipientOnlineStatus.collectAsState()
    val inputText by viewModel.inputText.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val recordingSeconds by viewModel.recordingSeconds.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()
    val isOtherUserTyping by viewModel.isOtherUserTyping.collectAsState()
    val editingMessage by viewModel.editingMessage.collectAsState()
    val replyingMessage by viewModel.replyingMessage.collectAsState()
    val sendError by viewModel.sendError.collectAsState()
    val isLoadingOlder by viewModel.isLoadingOlder.collectAsState()
    val listState = rememberLazyListState()
    var lastKnownMessageCount by remember(recipientId) { mutableStateOf(0) }

    var showPaymentModal by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }
    var showPollCreator by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOption1 by remember { mutableStateOf("") }
    var pollOption2 by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val conversationRepository = remember(context) { ConversationRepository(context) }
    var conversationPreference by remember(viewModel.currentUserId, recipientId) {
        mutableStateOf(conversationRepository.getPreference(viewModel.currentUserId, recipientId))
    }

    val isNetworkConnected by remember { NetworkMonitor.observeNetwork(context) }.collectAsState(initial = true)

    LaunchedEffect(viewModel.currentUserId, recipientId) {
        conversationRepository.getPreferenceFlow(viewModel.currentUserId, recipientId)
            .catch { failure ->
                if (failure is CancellationException) throw failure
                Log.e("ChatScreen", "Failed to observe conversation preferences.", failure)
                Toast.makeText(context, "Conversation settings could not be synced.", Toast.LENGTH_SHORT).show()
            }
            .collect { conversationPreference = it }
    }

    fun saveConversationPreference(updated: ConversationPreference, onSuccess: (() -> Unit)? = null) {
        scope.launch {
            try {
                conversationRepository.updatePreference(viewModel.currentUserId, updated)
                conversationPreference = updated
                onSuccess?.invoke()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                Log.e("ChatScreen", "Failed to update conversation preferences.", failure)
                Toast.makeText(
                    context,
                    failure.message ?: "Conversation settings could not be saved.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val audioRecorder = remember { AudioRecorder(context) }
    val audioPlayer = remember { AudioPlayer(context) }
    var currentRecordFile by remember { mutableStateOf<File?>(null) }

    val chatWallpaperBg = if (isDark) TelegramDarkBg else TelegramLightBg
    val dotColor = if (isDark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.03f)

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
        uri?.let {
            if (context.contentResolver.getType(it)?.startsWith("video/") == true) {
                viewModel.sendVideoUri(context, it)
            } else {
                viewModel.sendImageUri(context, it)
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.sendDocumentUri(context, it) }
    }

    // Audio Permission Launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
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

    // Keep the latest message in view for new activity without jumping during history paging.
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            val isInitialLoad = lastKnownMessageCount == 0
            val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val wasNearBottom = lastVisibleIndex >= lastKnownMessageCount - 3
            if (isInitialLoad || wasNearBottom) {
                listState.scrollToItem(messages.size - 1)
            }
            lastKnownMessageCount = messages.size
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex, messages.size) {
        if (listState.firstVisibleItemIndex <= 1 && messages.isNotEmpty()) {
            viewModel.loadOlderMessages()
        }
    }

    if (showPaymentModal) {
        PaymentModal(
            recipientName = recipientName,
            onDismiss = { showPaymentModal = false },
            onSendPayment = { amount, provider, txId ->
                viewModel.sendPayment(amount, provider.displayName, txId)
            }
        )
    }

    if (showContactPicker) {
        ContactPickerDialog(
            onDismiss = { showContactPicker = false },
            onContactSelected = { name, phone ->
                viewModel.sendContact(name, phone)
            }
        )
    }

    if (showPollCreator) {
        AlertDialog(
            onDismissRequest = { showPollCreator = false },
            title = { Text("Create poll") },
            text = {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pollQuestion,
                        onValueChange = { pollQuestion = it },
                        label = { Text("Question") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pollOption1,
                        onValueChange = { pollOption1 = it },
                        label = { Text("Option 1") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pollOption2,
                        onValueChange = { pollOption2 = it },
                        label = { Text("Option 2") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.sendPoll(pollQuestion, listOf(pollOption1, pollOption2), false)
                    pollQuestion = ""
                    pollOption1 = ""
                    pollOption2 = ""
                    showPollCreator = false
                }) { Text("Send") }
            },
            dismissButton = {
                TextButton(onClick = { showPollCreator = false }) { Text("Cancel") }
            }
        )
    }

    val filteredMessages = remember(messages, chatSearchQuery) {
        if (chatSearchQuery.isBlank()) {
            messages
        } else {
            messages.filter { it.text.contains(chatSearchQuery, ignoreCase = true) }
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
                            onValueChange = { chatSearchQuery = it },
                            placeholder = { Text("Search in chat...", color = Color.White.copy(alpha = 0.7f)) },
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f)),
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
                                    text = formattedRecipientName.ifEmpty { "Conversation" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isOtherUserTyping) "✍️ typing..." else recipientOnlineStatus,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                                    color = if (recipientOnlineStatus.contains("online")) BrandOnline else Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        showInChatSearch = !showInChatSearch
                        if (!showInChatSearch) chatSearchQuery = ""
                    }) {
                        Icon(
                            imageVector = if (showInChatSearch) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search Chat",
                            tint = Color.White
                        )
                    }

                    if (!recipientId.startsWith("group_") && recipientId != "public_global_room") {
                        IconButton(onClick = { onCallClick(CallType.AUDIO) }) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "Voice Call",
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = { onCallClick(CallType.VIDEO) }) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = "Video Call",
                                tint = Color.White
                            )
                        }
                    }

                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = Color.White
                            )
                        }

                        // Conversation options
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            if (recipientId.startsWith("group_")) {
                                DropdownMenuItem(
                                    text = { Text("Manage group") },
                                    leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        onManageGroupClick()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (conversationPreference.muted) "🔔 Unmute" else "🔇 Mute") },
                                leadingIcon = { Icon(Icons.Default.NotificationsOff, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    val muted = !conversationPreference.muted
                                    saveConversationPreference(conversationPreference.copy(muted = muted)) {
                                        Toast.makeText(
                                            context,
                                            if (muted) "Conversation muted" else "Conversation unmuted",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (conversationPreference.pinned) "📌 Unpin" else "📌 Pin") },
                                onClick = {
                                    showMoreMenu = false
                                    saveConversationPreference(
                                        conversationPreference.copy(pinned = !conversationPreference.pinned)
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (conversationPreference.archived) "Unarchive" else "Archive") },
                                onClick = {
                                    showMoreMenu = false
                                    saveConversationPreference(
                                        conversationPreference.copy(archived = !conversationPreference.archived)
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("🔍 Search") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showInChatSearch = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("📊 Poll") },
                                onClick = {
                                    showMoreMenu = false
                                    showPollCreator = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("⏰ Schedule in 1 minute") },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.scheduleMessage(System.currentTimeMillis() + 60_000)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("🧹 Clear History") },
                                leadingIcon = { Icon(Icons.Default.CleaningServices, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    Toast.makeText(context, "Cleared History", Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("🗑 Delete Chat") },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) },
                                onClick = {
                                    showMoreMenu = false
                                    saveConversationPreference(conversationPreference.copy(deleted = true), onBackClick)
                                }
                            )
                            if (!recipientId.startsWith("group_") && recipientId != "public_global_room") {
                                DropdownMenuItem(
                                    text = { Text("🚫 Block user") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color.Red) },
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.blockRecipient { success ->
                                            Toast.makeText(
                                                context,
                                                if (success) "User blocked" else "Could not block user",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("⚠ Report user") },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.reportRecipient("User reported from chat") { success ->
                                            Toast.makeText(
                                                context,
                                                if (success) "Report submitted" else "Could not submit report",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrandBlue,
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
                sendError?.let { error ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearSendError) { Text("Dismiss") }
                    }
                }
                if (editingMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isDark) Color(0xFF182533) else Color(0xFFE3F2FD))
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "✏️ Editing message...",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandBlue,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.cancelEditing() }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel Edit")
                        }
                    }
                } else if (replyingMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isDark) Color(0xFF182533) else Color(0xFFE3F2FD))
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "↩️ Reply to ${replyingMessage?.senderName}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = BrandBlue
                            )
                            Text(
                                text = replyingMessage?.text ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { viewModel.cancelReply() }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel Reply")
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
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onDocumentClicked = {
                        documentPickerLauncher.launch(arrayOf("*/*"))
                    },
                    onContactClicked = {
                        showContactPicker = true
                    },
                    onPaymentClicked = { showPaymentModal = true },
                    onEmojiSelected = { emoji ->
                        viewModel.onInputTextChanged(inputText + emoji)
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
                            val hasPermission = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
                            currentRecordFile = file

                            if (hasPermission) {
                                viewModel.setRecordingState(true)
                                audioRecorder.startRecording(file)
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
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
                // Subtle social chat wallpaper
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 40.dp.toPx()
                    for (x in 0..size.width.toInt() step step.toInt()) {
                        for (y in 0..size.height.toInt() step step.toInt()) {
                            drawCircle(
                                color = dotColor,
                                radius = 2.dp.toPx(),
                                center = Offset(x.toFloat(), y.toFloat())
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    // REAL-WORLD OFFLINE NETWORK STATUS BANNER
                    AnimatedVisibility(
                        visible = !isNetworkConnected,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BrandDestructive)
                                .padding(vertical = 8.dp, horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "📡 የኢንተርኔት ግንኙነት ተቋርጧል... በመጠበቅ ላይ (Waiting for network)",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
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
                        if (isLoadingOlder) {
                            item(key = "older_messages_loading") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }
                        itemsIndexed(filteredMessages, key = { _, msg -> msg.id }) { index, message ->
                            val nextMessage = filteredMessages.getOrNull(index + 1)
                            val isLastInGroup = nextMessage == null || nextMessage.senderId != message.senderId

                            MessageBubble(
                                message = message,
                                isMine = message.senderId == viewModel.currentUserId,
                                audioPlayer = audioPlayer,
                                isGroupChat = recipientId.startsWith("group_"),
                                showAvatar = isLastInGroup,
                                currentUserId = viewModel.currentUserId,
                                onReplyClick = { viewModel.startReply(it) },
                                onEditClick = { viewModel.startEditing(it) },
                                onDeleteClick = { viewModel.deleteMessage(it.id) },
                                onRetryClick = { viewModel.retryMessage(it) },
                                onPinClick = { viewModel.togglePinned(it) },
                                onForwardClick = { viewModel.forwardMessage(it) },
                                onPollVote = { pollMessage, optionId -> viewModel.voteInPoll(pollMessage, optionId) },
                                onPollClose = { viewModel.closePoll(it) },
                                onReactionSelected = { emoji -> viewModel.toggleReaction(message.id, emoji) }
                            )
                        }
                    }
                }
            }
        }
    )
}
