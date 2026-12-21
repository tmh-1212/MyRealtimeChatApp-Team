package com.example.myrealtimechatapp.ui.story

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.data.MediaRepository
import com.example.myrealtimechatapp.data.MediaRepositoryImpl
import com.example.myrealtimechatapp.data.Story
import com.example.myrealtimechatapp.data.StoryRepository
import com.example.myrealtimechatapp.data.StoryRepositoryImpl
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class StoriesViewModel(
    private val storyRepository: StoryRepository = StoryRepositoryImpl(),
    private val mediaRepository: MediaRepository = MediaRepositoryImpl()
) : ViewModel() {
    private val auth: FirebaseAuth? by lazy {
        try {
            FirebaseAuth.getInstance()
        } catch (_: Exception) {
            null
        }
    }

    val currentUserId: String
        get() = auth?.currentUser?.uid.orEmpty()

    private val _stories = MutableStateFlow<List<Story>>(emptyList())
    val stories = _stories.asStateFlow()

    private val _isPublishing = MutableStateFlow(false)
    val isPublishing = _isPublishing.asStateFlow()

    private val _feedError = MutableStateFlow<String?>(null)
    val feedError = _feedError.asStateFlow()

    private var storiesJob: Job? = null
    private var storyExpiryJob: Job? = null
    private var observedOwnerIds: List<String> = emptyList()

    fun observeStories(ownerIds: List<String>) {
        val ids = ownerIds.filter(String::isNotBlank).distinct()
        if (ids == observedOwnerIds) return

        observedOwnerIds = ids
        storiesJob?.cancel()
        storyExpiryJob?.cancel()
        _stories.value = emptyList()
        _feedError.value = null
        if (ids.isEmpty()) return

        storiesJob = viewModelScope.launch {
            storyRepository.getStories(ids)
                .catch { error ->
                    Log.e("StoriesViewModel", "Failed to load stories.", error)
                    _feedError.value = "Stories could not be loaded. Check your connection and try again."
                }
                .collect { loadedStories ->
                    _stories.value = loadedStories.filter { it.expiresAt > System.currentTimeMillis() }
                    scheduleStoryExpiry()
                }
        }
    }

    fun retryStories() {
        val ownerIds = observedOwnerIds
        observedOwnerIds = emptyList()
        observeStories(ownerIds)
    }

    fun publishStory(imageUri: Uri, caption: String, onResult: (String?) -> Unit) {
        val ownerId = currentUserId
        if (ownerId.isBlank()) {
            onResult("Sign in before sharing a story.")
            return
        }
        if (_isPublishing.value) return

        viewModelScope.launch {
            _isPublishing.value = true
            try {
                val imageUrl = mediaRepository.uploadStoryImage(imageUri, ownerId)
                val now = System.currentTimeMillis()
                storyRepository.publishStory(
                    Story(
                        ownerId = ownerId,
                        mediaUrl = imageUrl,
                        mediaType = "IMAGE",
                        caption = caption.trim(),
                        createdAt = now,
                        expiresAt = now + STORY_DURATION_MILLIS
                    )
                )
                onResult(null)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("StoriesViewModel", "Failed to publish story.", error)
                onResult(error.message ?: "Story could not be shared. Please try again.")
            } finally {
                _isPublishing.value = false
            }
        }
    }

    fun recordView(story: Story) {
        val viewerId = currentUserId
        if (viewerId.isBlank() || viewerId == story.ownerId) return
        viewModelScope.launch {
            try {
                storyRepository.recordStoryView(story.ownerId, story.id, viewerId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("StoriesViewModel", "Failed to record story view.", error)
            }
        }
    }

    private fun scheduleStoryExpiry() {
        storyExpiryJob?.cancel()
        storyExpiryJob = viewModelScope.launch {
            while (true) {
                val nextExpiry = _stories.value.minOfOrNull { it.expiresAt } ?: return@launch
                delay((nextExpiry - System.currentTimeMillis()).coerceAtLeast(1L))
                val now = System.currentTimeMillis()
                _stories.value = _stories.value.filter { it.expiresAt > now }
            }
        }
    }

    companion object {
        const val STORY_DURATION_MILLIS = 86_400_000L
    }
}
