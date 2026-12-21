package com.example.myrealtimechatapp.model

data class ChatGroup(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val adminId: String = "",
    val memberIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val memberRoles: Map<String, String> = emptyMap(),
    val isChannel: Boolean = false,
    val inviteCode: String = "",
    val permissions: Map<String, Boolean> = mapOf(
        "sendMessages" to true,
        "sendMedia" to true,
        "inviteUsers" to true,
        "pinMessages" to false,
        "manageMembers" to false
    )
)
