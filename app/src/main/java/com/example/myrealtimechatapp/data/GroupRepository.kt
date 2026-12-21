package com.example.myrealtimechatapp.data

import android.util.Log
import com.example.myrealtimechatapp.model.ChatGroup
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

interface GroupRepository {
    suspend fun createGroup(group: ChatGroup): String
    fun getUserGroupsFlow(userId: String): Flow<List<ChatGroup>>
    suspend fun addMember(groupId: String, userId: String, role: String = "member")
    suspend fun removeMember(groupId: String, userId: String)
    suspend fun updateRole(groupId: String, userId: String, role: String)
    suspend fun updatePermissions(groupId: String, permissions: Map<String, Boolean>)
    suspend fun generateInviteCode(groupId: String): String
    suspend fun setChannel(groupId: String, isChannel: Boolean)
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

    private val offlineGroups = MutableStateFlow<List<ChatGroup>>(emptyList())

    override suspend fun createGroup(group: ChatGroup): String {
        val groupId = if (group.id.isEmpty()) UUID.randomUUID().toString() else group.id
        val newGroup = group.copy(id = groupId)

        if (!isFirebaseAvailable) {
            offlineGroups.value = offlineGroups.value + newGroup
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
                "memberRoles" to newGroup.memberRoles,
                "isChannel" to newGroup.isChannel,
                "inviteCode" to newGroup.inviteCode,
                "permissions" to newGroup.permissions,
                "createdAt" to newGroup.createdAt
            )
            firestore.collection("groups").document(groupId).set(data)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return groupId
    }

    override suspend fun addMember(groupId: String, userId: String, role: String) {
        if (!isFirebaseAvailable) return
        val ref = FirebaseFirestore.getInstance().collection("groups").document(groupId)
        ref.update(
            mapOf(
                "memberIds" to FieldValue.arrayUnion(userId),
                "memberRoles.$userId" to role
            )
        ).await()
    }

    override suspend fun removeMember(groupId: String, userId: String) {
        if (!isFirebaseAvailable) return
        val ref = FirebaseFirestore.getInstance().collection("groups").document(groupId)
        ref.update(
            mapOf(
                "memberIds" to FieldValue.arrayRemove(userId),
                "memberRoles.$userId" to FieldValue.delete()
            )
        ).await()
    }

    override suspend fun updateRole(groupId: String, userId: String, role: String) {
        if (!isFirebaseAvailable) return
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
            .update("memberRoles.$userId", role)
            .await()
    }

    override suspend fun updatePermissions(groupId: String, permissions: Map<String, Boolean>) {
        if (!isFirebaseAvailable) return
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
            .update("permissions", permissions)
            .await()
    }

    override suspend fun generateInviteCode(groupId: String): String {
        val code = UUID.randomUUID().toString().replace("-", "").take(12)
        if (isFirebaseAvailable) {
            FirebaseFirestore.getInstance().collection("groups").document(groupId)
                .update(mapOf("inviteCode" to code, "inviteLinkVisibility" to "public"))
                .await()
        }
        return code
    }

    override suspend fun setChannel(groupId: String, isChannel: Boolean) {
        if (!isFirebaseAvailable) return
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
            .update("isChannel", isChannel)
            .await()
    }

    override fun getUserGroupsFlow(userId: String): Flow<List<ChatGroup>> {
        if (!isFirebaseAvailable) {
            return offlineGroups.asStateFlow()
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
                            @Suppress("UNCHECKED_CAST")
                            val memberIds = doc.get("memberIds") as? List<String> ?: emptyList()
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                            @Suppress("UNCHECKED_CAST")
                            val memberRoles = doc.get("memberRoles") as? Map<String, String> ?: emptyMap()
                            val isChannel = doc.getBoolean("isChannel") ?: false
                            val inviteCode = doc.getString("inviteCode") ?: ""
                            @Suppress("UNCHECKED_CAST")
                            val permissions = doc.get("permissions") as? Map<String, Boolean> ?: emptyMap()

                            ChatGroup(
                                id = id,
                                name = name,
                                description = description,
                                adminId = adminId,
                                memberIds = memberIds,
                                createdAt = createdAt,
                                memberRoles = memberRoles,
                                isChannel = isChannel,
                                inviteCode = inviteCode,
                                permissions = permissions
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
