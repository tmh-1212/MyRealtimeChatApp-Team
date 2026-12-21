package com.example.myrealtimechatapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myrealtimechatapp.data.CallRepositoryImpl
import com.example.myrealtimechatapp.data.DeviceSession
import com.example.myrealtimechatapp.data.SessionRepositoryImpl
import com.example.myrealtimechatapp.model.CallSession
import com.example.myrealtimechatapp.model.CallStatus
import com.example.myrealtimechatapp.model.CallType
import com.example.myrealtimechatapp.model.ChatGroup
import com.example.myrealtimechatapp.model.User
import com.example.myrealtimechatapp.ui.auth.AuthScreen
import com.example.myrealtimechatapp.ui.auth.AuthViewModel
import com.example.myrealtimechatapp.ui.call.CallActivity
import com.example.myrealtimechatapp.ui.chat.ChatScreen
import com.example.myrealtimechatapp.ui.group.CreateGroupScreen
import com.example.myrealtimechatapp.ui.group.GroupManagementScreen
import com.example.myrealtimechatapp.ui.profile.ProfileScreen
import com.example.myrealtimechatapp.ui.settings.SettingsScreen
import com.example.myrealtimechatapp.ui.settings.SettingsViewModel
import com.example.myrealtimechatapp.ui.theme.MyRealtimeChatAppTheme
import com.example.myrealtimechatapp.ui.userlist.UserListScreen
import com.example.myrealtimechatapp.ui.discovery.DiscoveryScreen
import com.example.myrealtimechatapp.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.UUID
private fun getFingerprint(input: String): String {
    if (input.isEmpty()) return "empty"
    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(input.toByteArray(Charsets.UTF_8))
        hash.take(8).joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        "anon"
    }
}

private sealed class PendingCallAction {
    data class StartCall(
        val targetUser: User,
        val callType: CallType,
        val chatRoomId: String,
        val myId: String,
        val myName: String
    ) : PendingCallAction()

    data class AnswerCall(
        val incomingCall: CallSession
    ) : PendingCallAction()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsViewModel: SettingsViewModel = viewModel()
            val currentTheme by settingsViewModel.currentTheme.collectAsState()

            MyRealtimeChatAppTheme(themeMode = currentTheme) {
                MainContent(settingsViewModel = settingsViewModel)
            }
        }
    }
}

