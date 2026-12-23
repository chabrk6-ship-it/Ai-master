package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AppConfig
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ProjectItem
import com.example.model.UsageLog
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val ADMIN_EMAIL = "chabrk6@gmail.com"

class AppRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email == ADMIN_EMAIL && user.isEmailVerified
    }

    suspend fun ensureUserProfile(defaultLanguage: String, defaultTheme: String): Result<UserProfile> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val uid = user.uid
        val userPath = "users/$uid"
        val privatePath = "users/$uid/private/info"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val profile = if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to (user.displayName?.take(100)?.ifBlank { null } ?: "AI Master User"),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "language" to defaultLanguage,
                    "themeMode" to defaultTheme,
                    "role" to "user",
                    "subscriptionTier" to "free",
                    "totalRequests" to 0L,
                    "dailyLimit" to 25L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()

                val email = user.email.orEmpty().take(200)
                val privateRef = docRef.collection("private").document("info")
                privateRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = payload["displayName"] as String,
                    photoUrl = payload["photoUrl"] as? String,
                    language = defaultLanguage,
                    themeMode = defaultTheme
                )
            } else {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(id = uid, userId = uid, displayName = user.displayName ?: "AI Master User")
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$userPath / $privatePath")
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.GET, path, uid); throw error }
        )
    }

    fun observeAppConfig(uid: String): Flow<AppConfig> = flow {
        if (uid.isBlank()) return@flow
        val path = "app_config/global"
        emitAll(
            db.collection("app_config").document("global")
                .snapshots()
                .map { snap ->
                    snap.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AppConfig()
                }
                .catch { error ->
                    // Missing doc or permission issue falls back to default config model without crashing UI
                    logFlowError(error, OperationType.GET, path, uid)
                    emit(AppConfig())
                }
        )
    }

    suspend fun updateUserPreferences(language: String? = null, themeMode: String? = null): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val docPath = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (language != null) updates["language"] = language
            if (themeMode != null) updates["themeMode"] = themeMode
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordUsage(
        studioType: String,
        toolId: String,
        modelName: String,
        approxTokens: Long,
        status: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val logRef = db.collection("usage_logs").document()
        return try {
            logRef.set(
                mapOf(
                    "userId" to uid,
                    "studioType" to studioType,
                    "toolId" to toolId.take(64),
                    "modelName" to modelName.take(80),
                    "approxTokens" to approxTokens.coerceIn(0L, 500_000L),
                    "status" to if (status == "error") "error" else "success",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "totalRequests" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logRef.path)
            Result.failure(e)
        }
    }

    // --- Conversations ---
    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observeMessages(uid: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        if (uid.isBlank() || conversationId.isBlank()) return@flow
        val path = "users/$uid/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    suspend fun createConversation(botId: String, title: String, modelName: String): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val ref = db.collection("users").document(uid).collection("conversations").document()
        return try {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "botId" to botId.take(64),
                    "title" to title.take(140).ifBlank { "Conversation" },
                    "lastMessage" to "",
                    "modelName" to modelName.take(80),
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        text: String,
        attachmentLabel: String?,
        modelName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val convRef = db.collection("users").document(uid).collection("conversations").document(conversationId)
        val msgRef = convRef.collection("messages").document()
        return try {
            val safeText = text.take(24_500).ifBlank { " " }
            val payload = mapOf(
                "userId" to uid,
                "role" to if (role == "model") "model" else "user",
                "text" to safeText,
                "attachmentLabel" to attachmentLabel?.take(200),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            msgRef.set(payload).await()
            convRef.update(
                mapOf(
                    "lastMessage" to safeText.take(390),
                    "modelName" to modelName.take(80),
                    "messageCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val docRef = db.collection("users").document(uid).collection("conversations").document(conversationId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Projects ---
    fun observeProjects(uid: String): Flow<List<ProjectItem>> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ProjectItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    suspend fun saveProject(
        studioType: String,
        toolId: String,
        title: String,
        prompt: String,
        outputText: String,
        outputFormat: String,
        modelName: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val ref = db.collection("users").document(uid).collection("projects").document()
        return try {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "studioType" to studioType,
                    "toolId" to toolId.take(64),
                    "title" to title.take(160).ifBlank { toolId },
                    "prompt" to prompt.take(8_000),
                    "outputText" to outputText.take(59_000),
                    "outputFormat" to outputFormat.take(32).ifBlank { "txt" },
                    "modelName" to modelName.take(80),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Admin Operations ---
    fun observeAllUsers(uid: String): Flow<List<UserProfile>> = flow {
        if (uid.isBlank() || !isCurrentUserAdmin()) return@flow
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap -> snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, "users", uid); throw error }
        )
    }

    fun observeAllUsageLogs(uid: String): Flow<List<UsageLog>> = flow {
        if (uid.isBlank() || !isCurrentUserAdmin()) return@flow
        emitAll(
            db.collection("usage_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(200)
                .snapshots()
                .map { snap -> snap.toObjects(UsageLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.LIST, "usage_logs", uid); throw error }
        )
    }

    suspend fun adminUpdateUserSubscription(
        targetUserId: String,
        tier: String,
        dailyLimit: Long
    ): Result<Unit> {
        val docPath = "users/$targetUserId"
        return try {
            requireUserId()
            require(tier in listOf("free", "pro", "enterprise")) { "Invalid tier" }
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "subscriptionTier" to tier,
                    "dailyLimit" to dailyLimit.coerceIn(1L, 1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun adminSaveAppConfig(config: AppConfig): Result<Unit> {
        val docPath = "app_config/global"
        return try {
            requireUserId()
            db.collection("app_config").document("global").set(
                mapOf(
                    "defaultModel" to config.defaultModel.take(80),
                    "fallbackModel" to config.fallbackModel.take(80),
                    "maintenanceMode" to config.maintenanceMode,
                    "bannerEnabled" to config.bannerEnabled,
                    "announcementAr" to config.announcementAr.take(300),
                    "announcementFr" to config.announcementFr.take(300),
                    "announcementEn" to config.announcementEn.take(300),
                    "freeDailyLimit" to config.freeDailyLimit.coerceIn(1L, 100_000L),
                    "proDailyLimit" to config.proDailyLimit.coerceIn(1L, 1_000_000L),
                    "disabledBots" to config.disabledBots.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val ex = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(ex, op, path)
        }
    }
}
