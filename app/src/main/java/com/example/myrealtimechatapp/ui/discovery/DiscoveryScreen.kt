package com.example.myrealtimechatapp.ui.discovery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myrealtimechatapp.data.ChannelRepository
import com.example.myrealtimechatapp.data.ChannelRepositoryImpl
import com.example.myrealtimechatapp.data.PublicChannel
import com.example.myrealtimechatapp.data.PublicProfileRepositoryImpl
import com.example.myrealtimechatapp.ui.theme.BrandBlue
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoveryScreen(
    onBackClick: () -> Unit,
    channelRepository: ChannelRepository = remember { ChannelRepositoryImpl() }
) {
    val scope = rememberCoroutineScope()
    val currentUserId = remember { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    val publicProfileRepository = remember { PublicProfileRepositoryImpl() }
    var query by remember { mutableStateOf("") }
    var channels by remember { mutableStateOf<List<PublicChannel>>(emptyList()) }
    var profileName by remember { mutableStateOf<String?>(null) }
    var channelError by remember { mutableStateOf<String?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var selectedChannel by remember { mutableStateOf<PublicChannel?>(null) }
    var isCreatingChannel by remember { mutableStateOf(false) }
    var showCreateChannel by remember { mutableStateOf(false) }
    var newChannelName by remember { mutableStateOf("") }
    var newChannelDescription by remember { mutableStateOf("") }
    var createChannelError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(channelRepository) {
        channelRepository.getPublicChannels()
            .catch { failure ->
                if (failure is CancellationException) throw failure
                channelError = "Public channels could not be loaded."
            }
            .collect {
                channels = it
                channelError = null
            }
    }

    selectedChannel?.let { channel ->
        ChannelDetailScreen(
            channel = channel,
            currentUserId = currentUserId,
            onBackClick = { selectedChannel = null },
            repository = channelRepository
        )
        return
    }

    if (showCreateChannel) {
        AlertDialog(
            onDismissRequest = { if (!isCreatingChannel) showCreateChannel = false },
            title = { Text("Create a public channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newChannelName,
                        onValueChange = { if (it.length <= 80) newChannelName = it },
                        label = { Text("Channel name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newChannelDescription,
                        onValueChange = { if (it.length <= 500) newChannelDescription = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 4
                    )
                    createChannelError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isCreatingChannel = true
                        createChannelError = null
                        scope.launch {
                            try {
                                val channelId = channelRepository.createChannel(
                                    currentUserId,
                                    newChannelName,
                                    newChannelDescription
                                )
                                val channel = PublicChannel(
                                    id = channelId,
                                    ownerId = currentUserId,
                                    name = newChannelName.trim(),
                                    description = newChannelDescription.trim(),
                                    createdAt = System.currentTimeMillis()
                                )
                                showCreateChannel = false
                                newChannelName = ""
                                newChannelDescription = ""
                                selectedChannel = channel
                            } catch (failure: CancellationException) {
                                throw failure
                            } catch (failure: Exception) {
                                createChannelError = failure.message ?: "Channel could not be created."
                            } finally {
                                isCreatingChannel = false
                            }
                        }
                    },
                    enabled = !isCreatingChannel && newChannelName.trim().length >= 2
                ) {
                    if (isCreatingChannel) CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    else Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateChannel = false }, enabled = !isCreatingChannel) {
                    Text("Cancel")
                }
            }
        )
    }

    val filteredChannels = channels.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true) ||
                it.description.contains(query, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Discover", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrandBlue,
                    titleContentColor = androidx.compose.ui.graphics.Color.White,
                    navigationIconContentColor = androidx.compose.ui.graphics.Color.White,
                    actionIconContentColor = androidx.compose.ui.graphics.Color.White
                ),
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        createChannelError = null
                        showCreateChannel = true
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Create channel")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    profileName = null
                    searchError = null
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("Search username or public channel") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    profileName = null
                    searchError = null
                    scope.launch {
                        try {
                            val profile = publicProfileRepository.findPublicProfile(query.trim())
                            profileName = profile?.let {
                                "${it.displayName} (${it.username})"
                            } ?: "No public profile found"
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            searchError = failure.message ?: "Profile search failed."
                        }
                    }
                },
                enabled = query.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Search profiles")
            }
            profileName?.let { Text(it, modifier = Modifier.padding(vertical = 12.dp)) }
            searchError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Public channels", style = MaterialTheme.typography.titleMedium)
            channelError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filteredChannels, key = { it.id }) { channel ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { selectedChannel = channel },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null)
                            Spacer(modifier = Modifier.size(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(channel.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    channel.description.ifBlank { "Public broadcast channel" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2
                                )
                            }
                            TextButton(onClick = { selectedChannel = channel }) { Text("Open") }
                        }
                    }
                }
                if (filteredChannels.isEmpty() && channelError == null) {
                    item {
                        Text(
                            "No public channels found.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                }
            }
        }
    }
}
