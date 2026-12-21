package com.example.myrealtimechatapp.ui.discovery

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myrealtimechatapp.data.ChannelPost
import com.example.myrealtimechatapp.data.ChannelRepository
import com.example.myrealtimechatapp.data.ChannelRepositoryImpl
import com.example.myrealtimechatapp.data.PublicChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelDetailScreen(
    channel: PublicChannel,
    currentUserId: String,
    onBackClick: () -> Unit,
    repository: ChannelRepository = remember { ChannelRepositoryImpl() }
) {
    val scope = rememberCoroutineScope()
    var posts by remember(channel.id) { mutableStateOf<List<ChannelPost>>(emptyList()) }
    var isSubscribed by remember(channel.id) { mutableStateOf(false) }
    var postText by remember(channel.id) { mutableStateOf("") }
    var isPosting by remember(channel.id) { mutableStateOf(false) }
    var isUpdatingSubscription by remember(channel.id) { mutableStateOf(false) }
    var error by remember(channel.id) { mutableStateOf<String?>(null) }
    val isOwner = currentUserId == channel.ownerId

    LaunchedEffect(channel.id) {
        launch {
            repository.getPosts(channel.id)
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    error = "Channel posts could not be loaded."
                }
                .collect { posts = it }
        }
        launch {
            repository.getSubscriptionFlow(channel.id, currentUserId)
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    error = "Subscription information could not be loaded."
                }
                .collect { isSubscribed = it }
        }
    }

    LaunchedEffect(posts.map { it.id }, currentUserId) {
        posts.forEach { post ->
            try {
                repository.incrementView(channel.id, post.id, currentUserId)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                Log.w("ChannelDetailScreen", "Could not record channel post view.", failure)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(channel.name, fontWeight = FontWeight.Bold)
                        Text(
                            "Public channel",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            if (channel.description.isNotBlank()) {
                Text(
                    text = channel.description,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            if (!isOwner) {
                Button(
                    onClick = {
                        isUpdatingSubscription = true
                        error = null
                        scope.launch {
                            try {
                                if (isSubscribed) repository.unsubscribe(channel.id, currentUserId)
                                else repository.subscribe(channel.id, currentUserId)
                            } catch (failure: CancellationException) {
                                throw failure
                            } catch (failure: Exception) {
                                error = failure.message ?: "Subscription could not be updated."
                            } finally {
                                isUpdatingSubscription = false
                            }
                        }
                    },
                    enabled = !isUpdatingSubscription,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    if (isUpdatingSubscription) {
                        CircularProgressIndicator()
                    } else {
                        Text(if (isSubscribed) "Unfollow channel" else "Follow channel")
                    }
                }
            }
            error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (isOwner) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = postText,
                        onValueChange = { if (it.length <= 4_000) postText = it },
                        label = { Text("Write a channel update") },
                        modifier = Modifier.weight(1f),
                        enabled = !isPosting,
                        maxLines = 4
                    )
                    IconButton(
                        onClick = {
                            isPosting = true
                            error = null
                            scope.launch {
                                try {
                                    repository.createPost(channel.id, currentUserId, postText)
                                    postText = ""
                                } catch (failure: CancellationException) {
                                    throw failure
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Post could not be published."
                                } finally {
                                    isPosting = false
                                }
                            }
                        },
                        enabled = postText.isNotBlank() && !isPosting
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Publish post")
                    }
                }
            }

            if (posts.isEmpty()) {
                Text(
                    text = "No channel updates yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(posts, key = { it.id }) { post ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = post.text,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
