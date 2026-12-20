package com.example.myrealtimechatapp.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.myrealtimechatapp.util.ContactsHelper
import com.example.myrealtimechatapp.util.DeviceContact

@Composable
fun AttachmentMenu(
    onDismiss: () -> Unit,
    onGalleryClick: () -> Unit,
    onDocumentClick: () -> Unit,
    onContactClick: () -> Unit,
    onPaymentClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📎 Attach File / Share", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AttachmentOptionRow(
                    icon = Icons.Default.Image,
                    title = "Gallery / Photo",
                    subtitle = "Send photo or animated GIF",
                    onClick = { onDismiss(); onGalleryClick() }
                )
                AttachmentOptionRow(
                    icon = Icons.Default.Description,
                    title = "Document",
                    subtitle = "Send PDF, ZIP, or file",
                    onClick = { onDismiss(); onDocumentClick() }
                )
                AttachmentOptionRow(
                    icon = Icons.Default.Person,
                    title = "Contact",
                    subtitle = "Share contact securely",
                    onClick = { onDismiss(); onContactClick() }
                )
                AttachmentOptionRow(
                    icon = Icons.Default.AttachMoney,
                    title = "Telegram Payment",
                    subtitle = "Send ETB via Telebirr / CBE",
                    onClick = { onDismiss(); onPaymentClick() }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AttachmentOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(TelegramBlue.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = TelegramBlue)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(text = subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ContactPickerDialog(
    onDismiss: () -> Unit,
    onContactSelected: (String, String) -> Unit
) {
    val context = LocalContext.current
    var contacts by remember { mutableStateOf<List<DeviceContact>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        contacts = ContactsHelper.readDeviceContacts(context)
    }

    val filteredContacts = remember(contacts, searchQuery) {
        if (searchQuery.isBlank()) contacts
        else contacts.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                    it.phoneNumber.contains(searchQuery, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("👤 Select Contact", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(350.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search contacts...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (filteredContacts.isEmpty()) {
                        item {
                            Text(
                                text = "No contacts found or permission not granted.",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        items(filteredContacts) { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onContactSelected(contact.name, contact.phoneNumber)
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(TelegramBlue),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = contact.name.take(1).uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(text = contact.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(text = contact.phoneNumber, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ChatPickerPanel(
    onEmojiSelected: (String) -> Unit,
    onGifSelected: (String) -> Unit,
    onStickerSelected: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Emoji, 1: GIF, 2: Sticker

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TabButton(title = "😀 Emoji", selected = selectedTab == 0) { selectedTab = 0 }
            TabButton(title = "🎞 GIFs", selected = selectedTab == 1) { selectedTab = 1 }
            TabButton(title = "🌟 Stickers", selected = selectedTab == 2) { selectedTab = 2 }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (selectedTab) {
            0 -> EmojiPickerGrid(onEmojiSelected = onEmojiSelected)
            1 -> GifPickerGrid(onGifSelected = onGifSelected)
            2 -> StickerPickerGrid(onStickerSelected = onStickerSelected)
        }
    }
}

@Composable
fun TabButton(title: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            text = title,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) TelegramBlue else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun EmojiPickerGrid(onEmojiSelected: (String) -> Unit) {
    val emojis = listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃",
        "😉", "😊", "😇", "🥰", "😍", "🤩", "😘", "😗", "😚", "😙",
        "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🤫", "🤔",
        "👍", "👎", "👏", "🙌", "👐", "🤲", "🤝", "🙏", "✌️", "🤞",
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔",
        "🔥", "⭐", "🌟", "✨", "⚡", "💥", "🎉", "🎊", "🎈", "🎁"
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(8),
        modifier = Modifier.fillMaxSize()
    ) {
        items(emojis) { emoji ->
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable { onEmojiSelected(emoji) },
                contentAlignment = Alignment.Center
            ) {
                Text(text = emoji, fontSize = 22.sp)
            }
        }
    }
}

@Composable
fun GifPickerGrid(onGifSelected: (String) -> Unit) {
    var searchQuery by remember { mutableStateOf("") }
    val sampleGifs = listOf(
        "https://media.giphy.com/media/3o7TKSjRrfIPjeiOkM/giphy.gif",
        "https://media.giphy.com/media/l0HlBO7eyXzSZkJri/giphy.gif",
        "https://media.giphy.com/media/xT5LMGfRsLUsmNDFG8/giphy.gif",
        "https://media.giphy.com/media/3oEjI6SIIHBdRxXI40/giphy.gif",
        "https://media.giphy.com/media/26ufdipQqU2lhNA4g/giphy.gif",
        "https://media.giphy.com/media/xT9IgzoKnwFNmISR8I/giphy.gif"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search GIFs (Tenor/Giphy)...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize()
        ) {
            items(sampleGifs) { gifUrl ->
                Box(
                    modifier = Modifier
                        .padding(4.dp)
                        .height(90.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onGifSelected(gifUrl) }
                ) {
                    AsyncImage(
                        model = gifUrl,
                        contentDescription = "Animated GIF",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
    }
}

@Composable
fun StickerPickerGrid(onStickerSelected: (String) -> Unit) {
    val sampleStickers = listOf(
        "https://api.iconify.design/fluent-emoji:cat-with-wry-smile.svg",
        "https://api.iconify.design/fluent-emoji:fire.svg",
        "https://api.iconify.design/fluent-emoji:party-popper.svg",
        "https://api.iconify.design/fluent-emoji:red-heart.svg",
        "https://api.iconify.design/fluent-emoji:thumbs-up.svg",
        "https://api.iconify.design/fluent-emoji:smiling-face-with-sunglasses.svg"
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize()
    ) {
        items(sampleStickers) { stickerUrl ->
            Box(
                modifier = Modifier
                    .padding(8.dp)
                    .size(80.dp)
                    .clickable { onStickerSelected(stickerUrl) },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = stickerUrl,
                    contentDescription = "Sticker",
                    modifier = Modifier.size(70.dp),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}
