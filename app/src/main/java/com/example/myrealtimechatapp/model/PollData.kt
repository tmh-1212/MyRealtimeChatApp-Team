package com.example.myrealtimechatapp.model

data class PollOption(
    val id: String = "",
    val text: String = "",
    val voterIds: List<String> = emptyList()
)

data class PollData(
    val question: String = "",
    val options: List<PollOption> = emptyList(),
    val allowMultipleAnswers: Boolean = false,
    val closed: Boolean = false
)
