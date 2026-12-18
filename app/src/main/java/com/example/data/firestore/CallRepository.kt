package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.IceCandidateRecord
import com.example.data.model.UserDirectory
import com.example.data.model.UserPrivate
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CallRepository(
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
      ?: throw IllegalStateException("User must be signed in before calling.")

  fun observeCalls(uid: String): Flow<List<CallSession>> = flow {
    if (uid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    emitAll(
      db.collection("calls")
        .whereArrayContains("participantUids", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(
            CallSession::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val toLog = fsErr ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.LIST, "calls")
          }
          throw error
        }
    )
  }

  fun observeCall(callId: String): Flow<CallSession?> = flow {
    if (callId.isBlank()) {
      emit(null)
      return@flow
    }
    val ref = db.collection("calls").document(callId)
    emitAll(
      ref.snapshots().map { snap ->
        if (snap.exists()) {
          snap.toObject(
            CallSession::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        } else null
      }.catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val toLog = fsErr ?: (error as? Exception)
        if (toLog != null) {
          handleFirestoreError(toLog, OperationType.GET, ref.path)
        }
        throw error
      }
    )
  }

  fun observeIceCandidates(callId: String, uid: String): Flow<List<IceCandidateRecord>> = flow {
    if (callId.isBlank() || uid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "calls/$callId/candidates"
    emitAll(
      db.collection("calls")
        .document(callId)
        .collection("candidates")
        .whereArrayContains("participantUids", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(
            IceCandidateRecord::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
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

  suspend fun startCall(
    caller: UserPrivate,
    callee: UserDirectory,
    callType: CallType,
    offerSdp: String?,
  ): Result<CallSession> {
    var path = "calls"
    return try {
      val uid = requireUserId()
      val ref = db.collection("calls").document()
      path = ref.path
      val participants = listOf(uid, callee.uid).sorted()
      val payload =
        mapOf(
          "callerId" to uid,
          "callerUsername" to caller.username,
          "callerDisplayName" to caller.displayName,
          "calleeId" to callee.uid,
          "calleeUsername" to callee.username,
          "calleeDisplayName" to callee.displayName,
          "participantUids" to participants,
          "callType" to callType.name,
          "status" to CallStatus.RINGING.name,
          "offerSdp" to offerSdp?.take(31_500),
          "durationSec" to 0L,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>
      ref.set(payload).await()
      val created =
        ref.get().await().toObject(
          CallSession::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ) ?: error("Call failed to initialize")
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun acceptCall(callId: String, answerSdp: String?): Result<Unit> {
    val path = "calls/$callId"
    return try {
      requireUserId()
      val updates =
        mapOf(
          "status" to CallStatus.ACCEPTED.name,
          "answerSdp" to answerSdp?.take(31_500),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>
      db.collection("calls").document(callId).update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun rejectCall(callId: String): Result<Unit> {
    val path = "calls/$callId"
    return try {
      requireUserId()
      db.collection("calls")
        .document(callId)
        .update(
          mapOf(
            "status" to CallStatus.REJECTED.name,
            "endedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun endCall(callId: String, durationSec: Long, missed: Boolean): Result<Unit> {
    val path = "calls/$callId"
    return try {
      requireUserId()
      val finalStatus = if (missed) CallStatus.MISSED.name else CallStatus.ENDED.name
      db.collection("calls")
        .document(callId)
        .update(
          mapOf(
            "status" to finalStatus,
            "durationSec" to durationSec.coerceIn(0L, 86_400L),
            "endedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun sendIceCandidate(
    callId: String,
    participantUids: List<String>,
    sdpMid: String,
    sdpMLineIndex: Int,
    candidate: String,
  ): Result<Unit> {
    var path = "calls/$callId/candidates"
    return try {
      val uid = requireUserId()
      val ref = db.collection("calls").document(callId).collection("candidates").document()
      path = ref.path
      ref.set(
        mapOf(
          "senderId" to uid,
          "participantUids" to participantUids,
          "sdpMid" to sdpMid.take(64),
          "sdpMLineIndex" to sdpMLineIndex.toLong(),
          "candidate" to candidate.take(2048),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteCall(callId: String): Result<Unit> {
    val path = "calls/$callId"
    return try {
      requireUserId()
      db.collection("calls").document(callId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteAllCallsForUser(): Result<Int> {
    val path = "calls"
    return try {
      val uid = requireUserId()
      val snap =
        db.collection("calls")
          .whereArrayContains("participantUids", uid)
          .get()
          .await()
      val docs = snap.documents
      if (docs.isEmpty()) return Result.success(0)
      docs.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { doc -> batch.delete(doc.reference) }
        batch.commit().await()
      }
      Result.success(docs.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
}
