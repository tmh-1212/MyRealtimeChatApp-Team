package com.example.myrealtimechatapp.ui.chat

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.myrealtimechatapp.model.ChatMessage
import com.example.myrealtimechatapp.model.MessageDeliveryStatus
import com.example.myrealtimechatapp.model.MessageType
import com.example.myrealtimechatapp.util.AudioPlayer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// International social chat palette
val TelegramDarkBg = Color(0xFF0D141C)
val TelegramDarkSentBubble = Color(0xFF0877B9)
val TelegramDarkReceivedBubble = Color(0xFF17212B)
val TelegramDarkText = Color(0xFFF5F5F5)

val TelegramLightBg = Color(0xFFE6EBEF)
val TelegramLightSentBubble = Color(0xFFDFF2FC)
val TelegramLightReceivedBubble = Color(0xFFFFFFFF)
val TelegramLightText = Color(0xFF000000)

val TelegramAccentBlue = Color(0xFF168ACD)
val TelegramCheckGreen = Color(0xFF35C759)

private fun downloadAttachment(context: Context, url: String?, name: String) {
    if (url.isNullOrBlank() || !url.startsWith("https://")) {
        Toast.makeText(context, "This attachment cannot be downloaded.", Toast.LENGTH_SHORT).show()
        return
    }

    try {
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100).ifBlank { "attachment" }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(safeName)
            .setDescription("Downloading attachment")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show()
    } catch (failure: Exception) {
        Log.e("MessageBubble", "Could not start attachment download.", failure)
        Toast.makeText(context, "Download could not be started.", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    audioPlayer: AudioPlayer? = null,
    isGroupChat: Boolean = false,
    showAvatar: Boolean = true,
    currentUserId: String = "",
    onReplyClick: (ChatMessage) -> Unit = {},
    onEditClick: (ChatMessage) -> Unit = {},
    onDeleteClick: (ChatMessage) -> Unit = {},
    onRetryClick: (ChatMessage) -> Unit = {},
    onReactionSelected: (String) -> Unit = {},
    onPinClick: (ChatMessage) -> Unit = {},
    onForwardClick: (ChatMessage) -> Unit = {},
    onPollVote: (ChatMessage, String) -> Unit = { _, _ -> },
    onPollClose: (ChatMessage) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()

    val bubbleShape = if (isMine) {
        RoundedCornerShape(12.dp, 12.dp, 2.dp, 12.dp)
    } else {
        RoundedCornerShape(12.dp, 12.dp, 12.dp, 2.dp)
    }

    val backgroundColor = if (message.isDeleted) {
        if (isDark) Color(0xFF1C2733) else Color(0xFFEFEFEF)
    } else if (message.messageType == MessageType.PAYMENT) {
        if (isDark) Color(0xFF1B382B) else Color(0xFFE8F5E9)
    } else if (isMine) {
        if (isDark) TelegramDarkSentBubble else TelegramLightSentBubble
    } else {
        if (isDark) TelegramDarkReceivedBubble else TelegramLightReceivedBubble
    }

    val contentColor = if (message.isDeleted) {
        Color.Gray
    } else if (isDark) {
        TelegramDarkText
    } else {
        TelegramLightText
    }

    val alignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    var isPlaying by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    val audioProgress = audioPlayer?.progress?.collectAsState()?.value ?: 0f
    val currentPositionMs = audioPlayer?.currentPositionMs?.collectAsState()?.value ?: 0
    val durationMs = audioPlayer?.durationMs?.collectAsState()?.value ?: 0

    val imageModel: Any? = remember(message.mediaUrl) {
        val url = message.mediaUrl
        if (!url.isNullOrEmpty() && url.startsWith("data:image/")) {
            try {
                val base64Data = url.substringAfter("base64,")
                Base64.decode(base64Data, Base64.DEFAULT)
            } catch (_: Exception) {
                url
            }
        } else {
            url
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = alignment
    ) {
        Row(
            verticalAlignment = Alignment.Bottom
        ) {
            if (!isMine) {
                if (showAvatar) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(TelegramAccentBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!message.senderAvatarUrl.isNullOrEmpty()) {
                            AsyncImage(
                                model = message.senderAvatarUrl,
                                contentDescription = "Avatar",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                } else {
                    Spacer(modifier = Modifier.width(40.dp))
                }
            }

            Box {
                Surface(
                    shape = bubbleShape,
                    color = backgroundColor,
                    shadowElevation = 1.dp,
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = {
                            if (!message.isDeleted) {
                                showMenu = true
                            }
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        // Display sender name ONLY in group chats for clean 1-on-1 layout
                        if (!isMine && isGroupChat && message.senderName.isNotEmpty()) {
                            Text(
                                text = message.senderName,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                                color = TelegramAccentBlue,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }

                        if (!message.forwardedFromName.isNullOrEmpty()) {
                            Text(
                                text = "↪ Forwarded from ${message.forwardedFromName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TelegramAccentBlue
                            )
                        }

                        if (message.isPinned) {
                            Text(
                                text = "📌 Pinned",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TelegramAccentBlue
                            )
                        }

                        // Quoted Telegram Reply Preview Box
                        if (!message.replyToText.isNullOrEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isDark) Color(0xFF101B26) else Color(0xFFE3F2FD))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(26.dp)
                                        .background(TelegramAccentBlue)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = message.replyToSenderName ?: "Reply",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TelegramAccentBlue
                                    )
                                    Text(
                                        text = message.replyToText ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = contentColor.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (message.isDeleted) {
                            Text(
                                text = "🚫 Message deleted",
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = Color.Gray
                            )
                        } else {
                            when (message.messageType) {
                                MessageType.TEXT -> {
                                    Text(
                                        text = message.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                        color = contentColor
                                    )
                                }

                                MessageType.POLL -> {
                                    val poll = message.poll
                                    if (poll == null) {
                                        Text(text = message.text, color = contentColor)
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isDark) Color(0xFF101B26) else Color(0xFFE3F2FD))
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = poll.question,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = contentColor
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            poll.options.forEach { option ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 3.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable(enabled = !poll.closed) {
                                                            onPollVote(message, option.id)
                                                        }
                                                        .background(contentColor.copy(alpha = 0.06f))
                                                        .padding(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${option.text} • ${option.voterIds.size}",
                                                        modifier = Modifier.weight(1f),
                                                        color = contentColor
                                                    )
                                                }
                                            }
                                            if (isMine && !poll.closed) {
                                                TextButton(onClick = { onPollClose(message) }) {
                                                    Text("Close poll")
                                                }
                                            }
                                        }
                                    }
                                }

                                MessageType.PAYMENT -> {
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isDark) Color(0xFF1B382B) else Color(0xFFC8E6C9))
                                            .padding(10.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = TelegramCheckGreen,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Payment",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isDark) Color(0xFF81C784) else Color(0xFF1B5E20)
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Text(
                                            text = message.text,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isDark) Color.White else Color(0xFF2E7D32)
                                        )
                                    }
                                }

                                MessageType.DOCUMENT -> {
                                    Row(
                                        modifier = Modifier
                                            .clickable {
                                                downloadAttachment(context, message.mediaUrl, message.text)
                                            }
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isDark) Color(0xFF101B26) else Color(0xFFE3F2FD))
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Description,
                                            contentDescription = null,
                                            tint = TelegramAccentBlue,
                                            modifier = Modifier.size(30.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = message.text.ifEmpty { "📄 Document" },
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = contentColor
                                            )
                                            Text(
                                                text = "Tap to download",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }

                                MessageType.IMAGE -> {
                                    if (imageModel != null) {
                                        AsyncImage(
                                            model = imageModel,
                                            contentDescription = "Shared Image",
                                            modifier = Modifier
                                                .size(220.dp)
                                                .clickable {
                                                    downloadAttachment(context, message.mediaUrl, "shared_image")
                                                }
                                                .clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Image,
                                                contentDescription = null,
                                                tint = contentColor
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = message.text.ifEmpty { "🖼 Photo" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = contentColor
                                            )
                                        }
                                    }
                                }

                                MessageType.VIDEO -> {
                                    Text(
                                        text = "🎬 ${message.text.ifEmpty { "Video" }} • Tap to download",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = contentColor,
                                        modifier = Modifier.clickable {
                                            downloadAttachment(context, message.mediaUrl, message.text.ifEmpty { "video.mp4" })
                                        }
                                    )
                                }

                                MessageType.AUDIO -> {
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isDark) Color(0xFF101B26) else Color(0xFFE3F2FD))
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    val url = message.mediaUrl
                                                    if (!url.isNullOrEmpty() && audioPlayer != null) {
                                                        if (isPlaying) {
                                                            audioPlayer.pauseAudio()
                                                            isPlaying = false
                                                        } else {
                                                            audioPlayer.playAudio(url) {
                                                                isPlaying = false
                                                            }
                                                            isPlaying = true
                                                        }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = if (isPlaying) "Pause Audio" else "Play Audio",
                                                    tint = TelegramAccentBlue
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.Audiotrack,
                                                contentDescription = null,
                                                tint = contentColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))

                                            val curSec = currentPositionMs / 1000
                                            val totSec = durationMs / 1000
                                            val timeText = if (isPlaying && durationMs > 0) {
                                                String.format(Locale.getDefault(), "%d:%02d / %d:%02d", curSec / 60, curSec % 60, totSec / 60, totSec % 60)
                                            } else {
                                                "Voice Note"
                                            }

                                            Text(
                                                text = timeText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = contentColor
                                            )
                                        }

                                        if (isPlaying) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            LinearProgressIndicator(
                                                progress = { audioProgress },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(2.dp)),
                                                color = TelegramAccentBlue,
                                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                                            )
                                        }
                                    }
                                }

                                MessageType.STICKER -> {
                                    if (!message.mediaUrl.isNullOrEmpty()) {
                                        AsyncImage(
                                            model = message.mediaUrl,
                                            contentDescription = "Sticker",
                                            modifier = Modifier.size(130.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Text(text = "🌟 Sticker", color = contentColor)
                                    }
                                }

                                MessageType.STORY -> {
                                    Text(
                                        text = "📖 Story",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = contentColor
                                    )
                                }

                                MessageType.CONTACT -> {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isDark) Color(0xFF101B26) else Color(0xFFE3F2FD))
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(TelegramAccentBlue),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = Color.White
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Shared Contact",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = TelegramAccentBlue
                                            )
                                            Text(
                                                text = message.text.removePrefix("👤 Contact: "),
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = contentColor
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Reaction Chips Below Message
                        if (message.reactions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.padding(top = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val reactionCounts = message.reactions.values.groupingBy { it }.eachCount()
                                reactionCounts.forEach { (emoji, count) ->
                                    val hasMyReaction = message.reactions[currentUserId] == emoji
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (hasMyReaction) TelegramAccentBlue.copy(alpha = 0.3f) else if (isDark) Color(0xFF101B26) else Color(0xFFE0E0E0),
                                        modifier = Modifier.clickable {
                                            onReactionSelected(emoji)
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(text = emoji, fontSize = 12.sp)
                                            if (count > 1) {
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = count.toString(),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                    color = contentColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Telegram Timestamp & Read Receipt Double Check Icons (12-Hour Format hh:mm a)
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (message.isEdited) {
                                Text(
                                    text = "edited • ",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontStyle = FontStyle.Italic),
                                    color = contentColor.copy(alpha = 0.6f)
                                )
                            }

                            val formattedTime = remember(message.timestamp) {
                                try {
                                    val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
                                    sdf.timeZone = TimeZone.getDefault()
                                    sdf.format(Date(message.timestamp))
                                } catch (_: Exception) {
                                    "06:32 PM"
                                }
                            }

                            Text(
                                text = formattedTime,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = contentColor.copy(alpha = 0.65f)
                            )

                            if (isMine && !message.isDeleted) {
                                Spacer(modifier = Modifier.width(3.dp))
                                if (message.deliveryStatus == MessageDeliveryStatus.FAILED) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Retry failed message",
                                        tint = Color(0xFFFFB74D),
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { onRetryClick(message) }
                                    )
                                } else if (message.deliveryStatus == MessageDeliveryStatus.SENDING) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = "Sending",
                                        tint = contentColor.copy(alpha = 0.65f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else if (message.deliveryStatus == MessageDeliveryStatus.READ || message.isRead || message.readBy.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Default.DoneAll,
                                        contentDescription = "Read",
                                        tint = TelegramAccentBlue,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Done,
                                        contentDescription = "Sent",
                                        tint = contentColor.copy(alpha = 0.65f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Telegram Context Menu Popup
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        val emojis = listOf("❤️", "😂", "👍", "😮", "😢", "🙏")
                        emojis.forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                modifier = Modifier
                                    .clickable {
                                        showMenu = false
                                        onReactionSelected(emoji)
                                    }
                                    .padding(4.dp)
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    DropdownMenuItem(
                        text = { Text("↩️ Reply") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, tint = TelegramAccentBlue) },
                        onClick = {
                            showMenu = false
                            onReplyClick(message)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (message.isPinned) "📌 Unpin" else "📌 Pin") },
                        onClick = {
                            showMenu = false
                            onPinClick(message)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("↪️ Forward") },
                        onClick = {
                            showMenu = false
                            onForwardClick(message)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("📋 Copy") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Chat message", message.text)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        }
                    )
                    if (isMine && message.messageType == MessageType.TEXT) {
                        DropdownMenuItem(
                            text = { Text("✏️ Edit") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onEditClick(message)
                            }
                        )
                    }
                    if (isMine) {
                        DropdownMenuItem(
                            text = { Text("🗑 Delete") },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) },
                            onClick = {
                                showMenu = false
                                onDeleteClick(message)
                            }
                        )
                    }
                }
            }
        }
    }
}
