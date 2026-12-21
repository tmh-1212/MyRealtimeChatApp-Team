package com.example.myrealtimechatapp.ui.story

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.myrealtimechatapp.data.Story
import com.example.myrealtimechatapp.model.User
import com.example.myrealtimechatapp.ui.theme.BrandBlue

@Composable
fun StoriesStrip(
    stories: List<Story>,
    currentUserId: String,
    currentUser: User?,
    contacts: List<User>,
    onAddStory: () -> Unit,
    onOpenStories: (List<Story>, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val storiesByOwner = stories.groupBy { it.ownerId }
    val ownStories = storiesByOwner[currentUserId].orEmpty().sortedBy { it.createdAt }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "my-story") {
            StoryAvatar(
                title = "Your story",
                avatarUrl = currentUser?.avatarUrl,
                hasStory = ownStories.isNotEmpty(),
                showAdd = true,
                onAddClick = onAddStory,
                onClick = {
                    if (ownStories.isNotEmpty()) {
                        onOpenStories(ownStories, "Your story")
                    } else {
                        onAddStory()
                    }
                }
            )
        }
        items(
            items = contacts.distinctBy { it.id }.filter { storiesByOwner[it.id].orEmpty().isNotEmpty() },
            key = { it.id }
        ) { user ->
            val name = user.displayName.ifBlank { user.username.ifBlank { user.email.substringBefore("@") } }
            StoryAvatar(
                title = name,
                avatarUrl = user.avatarUrl,
                hasStory = true,
                showAdd = false,
                onClick = { onOpenStories(storiesByOwner[user.id].orEmpty().sortedBy { it.createdAt }, name) }
            )
        }
    }
}

@Composable
private fun StoryAvatar(
    title: String,
    avatarUrl: String?,
    hasStory: Boolean,
    showAdd: Boolean,
    onAddClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(68.dp)
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .then(
                    if (hasStory) {
                        Modifier.border(
                            BorderStroke(
                                2.dp,
                                Brush.linearGradient(listOf(BrandBlue, Color(0xFF8A3FFC), Color(0xFFFF8A4C)))
                            ),
                            CircleShape
                        )
                    } else {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    }
                )
                .padding(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
            }
            if (showAdd) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(23.dp)
                        .clip(CircleShape)
                        .background(BrandBlue)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                        .clickable(onClick = onAddClick ?: onClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add story", tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StoryComposerDialog(
    imageUri: Uri,
    isPublishing: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onPublish: (String) -> Unit
) {
    var caption by remember(imageUri) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        title = { Text("Share a story") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    model = imageUri,
                    contentDescription = "Story preview",
                    modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 300) caption = it },
                    label = { Text("Caption") },
                    supportingText = { Text("${caption.length}/300") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isPublishing
                )
                Text("Stories expire after 24 hours.", style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onPublish(caption)
                },
                enabled = !isPublishing
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isPublishing) "Sharing..." else "Share")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPublishing) { Text("Cancel") }
        }
    )
}

@Composable
fun StoryViewerDialog(
    stories: List<Story>,
    ownerName: String,
    onDismiss: () -> Unit,
    onViewed: (Story) -> Unit
) {
    if (stories.isEmpty()) return

    var index by remember(stories) { mutableIntStateOf(0) }
    val story = stories[index.coerceIn(stories.indices)]
    val progress = remember(stories) { Animatable(0f) }

    LaunchedEffect(story.id) {
        onViewed(story)
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(durationMillis = STORY_DISPLAY_MILLIS))
        if (index < stories.lastIndex) index++ else onDismiss()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = story.mediaUrl,
                contentDescription = story.caption.ifBlank { "$ownerName story" },
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )

            Row(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable {
                        if (index > 0) index-- else onDismiss()
                    }
                )
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable {
                        if (index < stories.lastIndex) index++ else onDismiss()
                    }
                )
            }

            Column(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(14.dp)
            ) {
                LinearProgressIndicator(
                    progress = { progress.value },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        ownerName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close story", tint = Color.White)
                    }
                }
            }

            if (story.caption.isNotBlank()) {
                Text(
                    text = story.caption,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                )
            }
        }
    }
}

private const val STORY_DISPLAY_MILLIS = 6_000