@Composable
fun MainContent(
    authViewModel: AuthViewModel = viewModel(),
    settingsViewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val currentUser by authViewModel.currentUser.collectAsState()
    val isUserLoggedIn by authViewModel.isUserLoggedIn.collectAsState()
    val sessionRepository = remember { SessionRepositoryImpl() }

    LaunchedEffect(currentUser?.uid) {
        val userId = currentUser?.uid ?: return@LaunchedEffect
        val sessionId = SessionRepositoryImpl.currentSessionId(context)
        try {
            sessionRepository.registerSession(
                DeviceSession(
                    sessionId = sessionId,
                    userId = userId,
                    deviceName = SessionRepositoryImpl.currentDeviceName()
                )
            )
            sessionRepository.getSessions(userId).collect { sessions ->
                if (sessions.none { it.sessionId == sessionId }) {
                    Toast.makeText(context, "This device session was revoked.", Toast.LENGTH_LONG).show()
                    authViewModel.signOut()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("MainActivity", "Could not verify this device session.", e)
        }
    }

    LaunchedEffect(Unit) {
        val activity = context as? ComponentActivity
        val uri = activity?.intent?.data
        if (uri != null) {
            val target = uri.lastPathSegment ?: uri.host
            Toast.makeText(context, "Opened ${uri.host}: $target", Toast.LENGTH_LONG).show()
        }
    }

    var selectedUser by remember { mutableStateOf<User?>(null) }
    var selectedGroup by remember { mutableStateOf<ChatGroup?>(null) }
    var isEditingProfile by remember { mutableStateOf(false) }
    var isCreatingGroup by remember { mutableStateOf(false) }
    var isManagingGroup by remember { mutableStateOf(false) }
    var isViewingSettings by remember { mutableStateOf(false) }
    var isDiscovering by remember { mutableStateOf(false) }

    val incomingCallState = remember { mutableStateOf<CallSession?>(null) }
    var pendingCallActionState by remember { mutableStateOf<PendingCallAction?>(null) }
    var isAnsweringCallProcessing by remember { mutableStateOf(false) }

    // Camera & Audio Permission Launcher with strict result handling
    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsMap ->
        val action = pendingCallActionState
        pendingCallActionState = null

        if (action == null) return@rememberLauncherForActivityResult

        val isVideo = when (action) {
            is PendingCallAction.StartCall -> action.callType == CallType.VIDEO
            is PendingCallAction.AnswerCall -> action.incomingCall.callType == CallType.VIDEO
        }

        val hasAudio = permissionsMap[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCamera = if (isVideo) {
            permissionsMap[Manifest.permission.CAMERA] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        } else true

        if (hasAudio && hasCamera) {
            when (action) {
                is PendingCallAction.StartCall -> {
                    val newCallId = UUID.randomUUID().toString()
                    CoroutineScope(Dispatchers.Main).launch {
                        try {
                            val repository = CallRepositoryImpl()
                            repository.startCall(
                                CallSession(
                                    callId = newCallId,
                                    chatRoomId = action.chatRoomId,
                                    callerId = action.myId,
                                    callerName = action.myName,
                                    receiverId = action.targetUser.id,
                                    receiverName = action.targetUser.displayName.ifEmpty { action.targetUser.email.substringBefore("@") },
                                    callType = action.callType,
                                    status = CallStatus.CALLING
                                )
                            )

                            CallActivity.start(
                                context = context,
                                recipientName = action.targetUser.displayName.ifEmpty { action.targetUser.email.substringBefore("@") },
                                roomName = action.chatRoomId,
                                isVideoCall = action.callType == CallType.VIDEO,
                                callId = newCallId,
                                isCaller = true
                            )
                        } catch (e: Exception) {
                            Log.e("MainActivity", "Failed to start call: ${e.message}", e)
                            Toast.makeText(context, "Failed to start call. Check your connection.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                is PendingCallAction.AnswerCall -> {
                    CoroutineScope(Dispatchers.Main).launch {
                        try {
                            val repository = CallRepositoryImpl()
                            val accepted = repository.acceptCall(action.incomingCall.callId)
                            if (accepted) {
                                CallActivity.start(
                                    context = context,
                                    recipientName = action.incomingCall.callerName,
                                    roomName = action.incomingCall.chatRoomId,
                                    isVideoCall = action.incomingCall.callType == CallType.VIDEO,
                                    callId = action.incomingCall.callId,
                                    isCaller = false
                                )
                            } else {
                                Toast.makeText(context, "Call was canceled or already ended.", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Log.e("MainActivity", "Failed to accept call: ${e.message}", e)
                            Toast.makeText(context, "Failed to accept call. Please try again.", Toast.LENGTH_SHORT).show()
                        } finally {
                            isAnsweringCallProcessing = false
                        }
                    }
                }
            }
        } else {
            isAnsweringCallProcessing = false
            Log.w("MainActivity", "Required permissions denied for call.")

            // Restore incoming call dialog if Answer action was denied
            if (action is PendingCallAction.AnswerCall) {
                incomingCallState.value = action.incomingCall
            }

            // Show accurate permission message
            val toastMessage = if (isVideo) {
                "Camera and Microphone permissions are required to accept video call."
            } else {
                "Microphone permission is required to accept audio call."
            }
            Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(currentUser) {
        val user = currentUser
        if (user != null) {
            Log.d("MainActivityDiag", "1. LaunchedEffect(currentUser): Collector started for userHash=${getFingerprint(user.uid)}")

            // Request Notification permission
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    val hasPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasPermission) {
                        callPermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // Listen for incoming calls with UID, Email, and Phone Number matching
            CallRepositoryImpl().getIncomingCallsFlow(
                currentUserId = user.uid,
                currentEmail = user.email ?: "",
                currentPhone = user.phoneNumber ?: ""
            ).collect { session ->
                Log.d("MainActivityDiag", "2. Flow collected session: callIdHash=${session?.callId?.let { getFingerprint(it) } ?: "null"}")
                incomingCallState.value = session
                if (session != null) {
                    NotificationHelper.playRingtone(context)
                    NotificationHelper.sendIncomingCallNotification(context, session.callerName)
                } else {
                    NotificationHelper.cancelCallNotification(context)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            NotificationHelper.cancelCallNotification(context)
        }
    }

    // Incoming Call Dialog
    val incomingCall = incomingCallState.value
    LaunchedEffect(incomingCall?.callId) {
        Log.d("MainActivityDiag", "3. Compose UI State changed: incomingCallIdHash=${incomingCall?.callId?.let { getFingerprint(it) } ?: "null"}")
    }

    if (incomingCall != null) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("📞 Incoming Call") },
            text = { Text("Incoming call from ${incomingCall.callerName}...") },
            confirmButton = {
                Button(
                    onClick = {
                        if (isAnsweringCallProcessing) return@Button
                        isAnsweringCallProcessing = true

                        NotificationHelper.cancelCallNotification(context)
                        val currentCall = incomingCall
                        incomingCallState.value = null

                        val needsCamera = currentCall.callType == CallType.VIDEO
                        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        val hasCamera = if (needsCamera) ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED else true

                        if (hasAudio && hasCamera) {
                            CoroutineScope(Dispatchers.Main).launch {
                                try {
                                    val repository = CallRepositoryImpl()
                                    val accepted = repository.acceptCall(currentCall.callId)
                                    if (accepted) {
                                        CallActivity.start(
                                            context = context,
                                            recipientName = currentCall.callerName,
                                            roomName = currentCall.chatRoomId,
                                            isVideoCall = currentCall.callType == CallType.VIDEO,
                                            callId = currentCall.callId,
                                            isCaller = false
                                        )
                                    } else {
                                        Toast.makeText(context, "Call was canceled or already ended.", Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    Log.e("MainActivity", "Failed to accept call: ${e.message}", e)
                                    Toast.makeText(context, "Failed to accept call. Please try again.", Toast.LENGTH_SHORT).show()
                                } finally {
                                    isAnsweringCallProcessing = false
                                }
                            }
                        } else {
                            pendingCallActionState = PendingCallAction.AnswerCall(currentCall)
                            val reqPermissions = if (needsCamera) {
                                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                            } else {
                                arrayOf(Manifest.permission.RECORD_AUDIO)
                            }
                            callPermissionLauncher.launch(reqPermissions)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00AA00))
                ) {
                    Text("🟢 Answer")
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        NotificationHelper.cancelCallNotification(context)
                        val currentCall = incomingCall
                        incomingCallState.value = null

                        CoroutineScope(Dispatchers.Main).launch {
                            try {
                                val repository = CallRepositoryImpl()
                                repository.updateCallStatus(currentCall.callId, CallStatus.REJECTED)
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Failed to reject call: ${e.message}", e)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("🔴 Reject")
                }
            }
        )
    }

    // STRICT VERIFICATION CHECK: ONLY ALLOW ENTRY WHEN ISUSERLOGGEDIN IS TRUE!
    val isAuthenticated = isUserLoggedIn && currentUser != null

    if (isAuthenticated) {
        if (isDiscovering) {
            DiscoveryScreen(onBackClick = { isDiscovering = false })
        } else if (isViewingSettings) {
            SettingsScreen(
                onBackClick = { isViewingSettings = false },
                viewModel = settingsViewModel
            )
        } else if (isEditingProfile) {
            ProfileScreen(
                onBackClick = { isEditingProfile = false },
                onSettingsClick = { isViewingSettings = true }
            )
        } else if (isCreatingGroup) {
            CreateGroupScreen(
                onBackClick = { isCreatingGroup = false },
                onGroupCreated = { _ ->
                    isCreatingGroup = false
                }
            )
        } else if (selectedGroup != null && isManagingGroup) {
            GroupManagementScreen(
                group = selectedGroup!!,
                onBackClick = { isManagingGroup = false },
                onGroupChanged = { selectedGroup = it }
            )
        } else if (selectedGroup != null) {
            val group = selectedGroup!!
            ChatScreen(
                recipientId = "group_${group.id}",
                recipientName = "ðŸ‘¥ ${group.name}",
                onManageGroupClick = { isManagingGroup = true },
                onBackClick = { selectedGroup = null },
                onSignOut = {
                    selectedGroup = null
                    authViewModel.signOut()
                }
            )
        } else if (selectedUser == null) {
            UserListScreen(
                onUserSelected = { user -> selectedUser = user },
                onGroupSelected = { group -> selectedGroup = group },
                onCreateGroupClick = { isCreatingGroup = true },
                onProfileClick = { isEditingProfile = true },
                onSettingsClick = { isViewingSettings = true },
                onDiscoverClick = { isDiscovering = true },
                onSignOut = { authViewModel.signOut() }
            )
        } else {
            val targetUser = selectedUser!!
            val myId = currentUser?.uid ?: authViewModel.currentUser.value?.uid ?: return
            val chatRoomId = if (myId < targetUser.id) "${myId}_${targetUser.id}" else "${targetUser.id}_${myId}"

            ChatScreen(
                recipientId = targetUser.id,
                recipientName = targetUser.displayName.ifEmpty { targetUser.email.substringBefore("@") },
                onCallClick = { callType ->
                    val myName = authViewModel.currentUser.value?.email?.substringBefore("@") ?: "áŠ¥áŠ” (Me)"
                    val needsCamera = callType == CallType.VIDEO
                    val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    val hasCamera = if (needsCamera) ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED else true

                    if (hasAudio && hasCamera) {
                        val newCallId = UUID.randomUUID().toString()
                        CoroutineScope(Dispatchers.Main).launch {
                            try {
                                val repository = CallRepositoryImpl()
                                repository.startCall(
                                    CallSession(
                                        callId = newCallId,
                                        chatRoomId = chatRoomId,
                                        callerId = myId,
                                        callerName = myName,
                                        receiverId = targetUser.id,
                                        receiverName = targetUser.displayName.ifEmpty { targetUser.email.substringBefore("@") },
                                        callType = callType,
                                        status = CallStatus.CALLING
                                    )
                                )

                                CallActivity.start(
                                    context = context,
                                    recipientName = targetUser.displayName.ifEmpty { targetUser.email.substringBefore("@") },
                                    roomName = chatRoomId,
                                    isVideoCall = callType == CallType.VIDEO,
                                    callId = newCallId,
                                    isCaller = true
                                )
                            } catch (e: Exception) {
                                Log.e("MainActivity", "Failed to start call: ${e.message}", e)
                                Toast.makeText(context, "Failed to start call. Check your connection.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        pendingCallActionState = PendingCallAction.StartCall(targetUser, callType, chatRoomId, myId, myName)
                        val reqPermissions = if (needsCamera) {
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        } else {
                            arrayOf(Manifest.permission.RECORD_AUDIO)
                        }
                        callPermissionLauncher.launch(reqPermissions)
                    }
                },
                onBackClick = { selectedUser = null },
                onSignOut = {
                    selectedUser = null
                    authViewModel.signOut()
                }
            )
        }
    } else {
        AuthScreen(
            onAuthSuccess = { }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun MainContentPreview() {
    MyRealtimeChatAppTheme {
        MainContent()
    }
}
