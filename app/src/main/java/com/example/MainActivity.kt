package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firestore.AuthRepository
import com.example.data.firestore.CallRepository
import com.example.data.firestore.ChatRepository
import com.example.data.local.ChatgramPreferencesStore
import com.example.data.model.ApprovalStatus
import com.example.data.model.CallSession
import com.example.data.model.CallType
import com.example.data.model.UiState
import com.example.data.model.UserDirectory
import com.example.notifications.ChatgramNotificationManager
import com.example.ui.auth.ApprovalPendingScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PrivateRegistrationScreen
import com.example.ui.auth.UsernamePasswordLoginScreen
import com.example.ui.auth.signOut
import com.example.ui.call.ActiveCallOverlay
import com.example.ui.call.IncomingCallOverlay
import com.example.ui.chat.ChatScreen
import com.example.ui.home.ChatgramViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.theme.Amethyst400
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ChatgramTheme
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
  private var notificationPeerUidState by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (FirebaseApp.getApps(this).isEmpty()) {
      FirebaseApp.initializeApp(this)
    }
    notificationPeerUidState = extractNotificationPeerUid(intent)
    enableEdgeToEdge()
    setContent {
      ChatgramTheme {
        AppContent(
          pendingNotificationPeerUid = notificationPeerUidState,
          onConsumedNotificationPeerUid = { notificationPeerUidState = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractNotificationPeerUid(intent)?.let { peerUid ->
      notificationPeerUidState = peerUid
    }
  }

  private fun extractNotificationPeerUid(intent: Intent?): String? =
    intent?.getStringExtra(ChatgramNotificationManager.EXTRA_PEER_UID)?.takeIf { it.isNotBlank() }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppContent(
  auth: FirebaseAuth = Firebase.auth,
  pendingNotificationPeerUid: String? = null,
  onConsumedNotificationPeerUid: () -> Unit = {},
) {
  val currentUser by
    auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
  val user = currentUser

  if (user == null) {
    AuthScreen(onAuthSuccess = {})
  } else {
    key(user.uid) {
      AuthenticatedChatgramRoot(
        currentUserId = user.uid,
        googleDisplayName = user.displayName ?: "",
        googleEmail = user.email ?: "",
        pendingNotificationPeerUid = pendingNotificationPeerUid,
        onConsumedNotificationPeerUid = onConsumedNotificationPeerUid,
      )
    }
  }
}

@Composable
private fun AuthenticatedChatgramRoot(
  currentUserId: String,
  googleDisplayName: String,
  googleEmail: String,
  pendingNotificationPeerUid: String?,
  onConsumedNotificationPeerUid: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }

  val authRepository = remember { AuthRepository(context.applicationContext) }
  val vm: ChatgramViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val dbId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            ChatgramViewModel(
              authRepository = AuthRepository(db),
              chatRepository = ChatRepository(db),
              callRepository = CallRepository(db),
              currentUserId = currentUserId,
              notificationManager = ChatgramNotificationManager(app),
              preferencesStore = ChatgramPreferencesStore(app),
            )
          }
        },
    )

  val userState by vm.userPrivateState.collectAsStateWithLifecycle()
  val localPrefs by vm.localPrefs.collectAsStateWithLifecycle()
  val isSessionUnlocked by vm.isSessionUnlocked.collectAsStateWithLifecycle()
  val approvedUsers by vm.approvedUsers.collectAsStateWithLifecycle()
  val conversations by vm.conversations.collectAsStateWithLifecycle()
  val blocks by vm.blocksState.collectAsStateWithLifecycle()
  val calls by vm.calls.collectAsStateWithLifecycle()
  val adminUsers by vm.adminDirectoryUsers.collectAsStateWithLifecycle()
  val adminReports by vm.adminReports.collectAsStateWithLifecycle()
  val activeConvId by vm.activeConversationId.collectAsStateWithLifecycle()
  val activeMessages by vm.activeMessages.collectAsStateWithLifecycle()
  val activeCallSession by vm.activeCallSession.collectAsStateWithLifecycle()
  val incomingRingingCall by vm.incomingRingingCall.collectAsStateWithLifecycle()
  val webRtcController by vm.webRtcController.collectAsStateWithLifecycle()
  val callElapsedSec by vm.callElapsedSec.collectAsStateWithLifecycle()
  val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()

  var activePeerUid by remember { mutableStateOf<String?>(null) }
  var pendingCallTarget by remember { mutableStateOf<Pair<UserDirectory, CallType>?>(null) }
  var pendingAcceptCall by remember { mutableStateOf<CallSession?>(null) }

  val callPermissionsLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
      onResult = { results ->
        val audioGranted = results[Manifest.permission.RECORD_AUDIO] == true
        val outgoing = pendingCallTarget
        val incoming = pendingAcceptCall
        pendingCallTarget = null
        pendingAcceptCall = null

        if (!audioGranted) {
          vm.showToast("Microphone permission is required for calls")
          return@rememberLauncherForActivityResult
        }
        if (outgoing != null) {
          vm.startOutgoingCall(context, outgoing.first, outgoing.second)
        } else if (incoming != null) {
          vm.acceptIncomingCall(context, incoming)
        }
      },
    )

  fun launchCallWithPermissions(peer: UserDirectory, type: CallType) {
    val needed =
      if (type == CallType.VIDEO) {
        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
      } else {
        arrayOf(Manifest.permission.RECORD_AUDIO)
      }
    val allGranted =
      needed.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
      }
    if (allGranted) {
      vm.startOutgoingCall(context, peer, type)
    } else {
      pendingCallTarget = peer to type
      callPermissionsLauncher.launch(needed)
    }
  }

  fun acceptCallWithPermissions(call: CallSession) {
    val needed =
      if (call.typeEnum == CallType.VIDEO) {
        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
      } else {
        arrayOf(Manifest.permission.RECORD_AUDIO)
      }
    val allGranted =
      needed.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
      }
    if (allGranted) {
      vm.acceptIncomingCall(context, call)
    } else {
      pendingAcceptCall = call
      callPermissionsLauncher.launch(needed)
    }
  }

  var askedNotificationPermission by remember { mutableStateOf(false) }
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
      onResult = { granted ->
        if (!granted) {
          vm.showToast("Turn on Notifications in Settings to get message alerts")
        }
      },
    )

  LaunchedEffect(isSessionUnlocked) {
    if (
      isSessionUnlocked &&
        !askedNotificationPermission &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        askedNotificationPermission = true
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  LaunchedEffect(pendingNotificationPeerUid, isSessionUnlocked, approvedUsers) {
    val targetPeerUid = pendingNotificationPeerUid
    if (!targetPeerUid.isNullOrBlank() && isSessionUnlocked) {
      val exists = approvedUsers.any { it.uid == targetPeerUid }
      if (exists) {
        activePeerUid = targetPeerUid
        vm.openConversationWithPeer(targetPeerUid) {}
        onConsumedNotificationPeerUid()
      }
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, isSessionUnlocked) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> {
          vm.setAppForeground(true)
          if (isSessionUnlocked) vm.setPresence(true)
        }
        Lifecycle.Event.ON_STOP -> {
          vm.setAppForeground(false)
          vm.setPresence(false)
        }
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(toastMessage) {
    val msg = toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      vm.clearToast()
    }
  }

  val handleSignOut: () -> Unit = {
    signOut(
      credentialManager = credentialManager,
      scope = scope,
      onBeforeSignOut = { authRepository.updatePresence(currentUserId, false) },
    )
  }

  Box(modifier = Modifier.fillMaxSize().background(Obsidian950)) {
    when (val state = userState) {
      UiState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Amethyst400)
            Spacer(modifier = Modifier.height(12.dp))
            Text("Loading private profile...", color = TextSecondary)
          }
        }
      }
      is UiState.Error -> {
        val isQuotaError =
          state.message.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
            state.message.contains("Quota exceeded", ignoreCase = true)
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = Obsidian850,
            border = BorderStroke(1.dp, ObsidianOutline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = RoseAlert,
                modifier = Modifier.size(40.dp),
              )
              Text(
                text = if (isQuotaError) "Daily Database Limit Reached" else "Could Not Load Profile",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
              )
              Text(
                text =
                  if (isQuotaError) {
                    "Today's free database limit has been used up. Please wait until it resets tomorrow, or try again later."
                  } else {
                    state.message
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = handleSignOut,
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, ObsidianOutline),
                  modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                ) {
                  Text("Sign Out", color = TextSecondary)
                }
                Button(
                  onClick = { vm.retryLoadProfile() },
                  shape = RoundedCornerShape(14.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = Amethyst500),
                  modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Retry")
                }
              }
            }
          }
        }
      }
      is UiState.Success -> {
        val account = state.data
        when {
          account == null -> {
            PrivateRegistrationScreen(
              authRepository = authRepository,
              defaultDisplayName = googleDisplayName,
              userEmail = googleEmail,
              onRegistered = { vm.unlockSession() },
              onSignOut = handleSignOut,
            )
          }
          account.approvalEnum != ApprovalStatus.APPROVED -> {
            ApprovalPendingScreen(user = account, onSignOut = handleSignOut)
          }
          !localPrefs.loaded -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = Amethyst400)
            }
          }
          !isSessionUnlocked -> {
            UsernamePasswordLoginScreen(
              user = account,
              authRepository = authRepository,
              onUnlocked = { vm.unlockSession() },
              onSignOut = handleSignOut,
            )
          }
          else -> {
            val usersByUid = remember(approvedUsers) { approvedUsers.associateBy { it.uid } }
            val currentPeer = activePeerUid?.let { usersByUid[it] }
            val convId = activeConvId

            if (convId != null && currentPeer != null) {
              ChatScreen(
                conversationId = convId,
                currentUserId = currentUserId,
                peer = currentPeer,
                messagesState = activeMessages,
                wallpaperSpec = localPrefs.effectiveWallpaperFor(convId),
                wallpaperDimPercent = localPrefs.wallpaperDimPercent,
                isBlockedByMe = blocks.first.contains(currentPeer.uid),
                isBlockedByPeer = blocks.second.contains(currentPeer.uid),
                onBack = {
                  activePeerUid = null
                  vm.setActiveConversationId(null)
                },
                onSendText = { txt -> vm.sendTextMessage(convId, currentPeer.uid, txt) },
                onSendImage = { b64, cap -> vm.sendImageMessage(convId, currentPeer.uid, b64, cap) },
                onSendVoice = { b64, dur, wave ->
                  vm.sendVoiceMessage(convId, currentPeer.uid, b64, dur, wave)
                },
                onEditMessage = { msgId, newText ->
                  vm.editOwnTextMessage(convId, msgId, newText)
                },
                onMarkSeen = { msgs -> vm.markSeenForConversation(convId, msgs) },
                onDeleteMessage = { msgId -> vm.deleteOwnMessage(convId, msgId) },
                onDeleteMessageForMe = { msgId -> vm.deleteMessageForMe(msgId) },
                onClearChatForMe = { vm.clearChatForMe(convId) },
                onDeleteChatForMe = {
                  vm.deleteChatForMe(convId)
                  activePeerUid = null
                },
                onDeleteChatForEveryone = {
                  vm.deleteConversationForEveryone(convId)
                  activePeerUid = null
                },
                onClearMyMessages = { vm.deleteAllMessagesForEveryone(convId) },
                onSaveCustomWallpaper = { uri ->
                  vm.saveCustomWallpaperFromUri(uri, "chat_$convId")
                },
                onSetChatWallpaper = { spec, dim ->
                  vm.setConversationWallpaper(convId, spec, dim)
                },
                onSetDefaultWallpaper = { spec, dim ->
                  vm.setDefaultWallpaper(spec, dim)
                },
                onStartCall = { type -> launchCallWithPermissions(currentPeer, type) },
                onBlockUser = { vm.blockUser(currentPeer) },
                onUnblockUser = { vm.unblockUser(currentPeer.uid, currentPeer.username) },
                onReportUser = { reason, details ->
                  vm.reportUser(currentPeer, convId, reason, details)
                },
                onShowToast = { vm.showToast(it) },
              )
            } else {
              HomeScreen(
                currentUser = account,
                approvedUsers = approvedUsers,
                conversations = conversations,
                blocks = blocks,
                calls = calls,
                adminUsers = adminUsers,
                adminReports = adminReports,
                appLockEnabled = localPrefs.appLockEnabled,
                defaultWallpaperSpec = localPrefs.defaultWallpaperSpec,
                wallpaperDimPercent = localPrefs.wallpaperDimPercent,
                onToggleAppLock = { enabled -> vm.setAppLockEnabled(enabled) },
                onSaveCustomWallpaper = { uri ->
                  vm.saveCustomWallpaperFromUri(uri, "default")
                },
                onSetDefaultWallpaper = { spec, dim ->
                  vm.setDefaultWallpaper(spec, dim)
                },
                onOpenChat = { peer ->
                  activePeerUid = peer.uid
                  vm.openConversationWithPeer(peer.uid) {}
                },
                onStartCall = { peer, type -> launchCallWithPermissions(peer, type) },
                onClearChatForMe = { cId -> vm.clearChatForMe(cId) },
                onDeleteChatForMe = { cId -> vm.deleteChatForMe(cId) },
                onDeleteChatForEveryone = { cId -> vm.deleteConversationForEveryone(cId) },
                onClearMyMessages = { convId -> vm.deleteAllMessagesForEveryone(convId) },
                onDeleteAllChatsForMe = { vm.deleteAllChatsForMe() },
                onDeleteAllChatsForEveryone = { vm.deleteAllChatsForEveryone() },
                onDeleteCallForMe = { callId -> vm.deleteCallForMe(callId) },
                onDeleteCallForEveryone = { callId -> vm.deleteCallForEveryone(callId) },
                onClearAllCallsForMe = { vm.clearAllCallsForMe() },
                onDeleteAllCallsForEveryone = { vm.deleteAllCallsForEveryone() },
                onUnblockUser = { uid, uname -> vm.unblockUser(uid, uname) },
                onUpdateProfile = { name, bio, b64, preset, done ->
                  vm.updateProfile(name, bio, b64, preset, done)
                },
                onApproveUser = { uid, approve -> vm.approveOrRejectUser(uid, approve) },
                onUpdateReportStatus = { id, status -> vm.updateReportStatus(id, status) },
                onLockApp = { vm.lockSession() },
                onSignOut = handleSignOut,
              )
            }

            // Overlays for active call or incoming ringing call
            val activeCall = activeCallSession
            val controller = webRtcController
            val incomingCall = incomingRingingCall
            if (activeCall != null && controller != null) {
              val peerUid =
                if (activeCall.callerId == currentUserId) activeCall.calleeId
                else activeCall.callerId
              ActiveCallOverlay(
                call = activeCall,
                currentUserId = currentUserId,
                peerProfile = usersByUid[peerUid],
                controller = controller,
                elapsedSec = callElapsedSec,
                onEndCall = { vm.endActiveCall() },
              )
            } else if (incomingCall != null) {
              IncomingCallOverlay(
                call = incomingCall,
                callerProfile = usersByUid[incomingCall.callerId],
                onAccept = { acceptCallWithPermissions(incomingCall) },
                onReject = { vm.rejectIncomingCall(incomingCall) },
              )
            }
          }
        }
      }
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(16.dp),
    )
  }
}
