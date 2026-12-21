package com.example.myrealtimechatapp.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

data class BotCommand(val command: String = "", val description: String = "")

interface BotRepository {
    suspend fun registerBot(userId: String, botName: String, commands: List<BotCommand>)
    suspend fun submitCallback(botId: String, userId: String, callbackData: String)
}

class BotRepositoryImpl : BotRepository {
    override suspend fun registerBot(userId: String, botName: String, commands: List<BotCommand>) {
        FirebaseFirestore.getInstance().collection("bots").document(userId).set(mapOf(
            "botId" to userId,
            "botName" to botName,
            "commands" to commands.map { mapOf("command" to it.command, "description" to it.description) },
            "enabled" to true
        )).await()
    }

    override suspend fun submitCallback(botId: String, userId: String, callbackData: String) {
        FirebaseFirestore.getInstance().collection("bot_callbacks").add(mapOf(
            "botId" to botId,
            "userId" to userId,
            "callbackData" to callbackData.take(2000),
            "createdAt" to System.currentTimeMillis(),
            "status" to "PENDING"
        )).await()
    }
}
