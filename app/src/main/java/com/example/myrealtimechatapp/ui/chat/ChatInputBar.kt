package com.example.myrealtimechatapp.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.myrealtimechatapp.ui.theme.BrandBlue

val TelegramBlue = BrandBlue

@Composable
fun ChatInputBar(
    text: String,
    isRecording: Boolean,
    recordingSeconds: Int = 0,
    isUploading: Boolean,
    onTextChanged: (String) -> Unit,
    onSendClicked: () -> Unit,
    onImageClicked: () -> Unit,
    onDocumentClicked: () -> Unit = {},
    onContactClicked: () -> Unit = {},
    onPaymentClicked: () -> Unit,
    onRecordToggle: () -> Unit,
    onEmojiSelected: (String) -> Unit = {},
    onGifSelected: (String) -> Unit = {},
    onStickerSelected: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showPickerPanel by remember { mutableStateOf(false) }

    if (showAttachmentMenu) {
        AttachmentMenu(
            onDismiss = { showAttachmentMenu = false },
            onGalleryClick = onImageClicked,
            onDocumentClick = onDocumentClicked,
            onContactClick = onContactClicked,
            onPaymentClick = onPaymentClicked
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showAttachmentMenu = true }, enabled = !isRecording && !isUploading) {
                    Icon(
                        imageVector = Icons.Default.AttachFile,
                        contentDescription = "Attach File / Share",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { showPickerPanel = !showPickerPanel },
                    enabled = !isRecording && !isUploading
                ) {
                    Icon(
                        imageVector = Icons.Default.Mood,
                        contentDescription = "Emoji, GIF & Stickers",
                        tint = if (showPickerPanel) TelegramBlue else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isRecording) {
                    val formattedTime = String.format(
                        Locale.getDefault(),
                        "%02d:%02d",
                        recordingSeconds / 60,
                        recordingSeconds % 60
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🎙 🔴 Recording ($formattedTime)...",
                            color = Color.Red,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                } else {
                    TextField(
                        value = text,
                        onValueChange = onTextChanged,
                        placeholder = { Text("Message...") },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        ),
                        maxLines = 4,
                        enabled = !isUploading
                    )
                }

                if (isUploading) {
                    Spacer(modifier = Modifier.width(4.dp))
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(4.dp))
                } else if (text.isNotBlank()) {
                    IconButton(
                        onClick = onSendClicked,
                        modifier = Modifier
                            .size(44.dp)
                            .background(
                                color = TelegramBlue,
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = Color.White
                        )
                    }
                } else {
                    IconButton(
                        onClick = onRecordToggle,
                        modifier = Modifier
                            .size(44.dp)
                            .background(
                                color = if (isRecording) Color.Red else TelegramBlue,
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isRecording) "Stop" else "Record Voice",
                            tint = Color.White
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showPickerPanel,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                ChatPickerPanel(
                    onEmojiSelected = { emoji ->
                        onEmojiSelected(emoji)
                    },
                    onGifSelected = { gifUrl ->
                        showPickerPanel = false
                        onGifSelected(gifUrl)
                    },
                    onStickerSelected = { stickerUrl ->
                        showPickerPanel = false
                        onStickerSelected(stickerUrl)
                    }
                )
            }
        }
    }
}
