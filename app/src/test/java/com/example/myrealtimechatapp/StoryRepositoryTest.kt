package com.example.myrealtimechatapp

import com.example.myrealtimechatapp.data.Story
import com.example.myrealtimechatapp.data.StoryRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test

class StoryRepositoryTest {
    private val repository = StoryRepositoryImpl()

    @Test
    fun publishStoryRejectsExpiryLongerThan24Hours() {
        val createdAt = 1_000L
        val story = Story(
            ownerId = "owner",
            mediaUrl = "https://example.com/story.jpg",
            createdAt = createdAt,
            expiresAt = createdAt + 86_400_001L
        )

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.publishStory(story) }
        }
    }

    @Test
    fun publishStoryRejectsNonRemoteMediaUrl() {
        val story = Story(
            ownerId = "owner",
            mediaUrl = "data:image/jpeg;base64,abc"
        )

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.publishStory(story) }
        }
    }
}
