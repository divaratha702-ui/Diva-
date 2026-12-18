package com.example.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UserLocalPreferences
import com.example.data.media.MediaUtils
import com.example.data.media.VoicePlayerManager
import com.example.data.media.VoiceRecorderHelper
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.MessageStatus
import com.example.data.model.MessageType
import com.example.data.model.UiState
import com.example.data.model.UserDirectory
import com.example.ui.components.AvatarView
import com.example.ui.components.TimeFormatters
import com.example.ui.theme.Amethyst300
import com.example.ui.theme.Amethyst400
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.Amethyst700
import com.example.ui.theme.Amethyst900
import com.example.ui.theme.CyanSeen
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
  conversationId: String,
  currentUserId: String,
  peer: UserDirectory,
  messagesState: UiState<List<ChatMessage>>,
  wallpaperSpec: String = UserLocalPreferences.DEFAULT_WALLPAPER_SPEC,
  wallpaperDimPercent: Int = 38,
  isBlockedByMe: Boolean,
  isBlockedByPeer: Boolean,
  onBack: () -> Unit,
  onSendText: (String) -> Unit,
  onSendImage: (String, String) -> Unit,
  onSendVoice: (String, Long, List<Long>) -> Unit,
  onEditMessage: (String, String) -> Unit = { _, _ -> },
  onMarkSeen: (List<ChatMessage>) -> Unit,
  onDeleteMessage: (String) -> Unit,
  onDeleteMessageForMe: (String) -> Unit = {},
  onClearChatForMe: () -> Unit = {},
  onDeleteChatForMe: () -> Unit = {},
  onDeleteChatForEveryone: () -> Unit = {},
  onClearMyMessages: () -> Unit = {},
  onSaveCustomWallpaper: suspend (Uri) -> Result<String> = { Result.failure(UnsupportedOperationException()) },
  onSetChatWallpaper: (String, Int) -> Unit = { _, _ -> },
  onSetDefaultWallpaper: (String, Int) -> Unit = { _, _ -> },
  onStartCall: (CallType) -> Unit,
  onBlockUser: () -> Unit,
  onUnblockUser: () -> Unit,
  onReportUser: (String, String) -> Unit,
  onShowToast: (String) -> Unit,
) {
  BackHandler { onBack() }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()

  val voicePlayer = remember { VoicePlayerManager(context.applicationContext) }
  val voiceRecorder = remember { VoiceRecorderHelper(context.applicationContext) }
  val playingMessageId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
  val playProgress by voicePlayer.progress.collectAsStateWithLifecycle()

  DisposableEffect(Unit) {
    onDispose {
      voicePlayer.stop()
      voiceRecorder.stopAndDiscard()
    }
  }

  LaunchedEffect(playingMessageId) {
    while (playingMessageId != null) {
      voicePlayer.refreshProgress()
      delay(80L)
    }
  }

  var textInput by remember { mutableStateOf("") }
  var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var isRecording by remember { mutableStateOf(false) }
  var recordingDurationMs by remember { mutableLongStateOf(0L) }
  val recordingWave = remember { mutableStateListOf<Long>() }

  var menuExpanded by remember { mutableStateOf(false) }
  var showReportDialog by remember { mutableStateOf(false) }
  var showSecurityDialog by remember { mutableStateOf(false) }
  var showClearChatDialog by remember { mutableStateOf(false) }
  var showDeleteChatDialog by remember { mutableStateOf(false) }
  var showDeleteChatEveryoneDialog by remember { mutableStateOf(false) }
  var showClearMyMessagesDialog by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }
  var fullScreenImageMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
  var messageToDelete by remember { mutableStateOf<ChatMessage?>(null) }

  LaunchedEffect(isRecording) {
    while (isRecording) {
      recordingDurationMs = voiceRecorder.currentDurationMs()
      recordingWave.add(voiceRecorder.sampleAmplitude())
      if (recordingWave.size > 24) recordingWave.removeAt(0)
      delay(100L)
    }
  }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri: Uri? ->
        if (uri != null) {
          scope.launch {
            MediaUtils.encodeImageUriToBase64(context, uri)
              .onSuccess { b64 -> onSendImage(b64, "") }
              .onFailure { err -> onShowToast(err.localizedMessage ?: "Failed to process image") }
          }
        }
      },
    )

  val micPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
      onResult = { granted ->
        if (granted) {
          voiceRecorder.start()
            .onSuccess {
              recordingWave.clear()
              recordingDurationMs = 0L
              isRecording = true
            }
            .onFailure { err ->
              onShowToast(err.localizedMessage ?: "Could not start microphone")
            }
        } else {
          onShowToast("Microphone permission is needed to record voice messages")
        }
      },
    )

  val messages = (messagesState as? UiState.Success)?.data ?: emptyList()

  LaunchedEffect(messages) {
    if (messages.isNotEmpty()) {
      onMarkSeen(messages)
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Box(modifier = Modifier.fillMaxSize().background(Obsidian950)) {
    ChatWallpaperBackground(
      wallpaperSpec = wallpaperSpec,
      dimPercent = wallpaperDimPercent,
      modifier = Modifier.fillMaxSize(),
    )
    Column(
      modifier =
        Modifier.fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .imePadding(),
    ) {
    // Top Header
    Surface(
      color = Obsidian900.copy(alpha = 0.96f),
      border = BorderStroke(0.5.dp, Obsidian700),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back to chats",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
        AvatarView(
          displayName = peer.displayName,
          avatarBase64 = peer.avatarBase64,
          avatarPreset = peer.avatarPreset,
          size = 42.dp,
          showPresence = true,
          isOnline = peer.online,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = peer.displayName,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(5.dp))
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = "Private conversation",
              tint = Amethyst300,
              modifier = Modifier.size(13.dp),
            )
          }
          Text(
            text = TimeFormatters.formatLastSeen(peer.online, peer.lastSeenAt),
            style = MaterialTheme.typography.bodySmall,
            color = if (peer.online) EmeraldOnline else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (!isBlockedByMe && !isBlockedByPeer) {
          IconButton(
            onClick = { onStartCall(CallType.VOICE) },
            modifier = Modifier.testTag("chat_voice_call_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Call,
              contentDescription = "Voice call",
              tint = Amethyst300,
            )
          }
          IconButton(
            onClick = { onStartCall(CallType.VIDEO) },
            modifier = Modifier.testTag("chat_video_call_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Videocam,
              contentDescription = "Video call",
              tint = Amethyst300,
            )
          }
        }

        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("chat_more_menu"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = "Safety and chat options",
              tint = TextSecondary,
            )
          }
          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = Obsidian850,
          ) {
            DropdownMenuItem(
              text = { Text("Chat Wallpaper") },
              leadingIcon = { Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = Amethyst300) },
              onClick = {
                menuExpanded = false
                showWallpaperDialog = true
              },
              modifier = Modifier.testTag("menu_chat_wallpaper"),
            )
            DropdownMenuItem(
              text = { Text("Delete All Messages (Everyone)", color = RoseAlert) },
              leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = RoseAlert) },
              onClick = {
                menuExpanded = false
                showClearMyMessagesDialog = true
              },
              modifier = Modifier.testTag("menu_clear_my_messages"),
            )
            DropdownMenuItem(
              text = { Text("Clear Chat (For Me)") },
              leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Amethyst300) },
              onClick = {
                menuExpanded = false
                showClearChatDialog = true
              },
              modifier = Modifier.testTag("menu_clear_chat_for_me"),
            )
            DropdownMenuItem(
              text = { Text("Delete Chat (For Me)", color = RoseAlert) },
              leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = RoseAlert) },
              onClick = {
                menuExpanded = false
                showDeleteChatDialog = true
              },
              modifier = Modifier.testTag("menu_delete_chat_for_me"),
            )
            DropdownMenuItem(
              text = { Text("Delete Chat (Everyone)", color = RoseAlert) },
              leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = RoseAlert) },
              onClick = {
                menuExpanded = false
                showDeleteChatEveryoneDialog = true
              },
              modifier = Modifier.testTag("menu_delete_chat_everyone"),
            )
            DropdownMenuItem(
              text = { Text("Private Conversation Info") },
              leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = Amethyst300) },
              onClick = {
                menuExpanded = false
                showSecurityDialog = true
              },
            )
            DropdownMenuItem(
              text = { Text(if (isBlockedByMe) "Unblock @${peer.username}" else "Block @${peer.username}") },
              leadingIcon = {
                Icon(
                  Icons.Rounded.Block,
                  contentDescription = null,
                  tint = if (isBlockedByMe) EmeraldOnline else RoseAlert,
                )
              },
              onClick = {
                menuExpanded = false
                if (isBlockedByMe) onUnblockUser() else onBlockUser()
              },
            )
            DropdownMenuItem(
              text = { Text("Report @${peer.username}") },
              leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = RoseAlert) },
              onClick = {
                menuExpanded = false
                showReportDialog = true
              },
            )
          }
        }
      }
    }

    // Messages List
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (messages.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = Obsidian850.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.5f)),
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = Amethyst300,
                modifier = Modifier.size(24.dp),
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Private Chat with @${peer.username}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Messages, photos, voice notes, and calls stay strictly between the two of you.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
          }
        }
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(messages, key = { it.id }) { msg ->
            val isMine = msg.senderId == currentUserId
            MessageBubble(
              message = msg,
              isMine = isMine,
              isPlaying = playingMessageId == msg.id,
              playProgress = if (playingMessageId == msg.id) playProgress else 0f,
              onToggleVoice = {
                val b64 = msg.mediaBase64
                if (!b64.isNullOrBlank()) {
                  scope.launch { voicePlayer.togglePlay(msg.id, b64) }
                }
              },
              onImageClick = { fullScreenImageMessage = msg },
              onShowOptions = { selectedMessageForActions = msg },
            )
          }
        }
      }
    }

    // Bottom Block Banner or Composer
    if (isBlockedByMe || isBlockedByPeer) {
      Surface(
        color = Obsidian850,
        border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        shape = RoundedCornerShape(16.dp),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              if (isBlockedByMe) "You blocked @${peer.username}. Unblock to message or call."
              else "Messaging is unavailable with this user.",
            style = MaterialTheme.typography.bodySmall,
            color = RoseAlert,
            modifier = Modifier.weight(1f),
          )
          if (isBlockedByMe) {
            TextButton(onClick = onUnblockUser) {
              Text("Unblock", color = Amethyst300)
            }
          }
        }
      }
    } else if (isRecording) {
      Surface(
        color = Obsidian850,
        border = BorderStroke(1.dp, Amethyst500.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = {
              voiceRecorder.stopAndDiscard()
              isRecording = false
            },
            modifier = Modifier.testTag("cancel_voice_button"),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancel recording", tint = RoseAlert)
          }
          Box(
            modifier = Modifier.size(10.dp).clip(CircleShape).background(RoseAlert)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = TimeFormatters.formatDurationMs(recordingDurationMs),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Row(
            modifier = Modifier.weight(1f).height(26.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val bars = if (recordingWave.isEmpty()) listOf(20L, 40L, 25L) else recordingWave.toList()
            bars.takeLast(20).forEach { amp ->
              Box(
                modifier =
                  Modifier.weight(1f)
                    .height(((amp / 100f) * 24f).dp.coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(4.dp))
                    .background(Amethyst400)
              )
            }
          }
          Spacer(modifier = Modifier.width(8.dp))
          Surface(
            onClick = {
              isRecording = false
              scope.launch {
                voiceRecorder.stopAndEncode()
                  .onSuccess { res -> onSendVoice(res.base64, res.durationMs, res.waveform) }
                  .onFailure { err -> onShowToast(err.localizedMessage ?: "Voice note failed") }
              }
            },
            shape = CircleShape,
            color = Amethyst500,
            modifier = Modifier.size(48.dp).testTag("send_voice_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = "Send voice message",
                tint = Color.White,
              )
            }
          }
        }
      }
    } else {
      Surface(
        color = Obsidian900.copy(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)) {
          val activeEdit = editingMessage
          if (activeEdit != null) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 10.dp, vertical = 4.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(Obsidian850)
                  .padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text("Editing message", style = MaterialTheme.typography.labelSmall, color = Amethyst300)
                Text(
                  text = activeEdit.text,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = {
                  editingMessage = null
                  textInput = ""
                },
                modifier = Modifier.testTag("cancel_edit_message_button"),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel editing", tint = TextSecondary)
              }
            }
          }
          Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (editingMessage == null) {
              IconButton(
                onClick = {
                  photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                modifier = Modifier.size(48.dp).testTag("attach_image_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Photo,
                  contentDescription = "Send image",
                  tint = Amethyst300,
                )
              }
            }

            OutlinedTextField(
              value = textInput,
              onValueChange = { textInput = it.take(2000) },
              placeholder = { Text(if (editingMessage != null) "Edit message..." else "Private message...") },
              maxLines = 4,
              shape = RoundedCornerShape(24.dp),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = Amethyst400,
                  unfocusedBorderColor = Obsidian700,
                  focusedContainerColor = Obsidian850,
                  unfocusedContainerColor = Obsidian850,
                ),
              modifier = Modifier.weight(1f).testTag("message_text_input"),
            )

            if (textInput.isNotBlank()) {
              Surface(
                onClick = {
                  val payload = textInput.trim()
                  if (payload.isNotEmpty()) {
                    val editTarget = editingMessage
                    textInput = ""
                    editingMessage = null
                    if (editTarget != null) {
                      onEditMessage(editTarget.id, payload)
                    } else {
                      onSendText(payload)
                    }
                  }
                },
                shape = CircleShape,
                color = Amethyst500,
                modifier =
                  Modifier.size(48.dp)
                    .testTag(if (editingMessage != null) "save_edit_message_button" else "send_text_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector =
                      if (editingMessage != null) Icons.Rounded.Check
                      else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = if (editingMessage != null) "Save edit" else "Send message",
                    tint = Color.White,
                  )
                }
              }
            } else {
              Surface(
                onClick = {
                  val granted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                      PackageManager.PERMISSION_GRANTED
                  if (granted) {
                    voiceRecorder.start()
                      .onSuccess {
                        recordingWave.clear()
                        recordingDurationMs = 0L
                        isRecording = true
                      }
                      .onFailure { err ->
                        onShowToast(err.localizedMessage ?: "Microphone unavailable")
                      }
                  } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                },
                shape = CircleShape,
                color = Amethyst700,
                modifier = Modifier.size(48.dp).testTag("record_voice_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Record voice message",
                    tint = Color.White,
                  )
                }
              }
            }
          }
        }
      }
    }
    }
  }

  if (showReportDialog) {
    ReportUserDialog(
      username = peer.username,
      onDismiss = { showReportDialog = false },
      onSubmit = { reason, details ->
        showReportDialog = false
        onReportUser(reason, details)
      },
    )
  }

  if (showSecurityDialog) {
    AlertDialog(
      onDismissRequest = { showSecurityDialog = false },
      containerColor = Obsidian850,
      title = { Text("Private Conversation Security") },
      text = {
        Text(
          "This conversation between you and @${peer.username} is strictly 1-to-1 and protected by authenticated participant rules. Blocked users are prevented from messaging or calling at the database layer.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      },
      confirmButton = {
        TextButton(onClick = { showSecurityDialog = false }) { Text("Got it", color = Amethyst300) }
      },
    )
  }

  val actionMsg = selectedMessageForActions
  if (actionMsg != null) {
    val actionIsMine = actionMsg.senderId == currentUserId
    val preview =
      when (actionMsg.messageType) {
        MessageType.IMAGE -> "Photo message"
        MessageType.VOICE -> "Voice message (${TimeFormatters.formatDurationMs(actionMsg.durationMs ?: 0L)})"
        MessageType.TEXT -> actionMsg.text.take(120)
      }
    AlertDialog(
      onDismissRequest = { selectedMessageForActions = null },
      containerColor = Obsidian850,
      title = { Text(if (actionIsMine) "Your Message" else "${peer.displayName}'s Message") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = preview,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
          )
          if (actionMsg.text.isNotBlank() && actionMsg.messageType == MessageType.TEXT) {
            OutlinedButton(
              onClick = {
                val clipboard =
                  context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Chatgram message", actionMsg.text))
                selectedMessageForActions = null
                onShowToast("Message copied")
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, ObsidianOutline),
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("copy_message_button"),
            ) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Copy Text", color = MaterialTheme.colorScheme.onSurface)
            }
          }
          if (actionIsMine && actionMsg.messageType == MessageType.TEXT) {
            OutlinedButton(
              onClick = {
                selectedMessageForActions = null
                editingMessage = actionMsg
                textInput = actionMsg.text
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, Amethyst400.copy(alpha = 0.7f)),
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("edit_message_button"),
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Edit Text", color = MaterialTheme.colorScheme.onSurface)
            }
          }
          Button(
            onClick = {
              val id = actionMsg.id
              selectedMessageForActions = null
              if (id.isNotBlank()) onDeleteMessage(id)
            },
            colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("action_delete_everyone_button"),
          ) {
            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete for Everyone")
          }
          OutlinedButton(
            onClick = {
              val id = actionMsg.id
              selectedMessageForActions = null
              if (id.isNotBlank()) onDeleteMessageForMe(id)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("action_delete_me_button"),
          ) {
            Icon(Icons.Rounded.Delete, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete for Me", color = RoseAlert)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { selectedMessageForActions = null }) { Text("Close", color = Amethyst300) }
      },
    )
  }

  if (showClearChatDialog) {
    AlertDialog(
      onDismissRequest = { showClearChatDialog = false },
      containerColor = Obsidian850,
      title = { Text("Clear Chat for You?") },
      text = {
        Text(
          "This removes all current messages in this chat from your phone. @${peer.username} will still see the messages on their phone.",
          color = TextSecondary,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showClearChatDialog = false
            onClearChatForMe()
          },
          colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
          modifier = Modifier.testTag("confirm_clear_chat_button"),
        ) {
          Text("Clear Chat")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearChatDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showDeleteChatDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteChatDialog = false },
      containerColor = Obsidian850,
      title = { Text("Delete Chat?") },
      text = {
        Text(
          "Clears all messages in this chat and removes this conversation from your Chats list until a new message arrives.",
          color = TextSecondary,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showDeleteChatDialog = false
            onDeleteChatForMe()
          },
          colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
          modifier = Modifier.testTag("confirm_delete_chat_button"),
        ) {
          Text("Delete Chat")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteChatDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showDeleteChatEveryoneDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteChatEveryoneDialog = false },
      containerColor = Obsidian850,
      title = { Text("Delete Entire Chat for Everyone?") },
      text = {
        Text(
          "Permanently deletes ALL messages and removes this conversation for both you and @${peer.username}.",
          color = TextSecondary,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showDeleteChatEveryoneDialog = false
            onDeleteChatForEveryone()
          },
          colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
          modifier = Modifier.testTag("confirm_delete_chat_everyone_button"),
        ) {
          Text("Delete for Everyone")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteChatEveryoneDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showClearMyMessagesDialog) {
    AlertDialog(
      onDismissRequest = { showClearMyMessagesDialog = false },
      containerColor = Obsidian850,
      title = { Text("Delete All Messages for Everyone?") },
      text = {
        Text(
          "This permanently deletes ALL messages in this chat (both yours and @${peer.username}'s) for everyone.",
          color = TextSecondary,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showClearMyMessagesDialog = false
            onClearMyMessages()
          },
          colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
          modifier = Modifier.testTag("confirm_clear_my_messages_button"),
        ) {
          Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Delete All for Everyone")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearMyMessagesDialog = false }) { Text("Cancel") }
      },
    )
  }

  val deleteTarget = messageToDelete
  if (deleteTarget != null) {
    AlertDialog(
      onDismissRequest = { messageToDelete = null },
      containerColor = Obsidian850,
      title = { Text("Delete Message?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Choose whether to delete this message for everyone or only for you.",
            color = TextSecondary,
          )
          Button(
            onClick = {
              val id = deleteTarget.id
              messageToDelete = null
              if (id.isNotBlank()) onDeleteMessage(id)
            },
            colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("delete_for_everyone_button"),
          ) {
            Text("Delete for Everyone")
          }
          OutlinedButton(
            onClick = {
              val id = deleteTarget.id
              messageToDelete = null
              if (id.isNotBlank()) onDeleteMessageForMe(id)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("delete_for_me_button"),
          ) {
            Text("Delete for Me", color = RoseAlert)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { messageToDelete = null }) { Text("Cancel") }
      },
    )
  }

  if (showWallpaperDialog) {
    ChatWallpaperPickerDialog(
      title = "Chat Wallpaper",
      currentSpec = wallpaperSpec,
      currentDimPercent = wallpaperDimPercent,
      allowPerChat = true,
      onSaveCustomImage = onSaveCustomWallpaper,
      onApplyForThisChat = { spec, dim ->
        showWallpaperDialog = false
        onSetChatWallpaper(spec, dim)
      },
      onApplyForAllChats = { spec, dim ->
        showWallpaperDialog = false
        onSetDefaultWallpaper(spec, dim)
      },
      onDismiss = { showWallpaperDialog = false },
    )
  }

  val viewerMsg = fullScreenImageMessage
  if (viewerMsg != null) {
    val bmp = remember(viewerMsg.mediaBase64) { MediaUtils.decodeBase64ToBitmap(viewerMsg.mediaBase64) }
    Dialog(
      onDismissRequest = { fullScreenImageMessage = null },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f)).clickable {
          fullScreenImageMessage = null
        },
        contentAlignment = Alignment.Center,
      ) {
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "Full screen image",
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            contentScale = ContentScale.Fit,
          )
        }
        Row(
          modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = {
              fullScreenImageMessage = null
              messageToDelete = viewerMsg
            },
            modifier = Modifier.testTag("fullscreen_delete_image_button"),
          ) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete photo", tint = RoseAlert)
          }
          IconButton(
            onClick = { fullScreenImageMessage = null },
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Close photo", tint = Color.White)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
  message: ChatMessage,
  isMine: Boolean,
  isPlaying: Boolean,
  playProgress: Float,
  onToggleVoice: () -> Unit,
  onImageClick: () -> Unit,
  onShowOptions: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
  ) {
    val bubbleShape =
      RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isMine) 20.dp else 6.dp,
        bottomEnd = if (isMine) 6.dp else 20.dp,
      )

    Box(
      modifier =
        Modifier.widthIn(max = 290.dp)
          .clip(bubbleShape)
          .background(
            if (isMine) {
              Brush.linearGradient(listOf(Amethyst700, Amethyst500))
            } else {
              Brush.linearGradient(listOf(Obsidian800, Obsidian850))
            }
          )
          .combinedClickable(
            onClick = {
              if (message.messageType == MessageType.IMAGE && !message.mediaBase64.isNullOrBlank()) {
                onImageClick()
              } else {
                onShowOptions()
              }
            },
            onLongClick = onShowOptions,
          )
          .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
      Column {
        when (message.messageType) {
          MessageType.TEXT -> {
            Text(
              text = message.text,
              style = MaterialTheme.typography.bodyLarge,
              color = Color.White,
            )
          }
          MessageType.IMAGE -> {
            val bmp = remember(message.mediaBase64) { MediaUtils.decodeBase64ToBitmap(message.mediaBase64) }
            if (bmp != null) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Photo message",
                modifier =
                  Modifier.fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop,
              )
            }
            if (message.text.isNotBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(text = message.text, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
          }
          MessageType.VOICE -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.width(210.dp),
            ) {
              Surface(
                onClick = onToggleVoice,
                shape = CircleShape,
                color = if (isMine) Color.White.copy(alpha = 0.22f) else Amethyst500,
                modifier = Modifier.size(48.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    tint = Color.White,
                  )
                }
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                val bars =
                  (message.waveform ?: List(16) { 45L }).take(20)
                Row(
                  modifier = Modifier.fillMaxWidth().height(24.dp),
                  horizontalArrangement = Arrangement.spacedBy(2.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  bars.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / bars.size.coerceAtLeast(1)
                    val filled = isPlaying && frac <= playProgress
                    Box(
                      modifier =
                        Modifier.weight(1f)
                          .height(((amp / 100f) * 22f).dp.coerceAtLeast(4.dp))
                          .clip(RoundedCornerShape(3.dp))
                          .background(
                            if (filled) Color.White
                            else Color.White.copy(alpha = if (isMine) 0.45f else 0.35f)
                          )
                    )
                  }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = TimeFormatters.formatDurationMs(message.durationMs ?: 0L),
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.8f),
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.align(Alignment.End),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (message.editedAt != null) {
            Text(
              text = "Edited · ",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.68f),
            )
          }
          Text(
            text = TimeFormatters.formatMessageTime(message.createdAt),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
          )
          if (isMine) {
            Spacer(modifier = Modifier.width(4.dp))
            when (message.messageStatus) {
              MessageStatus.SENT ->
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = "Sent",
                  tint = Color.White.copy(alpha = 0.75f),
                  modifier = Modifier.size(14.dp),
                )
              MessageStatus.DELIVERED ->
                Icon(
                  imageVector = Icons.Rounded.DoneAll,
                  contentDescription = "Delivered",
                  tint = Color.White.copy(alpha = 0.78f),
                  modifier = Modifier.size(15.dp),
                )
              MessageStatus.SEEN ->
                Icon(
                  imageVector = Icons.Rounded.DoneAll,
                  contentDescription = "Seen",
                  tint = CyanSeen,
                  modifier = Modifier.size(15.dp),
                )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ReportUserDialog(
  username: String,
  onDismiss: () -> Unit,
  onSubmit: (String, String) -> Unit,
) {
  val reasons = listOf("Harassment or abuse", "Spam or unwanted contact", "Impersonation", "Privacy violation")
  var selectedReason by remember { mutableStateOf(reasons.first()) }
  var details by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Obsidian850,
    title = { Text("Report @$username") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        reasons.forEach { reason ->
          val active = selectedReason == reason
          Surface(
            onClick = { selectedReason = reason },
            shape = RoundedCornerShape(12.dp),
            color = if (active) Amethyst900 else Obsidian800,
            border = BorderStroke(1.dp, if (active) Amethyst400 else Obsidian700),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
          ) {
            Text(
              text = reason,
              style = MaterialTheme.typography.bodyMedium,
              color = if (active) Color.White else TextSecondary,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
          value = details,
          onValueChange = { details = it.take(500) },
          label = { Text("Additional details (optional)") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(selectedReason, details) },
        colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
      ) {
        Text("Submit Report")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
