package com.example.myrealtimechatapp.data

import android.util.Log
import com.example.myrealtimechatapp.model.ChatGroup
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

interface GroupRepository {
    suspend fun createGroup(group: ChatGroup): String
    fun getUserGroupsFlow(userId: String): Flow<List<ChatGroup>>
    suspend fun addMember(groupId: String, userId: String)
    suspend fun removeMember(groupId: String, userId: String)
    suspend fun updateRole(groupId: String, userId: String, role: String)
    suspend fun updatePermissions(groupId: String, permissions: Map<String, Boolean>)
    suspend fun generateInviteCode(groupId: String): String
    suspend fun joinByInviteCode(inviteCode: String, userId: String): String
    suspend fun setChannel(groupId: String, isChannel: Boolean)
}

class GroupRepositoryImpl : GroupRepository {

    private companion object {
        val ALLOWED_MEMBER_ROLES = setOf("member", "moderator")
        val ALLOWED_PERMISSIONS = setOf("sendMessages", "sendMedia", "inviteUsers", "pinMessages", "manageMembers")
    }

    private val isFirebaseAvailable: Boolean by lazy {
        try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() &&
                    FirebaseFirestore.getInstance() != null
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun createGroup(group: ChatGroup): String {
        require(group.name.trim().length in 2..80) { "Group name must be between 2 and 80 characters." }
        require(group.description.length <= 500) { "Group description must be 500 characters or fewer." }
        require(group.adminId.isNotBlank() && group.adminId in group.memberIds) {
            "The group administrator must be included as a member."
        }
        check(isFirebaseAvailable) { "Group creation requires a Firebase connection." }

        val groupId = if (group.id.isEmpty()) UUID.randomUUID().toString() else group.id
        val newGroup = group.copy(id = groupId)
        val data = hashMapOf(
            "id" to newGroup.id,
            "name" to newGroup.name.trim(),
            "description" to newGroup.description.trim(),
            "adminId" to newGroup.adminId,
            "memberIds" to newGroup.memberIds.distinct(),
            "memberRoles" to newGroup.memberRoles,
            "isChannel" to false,
            "inviteCode" to newGroup.inviteCode,
            "permissions" to newGroup.permissions,
            "createdAt" to newGroup.createdAt
        )
        FirebaseFirestore.getInstance().collection("groups").document(groupId).set(data).await()
        return groupId
    }

    override suspend fun addMember(groupId: String, userId: String) {
        require(groupId.isNotBlank() && userId.isNotBlank()) { "Group and member are required." }
        check(isFirebaseAvailable) { "Group membership changes require Firebase." }
        val ref = FirebaseFirestore.getInstance().collection("groups").document(groupId)
        ref.update("memberIds", FieldValue.arrayUnion(userId)).await()
    }

    override suspend fun removeMember(groupId: String, userId: String) {
        require(groupId.isNotBlank() && userId.isNotBlank()) { "Group and member are required." }
        check(isFirebaseAvailable) { "Group membership changes require Firebase." }
        val ref = FirebaseFirestore.getInstance().collection("groups").document(groupId)
        ref.update(
            mapOf(
                "memberIds" to FieldValue.arrayRemove(userId),
                "memberRoles.$userId" to FieldValue.delete()
            )
        ).await()
    }

    override suspend fun updateRole(groupId: String, userId: String, role: String) {
        require(groupId.isNotBlank() && userId.isNotBlank()) { "Group and member are required." }
        require(role in ALLOWED_MEMBER_ROLES) { "Unsupported group member role." }
        check(isFirebaseAvailable) { "Group role changes require Firebase." }
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
            .update("memberRoles.$userId", role)
            .await()
    }

    override suspend fun updatePermissions(groupId: String, permissions: Map<String, Boolean>) {
        require(groupId.isNotBlank()) { "A group is required." }
        require(permissions.keys.all { it in ALLOWED_PERMISSIONS }) { "Unsupported group permission." }
        check(isFirebaseAvailable) { "Group permission changes require Firebase." }
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
            .update("permissions", permissions)
            .await()
    }

    override suspend fun generateInviteCode(groupId: String): String {
        require(groupId.isNotBlank()) { "A group is required." }
        check(isFirebaseAvailable) { "Invite links require Firebase." }
        val code = UUID.randomUUID().toString().replace("-", "").take(12)
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
            .update(mapOf("inviteCode" to code, "inviteLinkVisibility" to "public"))
            .await()
        return code
    }

    override suspend fun joinByInviteCode(inviteCode: String, userId: String): String {
        val code = inviteCode.trim()
        require(code.isNotBlank() && userId.isNotBlank()) { "An invite code and signed-in user are required." }
        check(isFirebaseAvailable) { "Joining a group requires Firebase." }
        val matches = FirebaseFirestore.getInstance().collection("groups")
            .whereEqualTo("inviteCode", code)
            .whereEqualTo("inviteLinkVisibility", "public")
            .limit(1)
            .get()
            .await()
        val group = matches.documents.firstOrNull()
            ?: throw IllegalArgumentException("This invite code is invalid or has expired.")
        FirebaseFirestore.getInstance().runTransaction { transaction ->
            val current = transaction.get(group.reference)
            val members = current.get("memberIds") as? List<*>
                ?: throw IllegalStateException("The group member list is invalid.")
            if (userId !in members) {
                val roles = mutableMapOf<String, String>()
                (current.get("memberRoles") as? Map<*, *>)?.forEach { (key, value) ->
                    if (key is String && value is String) roles[key] = value
                }
                roles[userId] = "member"
                transaction.update(
                    group.reference,
                    mapOf(
                        "memberIds" to FieldValue.arrayUnion(userId),
                        "memberRoles" to roles
                    )
                )
            }
        }.await()
        return group.id
    }

    override suspend fun setChannel(groupId: String, isChannel: Boolean) {
        require(groupId.isNotBlank()) { "A group is required." }
        check(isFirebaseAvailable) { "Group updates require Firebase." }
        FirebaseFirestore.getInstance().collection("groups").document(groupId)
            .update("isChannel", isChannel)
            .await()
    }

    override fun getUserGroupsFlow(userId: String): Flow<List<ChatGroup>> {
        if (!isFirebaseAvailable) return flowOf(emptyList())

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
