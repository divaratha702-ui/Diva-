package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.crypto.PasswordHasher
import com.example.data.model.ApprovalStatus
import com.example.data.model.UserDirectory
import com.example.data.model.UserPrivate
import com.example.data.model.UserReport
import com.example.data.model.UserRole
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

class AuthRepository(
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
      ?: throw IllegalStateException("User must be signed in with Google before accessing Chatgram.")

  fun observeUserPrivate(uid: String): Flow<UserPrivate?> = flow {
    if (uid.isBlank()) {
      emit(null)
      return@flow
    }
    val docRef = db.collection("users").document(uid)
    emitAll(
      docRef.snapshots().map { snapshot ->
        if (snapshot.exists()) {
          snapshot.toObject(
            UserPrivate::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        } else {
          null
        }
      }.catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val toLog = fsErr ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
          handleFirestoreError(toLog, OperationType.GET, docRef.path)
        }
        throw error
      }
    )
  }

  suspend fun isUsernameAvailable(username: String): Result<Boolean> {
    val clean = username.trim().lowercase()
    if (!clean.matches(Regex("^[a-z0-9_.]{3,24}$"))) {
      return Result.failure(IllegalArgumentException("Username must be 3-24 chars (letters, numbers, _ or .)"))
    }
    return try {
      requireUserId()
      val snap = db.collection("usernames").document(clean).get().await()
      Result.success(!snap.exists())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, "usernames/$clean")
      Result.failure(e)
    }
  }

  suspend fun registerChatgramAccount(
    username: String,
    displayName: String,
    password: String,
    bio: String,
    avatarBase64: String?,
    avatarPreset: String,
  ): Result<UserPrivate> {
    val cleanUsername = username.trim()
    val usernameLower = cleanUsername.lowercase()
    val cleanDisplayName = displayName.trim()
    val cleanBio = bio.trim()

    if (!usernameLower.matches(Regex("^[a-z0-9_.]{3,24}$"))) {
      return Result.failure(IllegalArgumentException("Username must be 3–24 characters using letters, numbers, _ or ."))
    }
    if (cleanDisplayName.isEmpty() || cleanDisplayName.length > 50) {
      return Result.failure(IllegalArgumentException("Display name must be 1–50 characters"))
    }
    if (password.length < 6) {
      return Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
    }
    if (cleanBio.length > 160) {
      return Result.failure(IllegalArgumentException("Bio cannot exceed 160 characters"))
    }
    if (avatarBase64 != null && avatarBase64.length > 120_000) {
      return Result.failure(IllegalArgumentException("Profile picture is too large"))
    }

    var docPath = "users"
    return try {
      val currentUser = auth.currentUser ?: error("Sign in with Google first")
      val uid = currentUser.uid
      val email = currentUser.email ?: "$uid@chatgram.private"
      docPath = "users/$uid"

      val existingUsername = db.collection("usernames").document(usernameLower).get().await()
      if (existingUsername.exists() && existingUsername.getString("uid") != uid) {
        return Result.failure(IllegalStateException("Username @$cleanUsername is already taken"))
      }

      val isBootstrapAdmin =
        email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && currentUser.isEmailVerified
      val approvalStatus =
        if (isBootstrapAdmin) ApprovalStatus.APPROVED.name else ApprovalStatus.PENDING.name
      val role = if (isBootstrapAdmin) UserRole.ADMIN.name else UserRole.USER.name

      val salt = PasswordHasher.generateSalt()
      val hash = PasswordHasher.hashPassword(password, salt)

      val privatePayload =
        mapOf(
          "uid" to uid,
          "email" to email,
          "username" to cleanUsername,
          "usernameLower" to usernameLower,
          "displayName" to cleanDisplayName,
          "bio" to cleanBio,
          "avatarBase64" to avatarBase64,
          "avatarPreset" to avatarPreset,
          "passwordSalt" to salt,
          "passwordHash" to hash,
          "approvalStatus" to approvalStatus,
          "role" to role,
          "online" to true,
          "lastSeenAt" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val directoryPayload =
        mapOf(
          "uid" to uid,
          "username" to cleanUsername,
          "usernameLower" to usernameLower,
          "displayName" to cleanDisplayName,
          "bio" to cleanBio,
          "avatarBase64" to avatarBase64,
          "avatarPreset" to avatarPreset,
          "approvalStatus" to approvalStatus,
          "online" to true,
          "lastSeenAt" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val usernamePayload =
        mapOf(
          "uid" to uid,
          "username" to cleanUsername,
          "createdAt" to FieldValue.serverTimestamp(),
        )

      val batch = db.batch()
      batch.set(db.collection("users").document(uid), privatePayload)
      batch.set(db.collection("user_directory").document(uid), directoryPayload)
      batch.set(db.collection("usernames").document(usernameLower), usernamePayload)
      if (isBootstrapAdmin) {
        batch.set(
          db.collection("admins").document(uid),
          mapOf(
            "uid" to uid,
            "email" to email,
            "createdAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.commit().await()

      val created =
        db.collection("users").document(uid).get().await().toObject(
          UserPrivate::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ) ?: error("Profile created but failed to reload")
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  fun verifyCredentials(user: UserPrivate, enteredUsername: String, enteredPassword: String): Boolean {
    val cleanUsername = enteredUsername.trim().removePrefix("@").lowercase()
    if (cleanUsername != user.usernameLower) return false
    return PasswordHasher.verify(enteredPassword, user.passwordSalt, user.passwordHash)
  }

  suspend fun updateProfile(
    displayName: String,
    bio: String,
    avatarBase64: String?,
    avatarPreset: String,
  ): Result<Unit> {
    val cleanDisplay = displayName.trim()
    val cleanBio = bio.trim()
    if (cleanDisplay.isEmpty() || cleanDisplay.length > 50) {
      return Result.failure(IllegalArgumentException("Display name must be 1–50 characters"))
    }
    if (cleanBio.length > 160) {
      return Result.failure(IllegalArgumentException("Bio cannot exceed 160 characters"))
    }
    if (avatarBase64 != null && avatarBase64.length > 120_000) {
      return Result.failure(IllegalArgumentException("Profile image exceeds limit"))
    }

    var docPath = "users"
    return try {
      val uid = requireUserId()
      docPath = "users/$uid"
      val privateUpdate =
        mapOf(
          "displayName" to cleanDisplay,
          "bio" to cleanBio,
          "avatarBase64" to avatarBase64,
          "avatarPreset" to avatarPreset,
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val dirUpdate =
        mapOf(
          "displayName" to cleanDisplay,
          "bio" to cleanBio,
          "avatarBase64" to avatarBase64,
          "avatarPreset" to avatarPreset,
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val batch = db.batch()
      batch.update(db.collection("users").document(uid), privateUpdate)
      batch.update(db.collection("user_directory").document(uid), dirUpdate)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updatePresence(uid: String, online: Boolean): Result<Unit> {
    if (uid.isBlank()) return Result.success(Unit)
    return try {
      val currentUid = auth.currentUser?.uid ?: return Result.success(Unit)
      if (currentUid != uid) return Result.success(Unit)
      val userSnap = db.collection("users").document(uid).get().await()
      if (!userSnap.exists()) return Result.success(Unit)

      val updates =
        mapOf(
          "online" to online,
          "lastSeenAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      val batch = db.batch()
      batch.update(db.collection("users").document(uid), updates)
      batch.update(db.collection("user_directory").document(uid), updates)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, "user_directory/$uid")
      Result.failure(e)
    }
  }

  fun observeAdminDirectoryUsers(): Flow<List<UserDirectory>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("user_directory")
        .snapshots()
        .map { snap ->
          snap.toObjects(
            UserDirectory::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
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

  suspend fun setUserApprovalStatus(targetUid: String, approve: Boolean): Result<Unit> {
    var docPath = "users/$targetUid"
    return try {
      requireUserId()
      val nextStatus =
        if (approve) ApprovalStatus.APPROVED.name else ApprovalStatus.REJECTED.name
      val batch = db.batch()
      batch.update(
        db.collection("users").document(targetUid),
        mapOf("approvalStatus" to nextStatus, "updatedAt" to FieldValue.serverTimestamp()),
      )
      batch.update(
        db.collection("user_directory").document(targetUid),
        mapOf("approvalStatus" to nextStatus, "updatedAt" to FieldValue.serverTimestamp()),
      )
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  fun observeAdminReports(): Flow<List<UserReport>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("reports")
        .snapshots()
        .map { snap ->
          snap.toObjects(
            UserReport::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.createdAt }
        }
        .catch { error ->
          val fsErr =
            generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val toLog = fsErr ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.LIST, "reports")
          }
          throw error
        }
    )
  }

  suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> {
    return try {
      requireUserId()
      db.collection("reports")
        .document(reportId)
        .update(mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
      Result.failure(e)
    }
  }

  companion object {
    const val BOOTSTRAP_ADMIN_EMAIL = "divakar.skilljobbie@gmail.com"
  }
}
