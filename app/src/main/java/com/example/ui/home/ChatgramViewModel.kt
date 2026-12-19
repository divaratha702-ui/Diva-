package com.example.ui.home

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AuthRepository
import com.example.data.firestore.CallRepository
import com.example.data.firestore.ChatRepository
import com.example.data.local.ChatgramPreferencesStore
import com.example.data.local.UserLocalPreferences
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
  private val preferencesStore: ChatgramPreferencesStore? = null,
) : ViewModel() {

  private data class ApprovedSessionKey(val uid: String, val role: UserRole)

  private val _retryTrigger = MutableStateFlow(0)

  val userPrivateState: StateFlow<UiState<UserPrivate?>> =
    _retryTrigger
      .flatMapLatest {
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
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading,
      )

  private val approvedSessionKeyFlow =
    userPrivateState
      .map { state ->
        (state as? UiState.Success)?.data
          ?.takeIf { it.approvalEnum == ApprovalStatus.APPROVED }
          ?.let { ApprovedSessionKey(it.uid, it.roleEnum) }
      }
      .distinctUntilChanged()

  val approvedUsers: StateFlow<List<UserDirectory>> =
    approvedSessionKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(emptyList())
        else chatRepository.observeApprovedUsers().catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val localPrefs: StateFlow<UserLocalPreferences> =
    (preferencesStore?.observeUserPreferences(currentUserId)
      ?: flowOf(UserLocalPreferences(loaded = true)))
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserLocalPreferences(loaded = preferencesStore == null),
      )

  private val _rawConversations = MutableStateFlow<List<Conversation>?>(null)

  private val rawConversations: StateFlow<List<Conversation>> =
    _rawConversations
      .map { it ?: emptyList() }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val conversations: StateFlow<List<Conversation>> =
    combine(rawConversations, localPrefs) { convList, prefs ->
      convList.mapNotNull { conv ->
        val lastAtMs = conv.lastMessageAt?.toDate()?.time ?: 0L
        val hiddenAtMs = prefs.deletedChatHiddenAtMs[conv.id] ?: 0L
        if (hiddenAtMs > 0L && lastAtMs <= hiddenAtMs) {
          return@mapNotNull null
        }
        val clearedAtMs = prefs.chatClearedAtMs[conv.id] ?: 0L
        if (clearedAtMs > 0L && lastAtMs <= clearedAtMs) {
          conv.copy(lastMessageText = "", lastMessageType = "NONE")
        } else {
          conv
        }
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val blocksState: StateFlow<Pair<Set<String>, Set<String>>> =
    approvedSessionKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(emptySet<String>() to emptySet())
        else chatRepository.observeBlocks(currentUserId).catch { emit(emptySet<String>() to emptySet()) }
      }
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        emptySet<String>() to emptySet(),
      )

  private val rawCalls: StateFlow<List<CallSession>> =
    approvedSessionKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(emptyList())
        else callRepository.observeCalls(currentUserId).catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val calls: StateFlow<List<CallSession>> =
    combine(rawCalls, localPrefs) { list, prefs ->
      if (prefs.deletedCallIdsForMe.isEmpty()) list
      else list.filterNot { prefs.deletedCallIdsForMe.contains(it.id) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val adminDirectoryUsers: StateFlow<List<UserDirectory>> =
    approvedSessionKeyFlow
      .flatMapLatest { key ->
        if (key == null || key.role != UserRole.ADMIN) flowOf(emptyList())
        else authRepository.observeAdminDirectoryUsers().catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  val adminReports: StateFlow<List<UserReport>> =
    approvedSessionKeyFlow
      .flatMapLatest { key ->
        if (key == null || key.role != UserRole.ADMIN) flowOf(emptyList())
        else authRepository.observeAdminReports().catch { emit(emptyList()) }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

  private val _activeConversationId = MutableStateFlow<String?>(null)
  val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

  private val rawActiveMessages: StateFlow<UiState<List<ChatMessage>>> =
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

  val activeMessages: StateFlow<UiState<List<ChatMessage>>> =
    combine(rawActiveMessages, _activeConversationId, localPrefs) { state, convId, prefs ->
      if (state is UiState.Success) {
        val clearedAtMs = if (!convId.isNullOrBlank()) prefs.chatClearedAtMs[convId] ?: 0L else 0L
        val filtered =
          state.data.filter { msg ->
            if (prefs.deletedForMeIds.contains(msg.id)) return@filter false
            if (clearedAtMs > 0L) {
              val msgTimeMs = msg.createdAt?.toDate()?.time ?: Long.MAX_VALUE
              if (msgTimeMs <= clearedAtMs) return@filter false
            }
            true
          }
        UiState.Success(filtered)
      } else {
        state
      }
    }.stateIn(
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
    rawCalls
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
  private var initialLockEvaluated = false
  private var lastSentPresence: Boolean? = null
  private var hasMessageBaseline = false
  private val lastKnownConvTimestamps = mutableMapOf<String, Long>()
  private val deliveredCheckTimestamps = mutableMapOf<String, Long>()
  private var lastNotifiedRingingCallId: String? = null

  private var callIceJob: Job? = null
  private var callTimerJob: Job? = null
  private var callWatcherJob: Job? = null
  private var callTimeoutJob: Job? = null

  init {
    viewModelScope.launch {
      localPrefs.collect { prefs ->
        if (prefs.loaded && !initialLockEvaluated) {
          initialLockEvaluated = true
          if (!prefs.appLockEnabled) {
            _isSessionUnlocked.value = true
          }
        }
      }
    }

    viewModelScope.launch {
      approvedSessionKeyFlow.collect { key ->
        if (key != null) {
          setPresence(true)
        } else {
          lastSentPresence = null
        }
      }
    }

    viewModelScope.launch {
      approvedSessionKeyFlow
        .flatMapLatest { key ->
          if (key == null) {
            hasMessageBaseline = false
            lastKnownConvTimestamps.clear()
            deliveredCheckTimestamps.clear()
            _rawConversations.value = null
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
          _rawConversations.value = convList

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
                it.lastMessageSenderId != currentUserId &&
                  it.lastMessageSenderId.isNotBlank() &&
                  it.lastMessageType != "NONE"
              }
              .forEach { conv ->
                val currentTsMs = conv.lastMessageAt?.toDate()?.time ?: 0L
                val lastCheckedMs = deliveredCheckTimestamps[conv.id] ?: -1L
                if (currentTsMs > lastCheckedMs) {
                  deliveredCheckTimestamps[conv.id] = currentTsMs
                  launch { chatRepository.markConversationDelivered(conv.id) }
                }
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

  fun retryLoadProfile() {
    lastSentPresence = null
    _retryTrigger.value += 1
  }

  fun setPresence(online: Boolean) {
    if (online && (!_isSessionUnlocked.value || !_isAppInForeground.value)) return
    if (online && (userPrivateState.value as? UiState.Success)?.data == null) return
    if (lastSentPresence == online) return
    lastSentPresence = online
    viewModelScope.launch {
      authRepository
        .updatePresence(currentUserId, online)
        .onFailure {
          if (lastSentPresence == online) {
            lastSentPresence = null
          }
        }
    }
  }

  fun openConversationWithPeer(peerUid: String, onOpened: (String) -> Unit) {
    viewModelScope.launch {
      chatRepository
        .ensureConversation(peerUid)
        .onSuccess { convId ->
          preferencesStore?.unhideConversation(currentUserId, convId)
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

  fun editOwnTextMessage(conversationId: String, messageId: String, newText: String) {
    viewModelScope.launch {
      chatRepository
        .editOwnTextMessage(conversationId, messageId, newText)
        .onSuccess { _toastMessage.value = "Message edited" }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not edit message"
        }
    }
  }

  fun deleteOwnMessage(conversationId: String, messageId: String) {
    viewModelScope.launch {
      chatRepository
        .deleteMessageForEveryone(conversationId, messageId)
        .onSuccess { _toastMessage.value = "Deleted for everyone" }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not delete message"
        }
    }
  }

  fun deleteMessageForMe(messageId: String) {
    viewModelScope.launch {
      preferencesStore?.hideMessageForMe(currentUserId, messageId)
      _toastMessage.value = "Deleted for you"
    }
  }

  fun clearChatForMe(conversationId: String) {
    viewModelScope.launch {
      preferencesStore?.clearChatForMe(currentUserId, conversationId, System.currentTimeMillis())
      _toastMessage.value = "Chat cleared"
    }
  }

  fun deleteChatForMe(conversationId: String) {
    viewModelScope.launch {
      preferencesStore?.deleteChatForMe(currentUserId, conversationId, System.currentTimeMillis())
      if (_activeConversationId.value == conversationId) {
        _activeConversationId.value = null
      }
      _toastMessage.value = "Chat deleted for you"
    }
  }

  fun deleteAllChatsForMe() {
    val ids = rawConversations.value.map { it.id }.filter { it.isNotBlank() }
    if (ids.isEmpty()) return
    viewModelScope.launch {
      preferencesStore?.deleteAllChatsForMe(currentUserId, ids, System.currentTimeMillis())
      _activeConversationId.value = null
      _toastMessage.value = "All chats deleted for you"
    }
  }

  fun deleteAllMessagesForEveryone(conversationId: String) {
    viewModelScope.launch {
      chatRepository
        .deleteAllMessagesInConversation(conversationId)
        .onSuccess { count ->
          _toastMessage.value =
            if (count > 0) "Deleted $count message${if (count == 1) "" else "s"} for everyone"
            else "No messages to delete"
        }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not delete messages"
        }
    }
  }

  fun deleteConversationForEveryone(conversationId: String) {
    viewModelScope.launch {
      chatRepository
        .deleteConversationForEveryone(conversationId)
        .onSuccess {
          if (_activeConversationId.value == conversationId) {
            _activeConversationId.value = null
          }
          _toastMessage.value = "Chat deleted for everyone"
        }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not delete chat"
        }
    }
  }

  fun deleteAllChatsForEveryone() {
    viewModelScope.launch {
      chatRepository
        .deleteAllConversationsForEveryone()
        .onSuccess { count ->
          _activeConversationId.value = null
          _toastMessage.value =
            if (count > 0) "Deleted $count chat${if (count == 1) "" else "s"} for everyone"
            else "No chats to delete"
        }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not delete all chats"
        }
    }
  }

  fun clearMyMessages(conversationId: String) = deleteAllMessagesForEveryone(conversationId)

  fun deleteCallForMe(callId: String) {
    viewModelScope.launch {
      preferencesStore?.hideCallForMe(currentUserId, callId)
      _toastMessage.value = "Call removed from your history"
    }
  }

  fun deleteCallForEveryone(callId: String) {
    viewModelScope.launch {
      callRepository
        .deleteCall(callId)
        .onSuccess { _toastMessage.value = "Call deleted for everyone" }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not delete call"
        }
    }
  }

  fun clearAllCallsForMe() {
    val ids = rawCalls.value.map { it.id }.filter { it.isNotBlank() }
    if (ids.isEmpty()) return
    viewModelScope.launch {
      preferencesStore?.hideCallsForMe(currentUserId, ids)
      _toastMessage.value = "Call history cleared for you"
    }
  }

  fun deleteAllCallsForEveryone() {
    viewModelScope.launch {
      callRepository
        .deleteAllCallsForUser()
        .onSuccess { count ->
          _toastMessage.value =
            if (count > 0) "Deleted $count call log${if (count == 1) "" else "s"} for everyone"
            else "Call history is empty"
        }
        .onFailure { err ->
          _toastMessage.value = err.localizedMessage ?: "Could not clear call history"
        }
    }
  }

  fun setAppLockEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferencesStore?.setAppLockEnabled(currentUserId, enabled)
      _toastMessage.value =
        if (enabled) "App password lock turned ON"
        else "App password lock turned OFF"
    }
  }

  fun setDefaultWallpaper(spec: String, dimPercent: Int) {
    viewModelScope.launch {
      preferencesStore?.setDefaultWallpaper(currentUserId, spec, dimPercent)
      _toastMessage.value = "Wallpaper updated for all chats"
    }
  }

  fun setConversationWallpaper(conversationId: String, spec: String?, dimPercent: Int) {
    viewModelScope.launch {
      preferencesStore?.setConversationWallpaper(currentUserId, conversationId, spec, dimPercent)
      _toastMessage.value = "Chat wallpaper updated"
    }
  }

  suspend fun saveCustomWallpaperFromUri(uri: Uri, targetName: String): Result<String> =
    preferencesStore?.saveCustomWallpaperFromUri(uri, targetName)
      ?: Result.failure(IllegalStateException("Storage unavailable"))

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
