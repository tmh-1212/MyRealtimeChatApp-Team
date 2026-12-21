package com.example.myrealtimechatapp.ui.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import com.example.myrealtimechatapp.data.CallRepositoryImpl
import com.example.myrealtimechatapp.model.CallStatus
import com.example.myrealtimechatapp.ui.theme.MyRealtimeChatAppTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

private val CallBrandBlue = Color(0xFF168ACD)

class CallActivity : ComponentActivity() {

    private var agoraCallEngine: AgoraProductionCallEngine? = null
    private var isVideoCall = true
    private var roomName = "habeshachat"
    private var recipientName = "á‰°áŒ á‰ƒáˆš"
    private var callId = ""
    private var rawRoom = ""
    private val isTerminating = AtomicBoolean(false)
    private val isTokenRefreshInProgress = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        isVideoCall = intent.getBooleanExtra(EXTRA_IS_VIDEO_CALL, true)
        recipientName = intent.getStringExtra(EXTRA_RECIPIENT_NAME) ?: "á‰°áŒ á‰ƒáˆš"
        callId = intent.getStringExtra(EXTRA_CALL_ID) ?: ""
        rawRoom = intent.getStringExtra(EXTRA_ROOM_NAME) ?: "habeshachat"
        val sortedRoom = rawRoom.split("_").sorted().joinToString("_")
        roomName = "room_" + abs(sortedRoom.hashCode())

