package com.example.myrealtimechatapp.model

data class ChatGroup(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val adminId: String = "",
    val memberIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val avatarUrl: String? = null
)
