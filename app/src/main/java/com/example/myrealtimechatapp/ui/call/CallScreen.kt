package com.example.myrealtimechatapp.ui.call

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myrealtimechatapp.model.CallStatus
import com.example.myrealtimechatapp.model.CallType
import com.example.myrealtimechatapp.ui.theme.BrandBlue
import com.example.myrealtimechatapp.ui.theme.BrandOnline
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun CallScreen(
    onCallEnded: () -> Unit,
    viewModel: CallViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val session by viewModel.callSession.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val isVideoEnabled by viewModel.isVideoEnabled.collectAsState()
    val isSpeakerOn by viewModel.isSpeakerOn.collectAsState()

    var callDurationSeconds by remember { mutableStateOf(0) }

    LaunchedEffect(session?.status) {
        if (session?.status == CallStatus.ACCEPTED) {
            callDurationSeconds = 0
            while (true) {
                delay(1000)
                callDurationSeconds += 1
            }
        }
    }

    if (session == null || session?.status == CallStatus.ENDED
        || session?.status == CallStatus.REJECTED || session?.status == CallStatus.MISSED
    ) {
        onCallEnded()
    }

    val otherPartyName = if (session?.callerId == viewModel.currentUserId) {
        session?.receiverName
    } else {
        session?.callerName
    } ?: "ተጠቃሚ"

    val durationText = String.format(
        Locale.getDefault(),
        "%02d:%02d",
        callDurationSeconds / 60,
        callDurationSeconds % 60
    )

    val statusText = when (session?.status) {
        CallStatus.CALLING -> "📞 Calling..."
        CallStatus.ACCEPTED -> "🟢 Connected ($durationText)"
        CallStatus.REJECTED -> "🔴 Call Rejected"
        CallStatus.MISSED -> "🔴 Call Missed"
        CallStatus.ENDED -> "🔴 Call Ended"
        else -> "Calling..."
    }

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
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0E1621)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (session?.callType == CallType.VIDEO && isVideoEnabled) {
                CameraPreview(
                    modifier = Modifier.fillMaxSize(),
                    useFrontCamera = true
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                )
            }

            // Header Info & Controls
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
                        text = otherPartyName,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp),
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (session?.status == CallStatus.ACCEPTED) BrandOnline else Color.LightGray
                    )

                    if (session?.callType != CallType.VIDEO || !isVideoEnabled) {
                        Spacer(modifier = Modifier.height(40.dp))

                        Box(
                            modifier = Modifier
                                .size(130.dp)
                                .scale(if (session?.status == CallStatus.CALLING) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(BrandBlue),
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
                        onClick = viewModel::toggleMute,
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
                        onClick = viewModel::toggleSpeaker,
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

                    FloatingActionButton(
                        onClick = {
                            viewModel.endCall()
                            onCallEnded()
                        },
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

                    if (session?.callType == CallType.VIDEO) {
                        IconButton(
                            onClick = viewModel::toggleVideo,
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
