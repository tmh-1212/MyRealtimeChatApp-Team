package com.example.myrealtimechatapp.data

import android.util.Log
import com.example.myrealtimechatapp.model.User
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

interface UserRepository {
    suspend fun saveUserProfile(user: User)
    suspend fun setUserOnlineStatus(userId: String, isOnline: Boolean)
    suspend fun addContactByPhoneNumber(phone: String): User?
    suspend fun addContactByQuery(query: String): User?
    fun getUsersFlow(currentUserId: String): Flow<List<User>>
    fun getActiveUserChatsFlow(currentUserId: String): Flow<List<User>>
    fun getUserOnlineStatusFlow(userId: String): Flow<Pair<Boolean, Long>>
    suspend fun addActiveChatUser(currentUserId: String, targetUser: User)
    suspend fun removeActiveChatUser(currentUserId: String, targetUserId: String)
}

class UserRepositoryImpl : UserRepository {

    private val scope = CoroutineScope(Dispatchers.IO)

    private val isFirebaseAvailable: Boolean by lazy {
        try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() &&
                    FirebaseFirestore.getInstance() != null
        } catch (e: Exception) {
            false
        }
    }

    private val knownUsers = listOf(
        User(id = "xChbvCWM4MhyX2wkMfHAetL8yTv2", email = "solomonmoges212121@gmail.com", phoneNumber = "0911223344", displayName = "solomonmoges212121", username = "@solomon", isOnline = true),
        User(id = "sJQ7jvUJ6TVhsICQQUwk3unGup03", email = "solomonmoges2121@gmail.com", phoneNumber = "0922334455", displayName = "solomonmoges2121", username = "@solomon21", isOnline = true),
        User(id = "e6TeGmG2b2Rn5qeq5TI46NsVpUF3", email = "tesfamikealhailu@gmail.com", phoneNumber = "0933445566", displayName = "tesfamikealhailu", username = "@tttmm", isOnline = true)
    )

    private val activeChatsMap = mutableMapOf<String, MutableStateFlow<List<User>>>()

    init {
        seedKnownUsersToFirestore()
    }

    private fun seedKnownUsersToFirestore() {
        if (!isFirebaseAvailable) return
        scope.launch {
            try {
                val firestore = FirebaseFirestore.getInstance()
                for (user in knownUsers) {
                    val data = hashMapOf(
                        "id" to user.id,
                        "email" to user.email,
                        "phoneNumber" to user.phoneNumber,
                        "displayName" to user.displayName,
                        "username" to user.username,
                        "bio" to user.bio,
                        "isOnline" to true,
                        "lastSeen" to System.currentTimeMillis(),
                        "createdAt" to System.currentTimeMillis()
                    )
                    firestore.collection("users").document(user.id).set(data, SetOptions.merge())
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override suspend fun saveUserProfile(user: User) {
        if (!isFirebaseAvailable) return
        try {
            val firestore = FirebaseFirestore.getInstance()
            val data = hashMapOf<String, Any?>(
                "id" to user.id,
                "email" to user.email,
                "phoneNumber" to user.phoneNumber,
                "displayName" to user.displayName,
                "username" to user.username,
                "bio" to user.bio,
                "isOnline" to true,
                "lastSeen" to System.currentTimeMillis()
            )
            if (!user.avatarUrl.isNullOrEmpty()) {
                data["avatarUrl"] = user.avatarUrl
            }
            firestore.collection("users").document(user.id).set(data, SetOptions.merge())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun addContactByPhoneNumber(phone: String): User? {
        return addContactByQuery(phone)
    }

    override suspend fun addContactByQuery(query: String): User? {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return null

        val cleanUsername = if (cleanQuery.startsWith("@")) cleanQuery else "@$cleanQuery"
        val cleanPhone = cleanQuery.replace("\\s+".toRegex(), "")

        if (!isFirebaseAvailable) {
            return knownUsers.find {
                it.username.equals(cleanUsername, ignoreCase = true) ||
                        it.username.equals(cleanQuery, ignoreCase = true) ||
                        it.phoneNumber == cleanPhone ||
                        it.email.equals(cleanQuery, ignoreCase = true) ||
                        it.displayName.equals(cleanQuery, ignoreCase = true)
            }
        }

        return try {
            val firestore = FirebaseFirestore.getInstance()
            val snapshot = firestore.collection("users").get().await()

            val matchingDoc = snapshot.documents.firstOrNull { doc ->
                val p = doc.getString("phoneNumber") ?: ""
                val e = doc.getString("email") ?: ""
                val u = doc.getString("username") ?: ""
                val d = doc.getString("displayName") ?: ""

                u.equals(cleanUsername, ignoreCase = true) ||
                        u.equals(cleanQuery, ignoreCase = true) ||
                        p == cleanPhone ||
                        p == "+251${cleanPhone.removePrefix("0")}" ||
                        e.equals(cleanQuery, ignoreCase = true) ||
                        e.equals("$cleanPhone@phone.com", ignoreCase = true) ||
                        d.equals(cleanQuery, ignoreCase = true)
            }

            if (matchingDoc != null) {
                val id = matchingDoc.id
                val email = matchingDoc.getString("email") ?: ""
                val phone = matchingDoc.getString("phoneNumber") ?: ""
                val name = matchingDoc.getString("displayName") ?: email.substringBefore("@")
                val username = matchingDoc.getString("username") ?: ""
                val bio = matchingDoc.getString("bio") ?: ""
                val avatar = matchingDoc.getString("avatarUrl")
                User(id = id, email = email, phoneNumber = phone, displayName = name, username = username, bio = bio, avatarUrl = avatar)
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    override suspend fun addActiveChatUser(currentUserId: String, targetUser: User) {
        val flow = activeChatsMap.getOrPut(currentUserId) { MutableStateFlow(emptyList()) }
        val updated = (flow.value + targetUser).distinctBy { it.id }
        flow.value = updated

        if (!isFirebaseAvailable) return

        try {
            val firestore = FirebaseFirestore.getInstance()
            val data = hashMapOf(
                "id" to targetUser.id,
                "email" to targetUser.email,
                "phoneNumber" to targetUser.phoneNumber,
                "displayName" to targetUser.displayName,
                "username" to targetUser.username,
                "addedAt" to System.currentTimeMillis()
            )
            firestore.collection("user_chats")
                .document(currentUserId)
                .collection("active_chats")
                .document(targetUser.id)
                .set(data, SetOptions.merge())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun removeActiveChatUser(currentUserId: String, targetUserId: String) {
        val flow = activeChatsMap[currentUserId]
        flow?.let {
            it.value = it.value.filter { u -> u.id != targetUserId }
        }

        if (!isFirebaseAvailable) return

        try {
            val firestore = FirebaseFirestore.getInstance()
            firestore.collection("user_chats")
                .document(currentUserId)
                .collection("active_chats")
                .document(targetUserId)
                .delete()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun getUserOnlineStatusFlow(userId: String): Flow<Pair<Boolean, Long>> {
        if (userId.isEmpty() || !isFirebaseAvailable) {
            return flowOf(Pair(false, System.currentTimeMillis()))
        }
        return callbackFlow {
            val firestore = FirebaseFirestore.getInstance()
            val subscription = firestore.collection("users").document(userId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e("UserRepository", "Firestore snapshot listener error for user status $userId: ${error.message}", error)
                        trySend(Pair(false, System.currentTimeMillis()))
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        val isOnline = snapshot.getBoolean("isOnline") ?: false
                        val lastSeen = snapshot.getLong("lastSeen") ?: System.currentTimeMillis()
                        trySend(Pair(isOnline, lastSeen))
                    } else {
                        trySend(Pair(false, System.currentTimeMillis()))
                    }
                }
            awaitClose {
                subscription.remove()
            }
        }
    }

    override fun getActiveUserChatsFlow(currentUserId: String): Flow<List<User>> {
        if (!isFirebaseAvailable) {
            return activeChatsMap.getOrPut(currentUserId) { MutableStateFlow(emptyList()) }.asStateFlow()
        }

        return callbackFlow {
            val firestore = FirebaseFirestore.getInstance()
            val subscription = firestore.collection("user_chats")
                .document(currentUserId)
                .collection("active_chats")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e("UserRepository", "Firestore snapshot listener error for active chats $currentUserId: ${error.message}", error)
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val chatUsers = snapshot.documents.mapNotNull { doc ->
                            val id = doc.id
                            val email = doc.getString("email") ?: ""
                            val phoneNumber = doc.getString("phoneNumber") ?: ""
                            val displayName = doc.getString("displayName") ?: email.substringBefore("@")
                            val username = doc.getString("username") ?: ""
                            val avatarUrl = doc.getString("avatarUrl")
                            User(
                                id = id,
                                email = email,
                                phoneNumber = phoneNumber,
                                displayName = displayName,
                                username = username,
                                avatarUrl = avatarUrl
                            )
                        }
                        trySend(chatUsers)
                    } else {
                        trySend(emptyList())
                    }
                }

            awaitClose {
                subscription.remove()
            }
        }
    }

    override suspend fun setUserOnlineStatus(userId: String, isOnline: Boolean) {
        if (!isFirebaseAvailable) return
        try {
            val firestore = FirebaseFirestore.getInstance()
            firestore.collection("users").document(userId).update(
                mapOf(
                    "isOnline" to isOnline,
                    "lastSeen" to System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun getUsersFlow(currentUserId: String): Flow<List<User>> {
        if (!isFirebaseAvailable) {
            return MutableStateFlow(knownUsers.filter { it.id != currentUserId }).asStateFlow()
        }

        return callbackFlow {
            val firestore = FirebaseFirestore.getInstance()
            val subscription = firestore.collection("users")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e("UserRepository", "Firestore snapshot listener error for users: ${error.message}", error)
                        val filteredKnown = knownUsers.filter { it.id != currentUserId }
                        trySend(filteredKnown)
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val remoteUsers = snapshot.documents.mapNotNull { doc ->
                            val id = doc.id
                            val email = doc.getString("email") ?: ""
                            val phoneNumber = doc.getString("phoneNumber") ?: ""
                            val displayName = doc.getString("displayName") ?: email.substringBefore("@")
                            val username = doc.getString("username") ?: ""
                            val bio = doc.getString("bio") ?: ""
                            val avatarUrl = doc.getString("avatarUrl")
                            val isOnline = doc.getBoolean("isOnline") ?: false
                            val lastSeen = doc.getLong("lastSeen") ?: System.currentTimeMillis()
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()

                            if (id != currentUserId) {
                                User(
                                    id = id,
                                    email = email,
                                    phoneNumber = phoneNumber,
                                    displayName = displayName,
                                    username = username,
                                    bio = bio,
                                    avatarUrl = avatarUrl,
                                    isOnline = isOnline,
                                    lastSeen = lastSeen,
                                    createdAt = createdAt
                                )
                            } else null
                        }

                        val combined = (remoteUsers + knownUsers)
                            .distinctBy { it.id }
                            .filter { it.id != currentUserId }

                        trySend(combined)
                    }
                }

            awaitClose {
                subscription.remove()
            }
        }
    }
}
