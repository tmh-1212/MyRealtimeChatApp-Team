package com.example.myrealtimechatapp.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

val TelegramBlue = Color(0xFF5088B9)

@Composable
fun ChatInputBar(
    text: String,
    isRecording: Boolean,
    recordingSeconds: Int = 0,
    isUploading: Boolean,
    onTextChanged: (String) -> Unit,
    onSendClicked: () -> Unit,
    onImageClicked: () -> Unit,
    onPaymentClicked: () -> Unit,
    onRecordToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onImageClicked, enabled = !isRecording && !isUploading) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = "Attach File",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onPaymentClicked, enabled = !isRecording && !isUploading) {
                Icon(
                    imageVector = Icons.Default.AttachMoney,
                    contentDescription = "In-Chat Payment",
                    tint = Color(0xFF00AA55)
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
    }
}
