package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.ApprovalStatus
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.MessageStatus
import com.example.data.model.MessageType
import com.example.data.model.UserBlock
import com.example.data.model.UserDirectory
import com.google.firebase.Timestamp
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChatRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in before accessing chats.")

  fun observeApprovedUsers(): Flow<List<UserDirectory>> = flow {
    val uid = requireUserId()
    val query =
      db.collection("user_directory").whereEqualTo("approvalStatus", ApprovalStatus.APPROVED.name)
    emitAll(
      query.snapshots().map { snap ->
        snap.toObjects(
          UserDirectory::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ).sortedBy { it.usernameLower }
      }.catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val toLog = fsErr ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
          handleFirestoreError(toLog, OperationType.LIST, "user_directory")
        }
        throw error
      }
    )
  }

  fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
    if (uid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val query = db.collection("conversations").whereArrayContains("participantUids", uid)
    emitAll(
      query.snapshots().map { snap ->
        snap.toObjects(
          Conversation::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ).sortedByDescending { it.lastMessageAt ?: it.createdAt ?: Timestamp(0, 0) }
      }.catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val toLog = fsErr ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
          handleFirestoreError(toLog, OperationType.LIST, "conversations")
        }
        throw error
      }
    )
  }

  fun observeMessages(uid: String, conversationId: String): Flow<List<ChatMessage>> = flow {
    if (uid.isBlank() || conversationId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "conversations/$conversationId/messages"
    val query =
      db.collection("conversations")
        .document(conversationId)
        .collection("messages")
        .whereArrayContains("participantUids", uid)
    emitAll(
      query.snapshots().map { snap ->
        snap.toObjects(
          ChatMessage::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ).sortedBy { it.createdAt ?: Timestamp.now() }
      }.catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val toLog = fsErr ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
          handleFirestoreError(toLog, OperationType.LIST, path)
        }
        throw error
      }
    )
  }

  fun observeBlocks(uid: String): Flow<Pair<Set<String>, Set<String>>> = flow {
    if (uid.isBlank()) {
      emit(emptySet<String>() to emptySet())
      return@flow
    }
    val blockedByMeFlow =
      db.collection("blocks")
        .whereEqualTo("blockerId", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(UserBlock::class.java).map { it.blockedId }.toSet()
        }
    val blockedMeFlow =
      db.collection("blocks")
        .whereEqualTo("blockedId", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(UserBlock::class.java).map { it.blockerId }.toSet()
        }
    emitAll(
      combine(blockedByMeFlow, blockedMeFlow) { byMe, me -> byMe to me }.catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val toLog = fsErr ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
          handleFirestoreError(toLog, OperationType.LIST, "blocks")
        }
        throw error
      }
    )
  }

  suspend fun ensureConversation(peerUid: String): Result<String> {
    var path = "conversations"
    return try {
      val uid = requireUserId()
      require(peerUid.isNotBlank() && peerUid != uid) { "Invalid conversation recipient" }
      val convId = deterministicConversationId(uid, peerUid)
      path = "conversations/$convId"
      val docRef = db.collection("conversations").document(convId)
      val existing = docRef.get().await()
      if (!existing.exists()) {
        val participants = listOf(uid, peerUid).sorted()
        val payload =
          mapOf(
            "participantUids" to participants,
            "createdBy" to uid,
            "lastMessageText" to "",
            "lastMessageType" to "NONE",
            "lastMessageSenderId" to uid,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        docRef.set(payload).await()
      }
      Result.success(convId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun sendMessage(
    conversationId: String,
    recipientId: String,
    type: MessageType,
    text: String,
    mediaBase64: String? = null,
    durationMs: Long? = null,
    waveform: List<Long>? = null,
  ): Result<Unit> {
    val cleanText = text.trim()
    if (type == MessageType.TEXT && cleanText.isEmpty()) {
      return Result.failure(IllegalArgumentException("Message cannot be empty"))
    }
    if (cleanText.length > 2000) {
      return Result.failure(IllegalArgumentException("Message exceeds 2000 characters"))
    }
    if (mediaBase64 != null && mediaBase64.length > 350_000) {
      return Result.failure(IllegalArgumentException("Attachment too large"))
    }

    var path = "conversations/$conversationId/messages"
    return try {
      val uid = requireUserId()
      val participants = listOf(uid, recipientId).sorted()
      val convRef = db.collection("conversations").document(conversationId)
      val msgRef = convRef.collection("messages").document()
      path = msgRef.path

      val msgPayload =
        mapOf(
          "conversationId" to conversationId,
          "participantUids" to participants,
          "senderId" to uid,
          "recipientId" to recipientId,
          "type" to type.name,
          "text" to cleanText,
          "mediaBase64" to mediaBase64,
          "durationMs" to durationMs,
          "waveform" to waveform,
          "status" to MessageStatus.SENT.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val previewText =
        when (type) {
          MessageType.TEXT -> cleanText.take(120)
          MessageType.IMAGE -> "Photo"
          MessageType.VOICE -> "Voice message"
        }

      val convExists = convRef.get().await().exists()
      val batch = db.batch()
      if (!convExists) {
        batch.set(
          convRef,
          mapOf(
            "participantUids" to participants,
            "createdBy" to uid,
            "lastMessageText" to previewText,
            "lastMessageType" to type.name,
            "lastMessageSenderId" to uid,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      } else {
        batch.update(
          convRef,
          mapOf(
            "lastMessageText" to previewText,
            "lastMessageType" to type.name,
            "lastMessageSenderId" to uid,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.set(msgRef, msgPayload)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun markMessagesDelivered(
    conversationId: String,
    messages: List<ChatMessage>,
  ): Result<Unit> {
    return try {
      val uid = requireUserId()
      val pending =
        messages.filter {
          it.recipientId == uid && it.messageStatus == MessageStatus.SENT && it.id.isNotBlank()
        }
      if (pending.isEmpty()) return Result.success(Unit)
      val batch = db.batch()
      pending.take(25).forEach { msg ->
        val ref =
          db.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .document(msg.id)
        batch.update(
          ref,
          mapOf(
            "status" to MessageStatus.DELIVERED.name,
            "deliveredAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages")
      Result.failure(e)
    }
  }

  suspend fun markConversationDelivered(conversationId: String): Result<Unit> {
    return try {
      val uid = requireUserId()
      val snap =
        db.collection("conversations")
          .document(conversationId)
          .collection("messages")
          .whereArrayContains("participantUids", uid)
          .get()
          .await()
      val msgs =
        snap.toObjects(
          ChatMessage::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
      markMessagesDelivered(conversationId, msgs)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, "conversations/$conversationId/messages")
      Result.failure(e)
    }
  }

  suspend fun markMessagesSeen(
    conversationId: String,
    messages: List<ChatMessage>,
  ): Result<Unit> {
    return try {
      val uid = requireUserId()
      val unseen =
        messages.filter {
          it.recipientId == uid && it.messageStatus != MessageStatus.SEEN && it.id.isNotBlank()
        }
      if (unseen.isEmpty()) return Result.success(Unit)
      val batch = db.batch()
      unseen.take(30).forEach { msg ->
        val ref =
          db.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .document(msg.id)
        val updates = mutableMapOf<String, Any>(
          "status" to MessageStatus.SEEN.name,
          "seenAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (msg.deliveredAt == null) {
          updates["deliveredAt"] = FieldValue.serverTimestamp()
        }
        batch.update(ref, updates)
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages")
      Result.failure(e)
    }
  }

  suspend fun editOwnTextMessage(
    conversationId: String,
    messageId: String,
    newText: String,
  ): Result<Unit> {
    val cleanText = newText.trim()
    if (cleanText.isEmpty()) {
      return Result.failure(IllegalArgumentException("Message cannot be empty"))
    }
    if (cleanText.length > 2000) {
      return Result.failure(IllegalArgumentException("Message exceeds 2000 characters"))
    }
    val path = "conversations/$conversationId/messages/$messageId"
    return try {
      val uid = requireUserId()
      val convRef = db.collection("conversations").document(conversationId)
      convRef
        .collection("messages")
        .document(messageId)
        .update(
          mapOf(
            "text" to cleanText,
            "editedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      refreshConversationPreview(convRef, uid)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteMessageForEveryone(conversationId: String, messageId: String): Result<Unit> {
    val path = "conversations/$conversationId/messages/$messageId"
    return try {
      val uid = requireUserId()
      val convRef = db.collection("conversations").document(conversationId)
      convRef.collection("messages").document(messageId).delete().await()
      refreshConversationPreview(convRef, uid)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteOwnMessage(conversationId: String, messageId: String): Result<Unit> =
    deleteMessageForEveryone(conversationId, messageId)

  suspend fun deleteAllMessagesInConversation(conversationId: String): Result<Int> {
    val path = "conversations/$conversationId/messages"
    return try {
      val uid = requireUserId()
      val convRef = db.collection("conversations").document(conversationId)
      val snap =
        convRef
          .collection("messages")
          .whereArrayContains("participantUids", uid)
          .get()
          .await()

      val allDocs = snap.documents
      if (allDocs.isNotEmpty()) {
        allDocs.chunked(400).forEach { chunk ->
          val batch = db.batch()
          chunk.forEach { doc -> batch.delete(doc.reference) }
          batch.commit().await()
        }
      }

      refreshConversationPreview(convRef, uid)
      Result.success(allDocs.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteConversationForEveryone(conversationId: String): Result<Unit> {
    val path = "conversations/$conversationId"
    return try {
      val uid = requireUserId()
      val convRef = db.collection("conversations").document(conversationId)
      val snap =
        convRef
          .collection("messages")
          .whereArrayContains("participantUids", uid)
          .get()
          .await()
      if (snap.documents.isNotEmpty()) {
        snap.documents.chunked(400).forEach { chunk ->
          val batch = db.batch()
          chunk.forEach { doc -> batch.delete(doc.reference) }
          batch.commit().await()
        }
      }
      convRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteAllConversationsForEveryone(): Result<Int> {
    val path = "conversations"
    return try {
      val uid = requireUserId()
      val convSnap =
        db.collection("conversations")
          .whereArrayContains("participantUids", uid)
          .get()
          .await()
      var deletedCount = 0
      for (convDoc in convSnap.documents) {
        val convRef = convDoc.reference
        val msgSnap =
          convRef
            .collection("messages")
            .whereArrayContains("participantUids", uid)
            .get()
            .await()
        if (msgSnap.documents.isNotEmpty()) {
          msgSnap.documents.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { doc -> batch.delete(doc.reference) }
            batch.commit().await()
          }
        }
        convRef.delete().await()
        deletedCount++
      }
      Result.success(deletedCount)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun clearMyMessagesInConversation(conversationId: String): Result<Int> =
    deleteAllMessagesInConversation(conversationId)

  private suspend fun refreshConversationPreview(
    convRef: com.google.firebase.firestore.DocumentReference,
    uid: String,
  ) {
    runCatching {
      val remainingSnap =
        convRef
          .collection("messages")
          .whereArrayContains("participantUids", uid)
          .get()
          .await()
      val remainingMsgs =
        remainingSnap.toObjects(
          ChatMessage::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
      val latest = remainingMsgs.maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
      val updates =
        if (latest != null) {
          val preview =
            when (latest.messageType) {
              MessageType.TEXT -> latest.text.trim().take(120)
              MessageType.IMAGE -> "Photo"
              MessageType.VOICE -> "Voice message"
            }
          mapOf(
            "lastMessageText" to preview,
            "lastMessageType" to latest.messageType.name,
            "lastMessageSenderId" to latest.senderId,
            "lastMessageAt" to (latest.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        } else {
          mapOf(
            "lastMessageText" to "",
            "lastMessageType" to "NONE",
            "lastMessageSenderId" to uid,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        }
      convRef.update(updates).await()
    }
  }

  suspend fun blockUser(peer: UserDirectory): Result<Unit> {
    var path = "blocks"
    return try {
      val uid = requireUserId()
      val blockId = "${uid}_${peer.uid}"
      path = "blocks/$blockId"
      db.collection("blocks")
        .document(blockId)
        .set(
          mapOf(
            "blockerId" to uid,
            "blockedId" to peer.uid,
            "blockedUsername" to peer.username,
            "createdAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun unblockUser(peerUid: String): Result<Unit> {
    var path = "blocks"
    return try {
      val uid = requireUserId()
      val blockId = "${uid}_${peerUid}"
      path = "blocks/$blockId"
      db.collection("blocks").document(blockId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun reportUser(
    peer: UserDirectory,
    conversationId: String?,
    reason: String,
    details: String,
  ): Result<Unit> {
    val cleanReason = reason.trim()
    val cleanDetails = details.trim()
    if (cleanReason.length < 3 || cleanReason.length > 80) {
      return Result.failure(IllegalArgumentException("Reason must be 3–80 characters"))
    }
    if (cleanDetails.length > 500) {
      return Result.failure(IllegalArgumentException("Details cannot exceed 500 characters"))
    }
    var path = "reports"
    return try {
      val uid = requireUserId()
      val ref = db.collection("reports").document()
      path = ref.path
      val payload =
        mapOf(
          "reporterId" to uid,
          "reportedUserId" to peer.uid,
          "reportedUsername" to peer.username,
          "conversationId" to conversationId,
          "reason" to cleanReason,
          "details" to cleanDetails,
          "status" to "OPEN",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>
      ref.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  companion object {
    fun deterministicConversationId(uidA: String, uidB: String): String =
      if (uidA <= uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"
  }
}
