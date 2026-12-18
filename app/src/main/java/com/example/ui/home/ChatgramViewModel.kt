package com.example.ui.home

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AuthRepository
import com.example.data.firestore.CallRepository
import com.example.data.firestore.ChatRepository
import com.example.data.model.ApprovalStatus
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.MessageType
import com.example.data.model.UiState
import com.example.data.model.UserDirectory
import com.example.data.model.UserPrivate
import com.example.data.model.UserReport
import com.example.data.model.UserRole
import com.example.notifications.ChatgramNotificationManager
import com.example.webrtc.WebRtcCallController
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatgramViewModel(
  private val authRepository: AuthRepository,
  private val chatRepository: ChatRepository,
  private val callRepository: CallRepository,
  val currentUserId: String,
  private val notificationManager: ChatgramNotificationManager? = null,
) : ViewModel() {

  val userPrivateState: StateFlow<UiState<UserPrivate?>> =
    authRepository
      .observeUserPrivate(currentUserId)
      .map<UserPrivate?, UiState<UserPrivate?>> { UiState.Success(it) }
      .catch { error ->
        val fsErr =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        Log.w(TAG, "Error observing user profile", root)
        emit(UiState.Error(root.message ?: "Failed to load profile"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading,
      )

  private val approvedUserFlow =
    userPrivateState.map { state ->
      (state as? UiState.Success)?.data?.takeIf { it.approvalEnum == ApprovalStatus.APPROVED }
    }

  val approvedUsers: StateFlow<List<UserDirectory>> =
    approvedUserFlow
      .flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else chatRepository.observeApprovedUsers().catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val conversations: StateFlow<List<Conversation>> =
    approvedUserFlow
      .flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else chatRepository.observeConversations(currentUserId).catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val blocksState: StateFlow<Pair<Set<String>, Set<String>>> =
    approvedUserFlow
      .flatMapLatest { user ->
        if (user == null) flowOf(emptySet<String>() to emptySet())
        else chatRepository.observeBlocks(currentUserId).catch { emit(emptySet<String>() to emptySet()) }
      }
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        emptySet<String>() to emptySet(),
      )

  val calls: StateFlow<List<CallSession>> =
    approvedUserFlow
      .flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else callRepository.observeCalls(currentUserId).catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val adminDirectoryUsers: StateFlow<List<UserDirectory>> =
    approvedUserFlow
      .flatMapLatest { user ->
        if (user == null || user.roleEnum != UserRole.ADMIN) flowOf(emptyList())
        else authRepository.observeAdminDirectoryUsers().catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val adminReports: StateFlow<List<UserReport>> =
    approvedUserFlow
      .flatMapLatest { user ->
        if (user == null || user.roleEnum != UserRole.ADMIN) flowOf(emptyList())
        else authRepository.observeAdminReports().catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  private val _activeConversationId = MutableStateFlow<String?>(null)
  val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

  val activeMessages: StateFlow<UiState<List<ChatMessage>>> =
    _activeConversationId
      .flatMapLatest { convId ->
        if (convId.isNullOrBlank()) {
          flowOf(UiState.Success(emptyList()))
        } else {
          chatRepository
            .observeMessages(currentUserId, convId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
              val fsErr =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (fsErr == null && error is CancellationException) throw error
              emit(UiState.Error((fsErr ?: error).message ?: "Failed to load messages"))
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(emptyList()),
      )

  private val _activeCallId = MutableStateFlow<String?>(null)
  val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

  val activeCallSession: StateFlow<CallSession?> =
    _activeCallId
      .flatMapLatest { callId ->
        if (callId.isNullOrBlank()) flowOf(null)
        else callRepository.observeCall(callId).catch { emit(null) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

  val incomingRingingCall: StateFlow<CallSession?> =
    calls
      .map { list ->
        list.firstOrNull {
          it.calleeId == currentUserId &&
            it.statusEnum == CallStatus.RINGING &&
            it.id != _activeCallId.value
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

  private val _isSessionUnlocked = MutableStateFlow(false)
  val isSessionUnlocked: StateFlow<Boolean> = _isSessionUnlocked.asStateFlow()

  private val _toastMessage = MutableStateFlow<String?>(null)
  val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

  private val _webRtcController = MutableStateFlow<WebRtcCallController?>(null)
  val webRtcController: StateFlow<WebRtcCallController?> = _webRtcController.asStateFlow()

  private val _callElapsedSec = MutableStateFlow(0L)
  val callElapsedSec: StateFlow<Long> = _callElapsedSec.asStateFlow()

  private val _isAppInForeground = MutableStateFlow(true)
  private var hasMessageBaseline = false
  private val lastKnownConvTimestamps = mutableMapOf<String, Long>()
  private var lastNotifiedRingingCallId: String? = null

  private var callIceJob: Job? = null
  private var callTimerJob: Job? = null
  private var callWatcherJob: Job? = null
  private var callTimeoutJob: Job? = null

  init {
    viewModelScope.launch {
      approvedUserFlow
        .flatMapLatest { user ->
          if (user == null) {
            hasMessageBaseline = false
            lastKnownConvTimestamps.clear()
            flowOf<List<Conversation>?>(null)
          } else {
            chatRepository
              .observeConversations(currentUserId)
              .map<List<Conversation>, List<Conversation>?> { it }
              .catch { emit(null) }
          }
        }
        .collect { convList ->
          if (convList == null) return@collect

          if (!hasMessageBaseline) {
            convList.forEach { conv ->
              lastKnownConvTimestamps[conv.id] = conv.lastMessageAt?.toDate()?.time ?: 0L
            }
            hasMessageBaseline = true
          } else {
            val usersByUid = approvedUsers.value.associateBy { it.uid }
            convList.forEach { conv ->
              val currentTsMs = conv.lastMessageAt?.toDate()?.time ?: 0L
              val prevTsMs = lastKnownConvTimestamps[conv.id] ?: 0L
              if (currentTsMs > prevTsMs) {
                lastKnownConvTimestamps[conv.id] = currentTsMs
                val fromPeer =
                  conv.lastMessageSenderId.isNotBlank() &&
                    conv.lastMessageSenderId != currentUserId &&
                    conv.lastMessageType != "NONE"
                val viewingThisChat =
                  _isAppInForeground.value &&
                    _isSessionUnlocked.value &&
                    _activeConversationId.value == conv.id
                if (fromPeer && !viewingThisChat) {
                  val peer = usersByUid[conv.lastMessageSenderId]
                  val preview =
                    when (conv.lastMessageType) {
                      "IMAGE" -> "Sent a photo"
                      "VOICE" -> "Sent a voice message"
                      else -> conv.lastMessageText.ifBlank { "New private message" }
                    }
                  notificationManager?.notifyNewMessage(
                    conversationId = conv.id,
                    senderUid = conv.lastMessageSenderId,
                    senderDisplayName = peer?.displayName ?: "",
                    senderUsername = peer?.username ?: "",
                    previewText = preview,
                    hideSensitiveContent = !_isSessionUnlocked.value,
                  )
                }
              }
            }
          }

          if (_isSessionUnlocked.value) {
            convList
              .filter {
                it.lastMessageSenderId != currentUserId && it.lastMessageSenderId.isNotBlank()
              }
              .forEach { conv ->
                launch { chatRepository.markConversationDelivered(conv.id) }
              }
          }
        }
    }

    viewModelScope.launch {
      incomingRingingCall.collect { call ->
        if (call != null) {
          val shouldNotify =
            (!_isAppInForeground.value || !_isSessionUnlocked.value) &&
              call.id != lastNotifiedRingingCallId
          if (shouldNotify) {
            notificationManager?.notifyIncomingCall(
              callId = call.id,
              callerDisplayName = call.callerDisplayName,
              callerUsername = call.callerUsername,
              isVideo = call.typeEnum == CallType.VIDEO,
            )
          }
          lastNotifiedRingingCallId = call.id
        } else {
          lastNotifiedRingingCallId?.let { notificationManager?.cancelCallNotification(it) }
          lastNotifiedRingingCallId = null
        }
      }
    }
  }

  fun setAppForeground(inForeground: Boolean) {
    _isAppInForeground.value = inForeground
    if (inForeground) {
      val openConv = _activeConversationId.value
      if (!openConv.isNullOrBlank() && _isSessionUnlocked.value) {
        notificationManager?.cancelMessageNotification(openConv)
      }
    }
  }

  fun unlockSession() {
    _isSessionUnlocked.value = true
    setPresence(true)
    _activeConversationId.value?.let { notificationManager?.cancelMessageNotification(it) }
  }

  fun lockSession() {
    _isSessionUnlocked.value = false
    setPresence(false)
  }

  fun clearToast() {
    _toastMessage.value = null
  }

  fun showToast(message: String) {
    _toastMessage.value = message
  }

  fun setPresence(online: Boolean) {
    if (!_isSessionUnlocked.value && online) return
    viewModelScope.launch { authRepository.updatePresence(currentUserId, online) }
  }

  fun openConversationWithPeer(peerUid: String, onOpened: (String) -> Unit) {
    viewModelScope.launch {
      chatRepository
        .ensureConversation(peerUid)
        .onSuccess { convId ->
          _activeConversationId.value = convId
          notificationManager?.cancelMessageNotification(convId)
          onOpened(convId)
        }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not open conversation"
        }
    }
  }

  fun setActiveConversationId(conversationId: String?) {
    _activeConversationId.value = conversationId
    if (!conversationId.isNullOrBlank()) {
      notificationManager?.cancelMessageNotification(conversationId)
    }
  }

  fun markDeliveredForConversation(conversationId: String, messages: List<ChatMessage>) {
    viewModelScope.launch { chatRepository.markMessagesDelivered(conversationId, messages) }
  }

  fun markSeenForConversation(conversationId: String, messages: List<ChatMessage>) {
    viewModelScope.launch { chatRepository.markMessagesSeen(conversationId, messages) }
  }

  fun sendTextMessage(conversationId: String, recipientId: String, text: String) {
    viewModelScope.launch {
      chatRepository
        .sendMessage(
          conversationId = conversationId,
          recipientId = recipientId,
          type = MessageType.TEXT,
          text = text,
        )
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Failed to send message"
        }
    }
  }

  fun sendImageMessage(conversationId: String, recipientId: String, base64: String, caption: String) {
    viewModelScope.launch {
      chatRepository
        .sendMessage(
          conversationId = conversationId,
          recipientId = recipientId,
          type = MessageType.IMAGE,
          text = caption,
          mediaBase64 = base64,
        )
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Failed to send image"
        }
    }
  }

  fun sendVoiceMessage(
    conversationId: String,
    recipientId: String,
    base64: String,
    durationMs: Long,
    waveform: List<Long>,
  ) {
    viewModelScope.launch {
      chatRepository
        .sendMessage(
          conversationId = conversationId,
          recipientId = recipientId,
          type = MessageType.VOICE,
          text = "Voice note",
          mediaBase64 = base64,
          durationMs = durationMs,
          waveform = waveform,
        )
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Failed to send voice note"
        }
    }
  }

  fun deleteOwnMessage(conversationId: String, messageId: String) {
    viewModelScope.launch {
      chatRepository
        .deleteOwnMessage(conversationId, messageId)
        .onSuccess { _toastMessage.value = "Message deleted" }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not delete message"
        }
    }
  }

  fun clearMyMessages(conversationId: String) {
    viewModelScope.launch {
      chatRepository
        .clearMyMessagesInConversation(conversationId)
        .onSuccess { count ->
          _toastMessage.value =
            if (count > 0) "Deleted $count sent message${if (count == 1) "" else "s"}"
            else "No sent messages to delete"
        }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not clear messages"
        }
    }
  }

  fun blockUser(peer: UserDirectory) {
    viewModelScope.launch {
      chatRepository
        .blockUser(peer)
        .onSuccess { _toastMessage.value = "Blocked @${peer.username}" }
        .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "Block failed" }
    }
  }

  fun unblockUser(peerUid: String, username: String) {
    viewModelScope.launch {
      chatRepository
        .unblockUser(peerUid)
        .onSuccess { _toastMessage.value = "Unblocked @$username" }
        .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "Unblock failed" }
    }
  }

  fun reportUser(peer: UserDirectory, conversationId: String?, reason: String, details: String) {
    viewModelScope.launch {
      chatRepository
        .reportUser(peer, conversationId, reason, details)
        .onSuccess { _toastMessage.value = "Report submitted for admin review" }
        .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "Report failed" }
    }
  }

  fun updateProfile(
    displayName: String,
    bio: String,
    avatarBase64: String?,
    avatarPreset: String,
    onSuccess: () -> Unit,
  ) {
    viewModelScope.launch {
      authRepository
        .updateProfile(displayName, bio, avatarBase64, avatarPreset)
        .onSuccess {
          _toastMessage.value = "Profile updated"
          onSuccess()
        }
        .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "Update failed" }
    }
  }

  fun approveOrRejectUser(targetUid: String, approve: Boolean) {
    viewModelScope.launch {
      authRepository
        .setUserApprovalStatus(targetUid, approve)
        .onSuccess {
          _toastMessage.value = if (approve) "User approved" else "User declined"
        }
        .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "Action failed" }
    }
  }

  fun updateReportStatus(reportId: String, status: String) {
    viewModelScope.launch {
      authRepository
        .updateReportStatus(reportId, status)
        .onSuccess { _toastMessage.value = "Report marked $status" }
        .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "Failed to update report" }
    }
  }

  // --- Voice & Video Calling (WebRTC + Firestore Signaling) ---

  fun startOutgoingCall(context: Context, callee: UserDirectory, callType: CallType) {
    val me = (userPrivateState.value as? UiState.Success)?.data ?: return
    val (blockedByMe, blockedMe) = blocksState.value
    if (blockedByMe.contains(callee.uid) || blockedMe.contains(callee.uid)) {
      _toastMessage.value = "Calls are disabled while a user block is active"
      return
    }
    if (_activeCallId.value != null) return

    viewModelScope.launch {
      val participants = listOf(currentUserId, callee.uid).sorted()
      var createdCallId: String? = null
      val pendingIce = mutableListOf<Triple<String, Int, String>>()

      val controller =
        WebRtcCallController(context.applicationContext) { sdpMid, sdpMLineIndex, candidate ->
          val cid = createdCallId
          if (cid != null) {
            viewModelScope.launch {
              callRepository.sendIceCandidate(cid, participants, sdpMid, sdpMLineIndex, candidate)
            }
          } else {
            pendingIce.add(Triple(sdpMid, sdpMLineIndex, candidate))
          }
        }
      controller.initialize(isVideoCall = callType == CallType.VIDEO)
      _webRtcController.value = controller

      val offerSdp = controller.createOfferSdp()
      callRepository
        .startCall(caller = me, callee = callee, callType = callType, offerSdp = offerSdp)
        .onSuccess { session ->
          createdCallId = session.id
          _activeCallId.value = session.id
          pendingIce.forEach { (mid, idx, cand) ->
            viewModelScope.launch {
              callRepository.sendIceCandidate(session.id, participants, mid, idx, cand)
            }
          }
          pendingIce.clear()
          observeActiveCallSignaling(session.id, controller, isCaller = true)
          startUnansweredTimeout(session.id)
        }
        .onFailure { err ->
          cleanupCallResources()
          _toastMessage.value = err.localizedMessage ?: "Failed to start call"
        }
    }
  }

  fun acceptIncomingCall(context: Context, call: CallSession) {
    if (_activeCallId.value != null) return
    _activeCallId.value = call.id
    viewModelScope.launch {
      val controller =
        WebRtcCallController(context.applicationContext) { sdpMid, sdpMLineIndex, candidate ->
          viewModelScope.launch {
            callRepository.sendIceCandidate(
              call.id,
              call.participantUids,
              sdpMid,
              sdpMLineIndex,
              candidate,
            )
          }
        }
      controller.initialize(isVideoCall = call.typeEnum == CallType.VIDEO)
      _webRtcController.value = controller

      val answerSdp =
        if (!call.offerSdp.isNullOrBlank()) {
          controller.acceptOfferAndCreateAnswer(call.offerSdp)
        } else null

      callRepository
        .acceptCall(call.id, answerSdp)
        .onSuccess {
          observeActiveCallSignaling(call.id, controller, isCaller = false)
          startCallDurationTimer()
        }
        .onFailure { err ->
          cleanupCallResources()
          _toastMessage.value = err.localizedMessage ?: "Could not answer call"
        }
    }
  }

  fun rejectIncomingCall(call: CallSession) {
    viewModelScope.launch {
      callRepository.rejectCall(call.id)
    }
  }

  fun endActiveCall() {
    val callId = _activeCallId.value ?: return
    val session = activeCallSession.value
    val duration = _callElapsedSec.value
    val wasNeverAnswered = session?.statusEnum == CallStatus.RINGING
    viewModelScope.launch {
      callRepository.endCall(callId, durationSec = duration, missed = wasNeverAnswered)
      cleanupCallResources()
    }
  }

  private fun startUnansweredTimeout(callId: String) {
    callTimeoutJob?.cancel()
    callTimeoutJob =
      viewModelScope.launch {
        delay(35_000L)
        val current = activeCallSession.value
        if (_activeCallId.value == callId && current?.statusEnum == CallStatus.RINGING) {
          callRepository.endCall(callId, durationSec = 0L, missed = true)
          _toastMessage.value = "Call unanswered"
          cleanupCallResources()
        }
      }
  }

  private fun observeActiveCallSignaling(
    callId: String,
    controller: WebRtcCallController,
    isCaller: Boolean,
  ) {
    callIceJob?.cancel()
    callIceJob =
      viewModelScope.launch {
        callRepository.observeIceCandidates(callId, currentUserId).collect { list ->
          list.filter { it.senderId != currentUserId }.forEach { ice ->
            controller.addRemoteIceCandidate(ice.sdpMid, ice.sdpMLineIndex.toInt(), ice.candidate)
          }
        }
      }

    callWatcherJob?.cancel()
    callWatcherJob =
      viewModelScope.launch {
        callRepository.observeCall(callId).collect { session ->
          if (session == null) return@collect
          if (isCaller && session.statusEnum == CallStatus.ACCEPTED) {
            callTimeoutJob?.cancel()
            if (!session.answerSdp.isNullOrBlank()) {
              controller.applyRemoteAnswer(session.answerSdp)
            }
            if (callTimerJob == null) {
              startCallDurationTimer()
            }
          }
          if (
            session.statusEnum == CallStatus.REJECTED ||
              session.statusEnum == CallStatus.ENDED ||
              session.statusEnum == CallStatus.MISSED
          ) {
            cleanupCallResources()
          }
        }
      }
  }

  private fun startCallDurationTimer() {
    callTimerJob?.cancel()
    _callElapsedSec.value = 0L
    callTimerJob =
      viewModelScope.launch {
        while (true) {
          delay(1000L)
          _callElapsedSec.value += 1L
        }
      }
  }

  private fun cleanupCallResources() {
    callTimeoutJob?.cancel()
    callTimeoutJob = null
    callTimerJob?.cancel()
    callTimerJob = null
    callIceJob?.cancel()
    callIceJob = null
    callWatcherJob?.cancel()
    callWatcherJob = null
    _webRtcController.value?.release()
    _webRtcController.value = null
    _activeCallId.value = null
    _callElapsedSec.value = 0L
  }

  override fun onCleared() {
    super.onCleared()
    cleanupCallResources()
  }

  companion object {
    private const val TAG = "ChatgramVM"
    private const val STOP_TIMEOUT_MS = 5000L
  }
}
