package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ApprovalStatus {
  PENDING,
  APPROVED,
  REJECTED;

  companion object {
    fun fromRaw(raw: String?): ApprovalStatus =
      entries.firstOrNull { it.name == raw } ?: PENDING
  }
}

enum class UserRole {
  USER,
  ADMIN;

  companion object {
    fun fromRaw(raw: String?): UserRole =
      entries.firstOrNull { it.name == raw } ?: USER
  }
}

enum class MessageType {
  TEXT,
  IMAGE,
  VOICE;

  companion object {
    fun fromRaw(raw: String?): MessageType =
      entries.firstOrNull { it.name == raw } ?: TEXT
  }
}

enum class MessageStatus {
  SENT,
  DELIVERED,
  SEEN;

  companion object {
    fun fromRaw(raw: String?): MessageStatus =
      entries.firstOrNull { it.name == raw } ?: SENT
  }
}

enum class CallType {
  VOICE,
  VIDEO;

  companion object {
    fun fromRaw(raw: String?): CallType =
      entries.firstOrNull { it.name == raw } ?: VOICE
  }
}

enum class CallStatus {
  RINGING,
  ACCEPTED,
  REJECTED,
  ENDED,
  MISSED;

  companion object {
    fun fromRaw(raw: String?): CallStatus =
      entries.firstOrNull { it.name == raw } ?: ENDED
  }
}

@Keep
@IgnoreExtraProperties
data class UserPrivate(
  @DocumentId val id: String = "",
  val uid: String = "",
  val email: String = "",
  val username: String = "",
  val usernameLower: String = "",
  val displayName: String = "",
  val bio: String = "",
  val avatarBase64: String? = null,
  val avatarPreset: String = "AMETHYST",
  val passwordSalt: String = "",
  val passwordHash: String = "",
  val approvalStatus: String = ApprovalStatus.PENDING.name,
  val role: String = UserRole.USER.name,
  val online: Boolean = false,
  @ServerTimestamp val lastSeenAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val approvalEnum: ApprovalStatus get() = ApprovalStatus.fromRaw(approvalStatus)
  val roleEnum: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class UserDirectory(
  @DocumentId val id: String = "",
  val uid: String = "",
  val username: String = "",
  val usernameLower: String = "",
  val displayName: String = "",
  val bio: String = "",
  val avatarBase64: String? = null,
  val avatarPreset: String = "AMETHYST",
  val approvalStatus: String = ApprovalStatus.PENDING.name,
  val online: Boolean = false,
  @ServerTimestamp val lastSeenAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val approvalEnum: ApprovalStatus get() = ApprovalStatus.fromRaw(approvalStatus)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
  @DocumentId val id: String = "",
  val participantUids: List<String> = emptyList(),
  val createdBy: String = "",
  val lastMessageText: String = "",
  val lastMessageType: String = "NONE",
  val lastMessageSenderId: String = "",
  @ServerTimestamp val lastMessageAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun peerUid(myUid: String): String =
    participantUids.firstOrNull { it != myUid } ?: ""
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
  @DocumentId val id: String = "",
  val conversationId: String = "",
  val participantUids: List<String> = emptyList(),
  val senderId: String = "",
  val recipientId: String = "",
  val type: String = MessageType.TEXT.name,
  val text: String = "",
  val mediaBase64: String? = null,
  val durationMs: Long? = null,
  val waveform: List<Long>? = null,
  val status: String = MessageStatus.SENT.name,
  @ServerTimestamp val deliveredAt: Timestamp? = null,
  @ServerTimestamp val seenAt: Timestamp? = null,
  @ServerTimestamp val editedAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val messageType: MessageType get() = MessageType.fromRaw(type)
  val messageStatus: MessageStatus get() = MessageStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class CallSession(
  @DocumentId val id: String = "",
  val callerId: String = "",
  val callerUsername: String = "",
  val callerDisplayName: String = "",
  val calleeId: String = "",
  val calleeUsername: String = "",
  val calleeDisplayName: String = "",
  val participantUids: List<String> = emptyList(),
  val callType: String = CallType.VOICE.name,
  val status: String = CallStatus.RINGING.name,
  val offerSdp: String? = null,
  val answerSdp: String? = null,
  val durationSec: Long = 0L,
  @ServerTimestamp val endedAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val typeEnum: CallType get() = CallType.fromRaw(callType)
  val statusEnum: CallStatus get() = CallStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
  @DocumentId val id: String = "",
  val senderId: String = "",
  val participantUids: List<String> = emptyList(),
  val sdpMid: String = "",
  val sdpMLineIndex: Long = 0L,
  val candidate: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserBlock(
  @DocumentId val id: String = "",
  val blockerId: String = "",
  val blockedId: String = "",
  val blockedUsername: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserReport(
  @DocumentId val id: String = "",
  val reporterId: String = "",
  val reportedUserId: String = "",
  val reportedUsername: String = "",
  val conversationId: String? = null,
  val reason: String = "",
  val details: String = "",
  val status: String = "OPEN",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}