        // STRICT PERMISSION VERIFICATION: RECORD_AUDIO always required, CAMERA required if isVideoCall == true
        val hasRecordAudioPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCameraPermission = if (isVideoCall) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!hasRecordAudioPermission || !hasCameraPermission) {
            Log.w("CallActivity", "Required permissions (Audio: $hasRecordAudioPermission, Camera: $hasCameraPermission) missing. Finishing activity.")
            Toast.makeText(this, "Required camera/microphone permissions are missing for call", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val engine = AgoraProductionCallEngine(applicationContext)
        agoraCallEngine = engine

        engine.onTokenRefreshRequested = {
            if (!isTerminating.get() &&
                isTokenRefreshInProgress.compareAndSet(false, true)
            ) {
                lifecycleScope.launch {
                    try {
                        val maxRenewAttempts = 3
                        var currentDelay = 1000L
                        var success = false

                        for (attempt in 1..maxRenewAttempts) {
                            if (isTerminating.get() || agoraCallEngine !== engine) {
                                break
                            }

                            try {
                                Log.d("CallActivity", "Requesting refreshed Agora token (attempt $attempt/$maxRenewAttempts)")
                                val renewedToken = requestAgoraToken()

                                if (isTerminating.get() || agoraCallEngine !== engine) {
                                    break
                                }

                                val renewResult = engine.renewToken(renewedToken)
                                if (renewResult >= 0) {
                                    Log.d("CallActivity", "Agora token renewal submitted successfully, returnCode=$renewResult")
                                    success = true
                                    break
                                } else {
                                    Log.e("CallActivity", "Agora renewToken returned negative error code on attempt $attempt: $renewResult")
                                }
                            } catch (e: Exception) {
                                Log.e("CallActivity", "Agora token renewal attempt $attempt failed: ${e.message}", e)
                            }

                            if (attempt < maxRenewAttempts) {
                                delay(currentDelay)
                                currentDelay *= 2
                            }
                        }

                        if (!success && !isTerminating.get()) {
                            Log.e("CallActivity", "All $maxRenewAttempts token renewal attempts failed. Ending call.")
                            withContext(Dispatchers.Main) {
                                Toast.makeText(this@CallActivity, "Call token expired. Ending call.", Toast.LENGTH_LONG).show()
                            }
                            endCallByUser()
                        }
                    } finally {
                        isTokenRefreshInProgress.set(false)
                    }
                }
            }
        }
        lifecycleScope.launch {
            try {
                Log.d("CallActivity", "Requesting Agora token for callId=$callId")

                val token = requestAgoraTokenWithRetry(engine)

                Log.d("CallActivity", "Agora token received. Joining channel=$roomName")

                engine.joinChannel(token, roomName, isVideoCall)

            } catch (e: Exception) {
                Log.e("CallActivity", "Agora token/join failed: ${e.message}", e)

                Toast.makeText(
                    this@CallActivity,
                    "Could not connect call: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()

                engine.destroy()
                agoraCallEngine = null
                finish()
            }
        }

        setContent {
            val remoteUid by engine.remoteUid.collectAsState()
            val repository = remember { CallRepositoryImpl() }
            val callSessionFlow = remember(callId) {
                repository.getCallSessionFlow(callId)
            }
            val callSessionState by callSessionFlow.collectAsState(initial = null)

            val currentStatus = callSessionState?.status
            val isAnsweredInFirestore = currentStatus == CallStatus.ACCEPTED

            // Close locally when the exact call is rejected, missed, or ended.
            LaunchedEffect(currentStatus) {
                if (currentStatus == CallStatus.ENDED || currentStatus == CallStatus.REJECTED
                    || currentStatus == CallStatus.MISSED
                ) {
                    Log.d("CallActivity", "Observed status $currentStatus for callId $callId. Closing call locally.")
                    closeCallLocally()
                }
            }

            // ONE-TIME AGORA REMOTE QUIT FALLBACK: Close activity when remote peer issues USER_OFFLINE_QUIT
            LaunchedEffect(Unit) {
                engine.remoteUserQuitEvent.collect {
                    Log.d("CallActivity", "Observed remoteUserQuitEvent for callId $callId. Closing call locally.")
                    closeCallLocally()
                }
            }

            MyRealtimeChatAppTheme {
                CallScreenContent(
                    recipientName = recipientName,
                    isVideoCall = isVideoCall,
                    remoteUid = remoteUid,
                    isCallAnswered = isAnsweredInFirestore || remoteUid != null,
                    onEndCall = {
                        endCallByUser()
                    },
                    onMuteToggle = { isMuted -> engine.muteLocalAudioStream(isMuted) },
                    onVideoToggle = { isVideoOff -> engine.muteLocalVideoStream(isVideoOff) },
                    onSpeakerToggle = { isSpeaker -> engine.setEnableSpeakerphone(isSpeaker) },
      onCameraSwitch = { engine.switchCamera() },
                    setupLocalVideo = { surfaceView ->
                        engine.setupLocalVideoView(surfaceView)
                    },
                    setupRemoteVideo = { surfaceView, uid ->
                        engine.setupRemoteVideoView(surfaceView, uid)
                    }
                )
            }
        }
    }

    private suspend fun requestAgoraToken(): String {
        val firebaseUser = FirebaseAuth.getInstance().currentUser
            ?: throw IOException("User is not authenticated")

        val firebaseIdToken = withContext(Dispatchers.IO) {
            firebaseUser.getIdToken(false).await().token
                ?: throw IOException("Firebase ID token is empty")
        }

        return withContext(Dispatchers.IO) {
            val connection = URL(
                "https://agora-token-server.myrealtimechat.workers.dev"
            ).openConnection() as HttpURLConnection

            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.doOutput = true
                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $firebaseIdToken"
                )
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=UTF-8"
                )

                val requestBody = JSONObject()
                    .put("callId", callId)
                    .put("channelName", roomName)
                    .toString()

                connection.outputStream.bufferedWriter(Charsets.UTF_8).use {
                    it.write(requestBody)
                }

                val statusCode = connection.responseCode

                val responseBody = (
                    if (statusCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }
                )?.bufferedReader()?.use {
                    it.readText()
                }.orEmpty()

                if (statusCode !in 200..299) {
                    throw IOException(
                        "Token server HTTP $statusCode: $responseBody"
                    )
                }

                val response = JSONObject(responseBody)

                if (!response.optBoolean("success", false)) {
                    throw IOException(
                        response.optString("error", "Token request failed")
                    )
                }

                if (response.optString("channelName") != roomName) {
                    throw IOException("Token channel does not match call channel")
                }

                if (response.optString("appId") != "7d00239001c94928b4efb0f3731c7ffe") {
                    throw IOException("Agora App ID mismatch")
                }

                val token = response.optString("token")

                if (token.isBlank()) {
                    throw IOException("Agora token is empty")
                }

                Log.d("CallActivity", "Agora token response validated")
                token

            } finally {
                connection.disconnect()
            }
        }
    }

    private suspend fun requestAgoraTokenWithRetry(engine: AgoraProductionCallEngine): String {
        val maxRetries = 3
        var currentDelay = 1000L
        var lastException: Exception? = null

        for (attempt in 1..maxRetries) {
            if (isTerminating.get() || agoraCallEngine !== engine) {
                throw IOException("Call terminating during token fetch")
            }

            try {
                return requestAgoraToken()
            } catch (e: Exception) {
                lastException = e
                Log.w("CallActivity", "Token fetch attempt $attempt of $maxRetries failed: ${e.message}. Retrying in ${currentDelay}ms...")
                if (attempt == maxRetries) break
                delay(currentDelay)
                currentDelay *= 2
            }
        }
        throw lastException ?: IOException("Failed to fetch Agora token after $maxRetries attempts")
    }
    private fun endCallByUser() {
        if (isTerminating.getAndSet(true)) {
            Log.d("CallActivity", "endCallByUser: Call termination already in progress, skipping duplicate execution.")
            return
        }

        lifecycleScope.launch {
            try {
                if (callId.isNotEmpty()) {
                    CallRepositoryImpl().updateCallStatus(callId, CallStatus.ENDED)
                    Log.d("CallActivity", "Successfully updated Firestore call $callId status to ENDED")
                }
            } catch (e: Exception) {
                Log.e("CallActivity", "Error setting call status ENDED in Firestore for $callId: ${e.message}", e)
            } finally {
                cleanupAgoraAndFinish()
            }
        }
    }

    private fun closeCallLocally() {
        if (isTerminating.getAndSet(true)) {
            Log.d("CallActivity", "closeCallLocally: Call termination already in progress, skipping duplicate execution.")
            return
        }
        cleanupAgoraAndFinish()
    }

    private fun cleanupAgoraAndFinish() {
        try {
            agoraCallEngine?.destroy()
            agoraCallEngine = null
        } catch (e: Exception) {
            Log.e("CallActivity", "Error destroying Agora engine: ${e.message}", e)
        }
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            agoraCallEngine?.destroy()
            agoraCallEngine = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    companion object {
        private const val EXTRA_IS_VIDEO_CALL = "extra_is_video_call"
        private const val EXTRA_RECIPIENT_NAME = "extra_recipient_name"
        private const val EXTRA_ROOM_NAME = "extra_room_name"
        private const val EXTRA_CALL_ID = "extra_call_id"

        fun start(context: Context, recipientName: String, roomName: String, isVideoCall: Boolean, callId: String = "", isCaller: Boolean = true) {
            val intent = Intent(context, CallActivity::class.java).apply {
                putExtra(EXTRA_RECIPIENT_NAME, recipientName)
                putExtra(EXTRA_ROOM_NAME, roomName)
                putExtra(EXTRA_IS_VIDEO_CALL, isVideoCall)
                putExtra(EXTRA_CALL_ID, callId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }
    }
}

@Composable
fun CallScreenContent(
    recipientName: String,
    isVideoCall: Boolean,
    remoteUid: Int?,
    isCallAnswered: Boolean,
    onEndCall: () -> Unit,
    onMuteToggle: (Boolean) -> Unit,
    onVideoToggle: (Boolean) -> Unit,
    onSpeakerToggle: (Boolean) -> Unit,
    onCameraSwitch: () -> Unit,
    setupLocalVideo: (View) -> Unit,
    setupRemoteVideo: (View, Int) -> Unit
) {
    var isMuted by remember { mutableStateOf(false) }
    var isVideoEnabled by remember { mutableStateOf(isVideoCall) }
    var isSpeakerOn by remember { mutableStateOf(true) }
    var callDurationSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(isCallAnswered) {
        if (isCallAnswered) {
            callDurationSeconds = 0
            while (true) {
                delay(1000)
                callDurationSeconds += 1
            }
        }
    }

    val durationText = String.format(
        Locale.getDefault(),
        "%02d:%02d",
        callDurationSeconds / 60,
        callDurationSeconds % 60
    )

    val statusText = if (isCallAnswered) "🟢 Connected ($durationText)" else "📞 Calling..."

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0E1621)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. FULL-SCREEN REMOTE WEBRTC VIDEO SURFACE (OR LOCAL CAMERA BEFORE REMOTE JOINS)
            if (isVideoCall && isVideoEnabled) {
                val targetUid = remoteUid
                if (targetUid != null) {
                    key("remote_$targetUid") {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceView(ctx).apply {
                                    setZOrderMediaOverlay(false)
                                    setupRemoteVideo(this, targetUid)
                                }
                            },
                            update = { surfaceView ->
                                setupRemoteVideo(surfaceView, targetUid)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    key("local_fullscreen") {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceView(ctx).apply {
                                    setZOrderMediaOverlay(false)
                                    setupLocalVideo(this)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Dark Overlay for readability
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                )
            }

            // 2. CORNER FLOATING LOCAL SELF-VIEW (ONLY WHEN REMOTE USER IS CONNECTED)
            if (isVideoCall && isVideoEnabled && remoteUid != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 120.dp, end = 20.dp)
                        .size(width = 110.dp, height = 150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(CallBrandBlue)
                        .border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                ) {
                    key("local_corner") {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceView(ctx).apply {
                                    setZOrderMediaOverlay(true)
                                    setupLocalVideo(this)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Header Info & Controls Bar
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header Info
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 40.dp)
                ) {
                    Text(
                        text = recipientName,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp),
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isCallAnswered) Color(0xFF4CAF50) else Color.LightGray
                    )

                    if (!isCallAnswered || !isVideoCall || !isVideoEnabled) {
                        Spacer(modifier = Modifier.height(40.dp))

                        Box(
                            modifier = Modifier
                                .size(130.dp)
                                .scale(if (!isCallAnswered) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(CallBrandBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(70.dp),
                                tint = Color.White
                            )
                        }
                    }
                }

                // Call Controls Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            onMuteToggle(isMuted)
                        },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) Color.Red else Color.White.copy(alpha = 0.25f))
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "Mute",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = {
                            isSpeakerOn = !isSpeakerOn
                            onSpeakerToggle(isSpeakerOn)
                        },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (!isSpeakerOn) Color.Red else Color.White.copy(alpha = 0.25f))
                    ) {
                        Icon(
                            imageVector = if (isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Speaker",
                            tint = Color.White
                        )
                    }

                    if (isVideoCall) {
                        IconButton(
                            onClick = onCameraSwitch,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = "Flip",
                                color = Color.White
                            )
                        }
                    }

                    FloatingActionButton(
                        onClick = onEndCall,
                        containerColor = Color.Red,
                        contentColor = Color.White,
                        elevation = FloatingActionButtonDefaults.elevation(8.dp),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "End Call",
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    if (isVideoCall) {
                        IconButton(
                            onClick = {
                                isVideoEnabled = !isVideoEnabled
                                onVideoToggle(!isVideoEnabled)
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(if (isVideoEnabled) Color.White.copy(alpha = 0.25f) else Color.Red)
                        ) {
                            Icon(
                                imageVector = if (isVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                contentDescription = "Video Toggle",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}


