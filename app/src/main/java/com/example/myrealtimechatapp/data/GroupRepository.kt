package com.example.myrealtimechatapp.data

import android.util.Log
import com.example.myrealtimechatapp.model.ChatGroup
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

interface GroupRepository {
    suspend fun createGroup(group: ChatGroup): String
    fun getUserGroupsFlow(userId: String): Flow<List<ChatGroup>>
}

class GroupRepositoryImpl : GroupRepository {

    private val isFirebaseAvailable: Boolean by lazy {
        try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() &&
                    FirebaseFirestore.getInstance() != null
        } catch (e: Exception) {
            false
        }
    }

    private val mockGroups = MutableStateFlow<List<ChatGroup>>(
        listOf(
            ChatGroup(
                id = "group_family",
                name = "👥 የቤተሰብ ቡድን (Family Group)",
                description = "የቤተሰብ መላላኪያ",
                adminId = "user_me",
                memberIds = listOf("user_me", "user_abebe", "user_kebede")
            )
        )
    )

    override suspend fun createGroup(group: ChatGroup): String {
        val groupId = if (group.id.isEmpty()) UUID.randomUUID().toString() else group.id
        val newGroup = group.copy(id = groupId)

        if (!isFirebaseAvailable) {
            mockGroups.value = mockGroups.value + newGroup
            return groupId
        }

        try {
            val firestore = FirebaseFirestore.getInstance()
            val data = hashMapOf(
                "id" to newGroup.id,
                "name" to newGroup.name,
                "description" to newGroup.description,
                "adminId" to newGroup.adminId,
                "memberIds" to newGroup.memberIds,
                "avatarUrl" to newGroup.avatarUrl,
                "createdAt" to newGroup.createdAt
            )
            firestore.collection("groups").document(groupId).set(data)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return groupId
    }

    override fun getUserGroupsFlow(userId: String): Flow<List<ChatGroup>> {
        if (!isFirebaseAvailable) {
            return mockGroups.asStateFlow()
        }

        return callbackFlow {
            val firestore = FirebaseFirestore.getInstance()
            val subscription = firestore.collection("groups")
                .whereArrayContains("memberIds", userId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e("GroupRepository", "Firestore snapshot listener error for user groups $userId: ${error.message}", error)
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val groups = snapshot.documents.mapNotNull { doc ->
                            val id = doc.id
                            val name = doc.getString("name") ?: ""
                            val description = doc.getString("description") ?: ""
                            val adminId = doc.getString("adminId") ?: ""
                            val avatarUrl = doc.getString("avatarUrl")
                            @Suppress("UNCHECKED_CAST")
                            val memberIds = doc.get("memberIds") as? List<String> ?: emptyList()
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()

                            ChatGroup(
                                id = id,
                                name = name,
                                description = description,
                                adminId = adminId,
                                memberIds = memberIds,
                                avatarUrl = avatarUrl,
                                createdAt = createdAt
                            )
                        }
                        trySend(groups)
                    }
                }

            awaitClose {
                subscription.remove()
            }
        }
    }
}
