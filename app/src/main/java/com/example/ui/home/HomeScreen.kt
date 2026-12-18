package com.example.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserLocalPreferences
import com.example.data.media.MediaUtils
import com.example.data.model.ApprovalStatus
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.Conversation
import com.example.data.model.UserDirectory
import com.example.data.model.UserPrivate
import com.example.data.model.UserReport
import com.example.data.model.UserRole
import com.example.ui.chat.ChatWallpaperPickerDialog
import com.example.ui.components.AvatarPreset
import com.example.ui.components.AvatarView
import com.example.ui.components.TimeFormatters
import com.example.ui.theme.AmberPending
import com.example.ui.theme.Amethyst300
import com.example.ui.theme.Amethyst400
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.Amethyst900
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  currentUser: UserPrivate,
  approvedUsers: List<UserDirectory>,
  conversations: List<Conversation>,
  blocks: Pair<Set<String>, Set<String>>,
  calls: List<CallSession>,
  adminUsers: List<UserDirectory>,
  adminReports: List<UserReport>,
  appLockEnabled: Boolean = false,
  defaultWallpaperSpec: String = UserLocalPreferences.DEFAULT_WALLPAPER_SPEC,
  wallpaperDimPercent: Int = 38,
  onToggleAppLock: (Boolean) -> Unit = {},
  onSaveCustomWallpaper: suspend (Uri) -> Result<String> = { Result.failure(UnsupportedOperationException()) },
  onSetDefaultWallpaper: (String, Int) -> Unit = { _, _ -> },
  onOpenChat: (UserDirectory) -> Unit,
  onStartCall: (UserDirectory, CallType) -> Unit,
  onClearChatForMe: (String) -> Unit = {},
  onDeleteChatForMe: (String) -> Unit = {},
  onDeleteChatForEveryone: (String) -> Unit = {},
  onClearMyMessages: (String) -> Unit = {},
  onDeleteAllChatsForMe: () -> Unit = {},
  onDeleteAllChatsForEveryone: () -> Unit = {},
  onDeleteCallForMe: (String) -> Unit = {},
  onDeleteCallForEveryone: (String) -> Unit = {},
  onClearAllCallsForMe: () -> Unit = {},
  onDeleteAllCallsForEveryone: () -> Unit = {},
  onUnblockUser: (String, String) -> Unit,
  onUpdateProfile: (String, String, String?, String, () -> Unit) -> Unit,
  onApproveUser: (String, Boolean) -> Unit,
  onUpdateReportStatus: (String, String) -> Unit,
  onLockApp: () -> Unit,
  onSignOut: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var showSearchUsersSheet by remember { mutableStateOf(false) }
  var showAdminSheet by remember { mutableStateOf(false) }
  var showDefaultWallpaperDialog by remember { mutableStateOf(false) }

  BackHandler(enabled = selectedTab != 0) { selectedTab = 0 }

  val usersByUid = remember(approvedUsers) { approvedUsers.associateBy { it.uid } }
  val isAdmin = currentUser.roleEnum == UserRole.ADMIN
  val pendingCount =
    remember(adminUsers) { adminUsers.count { it.approvalEnum == ApprovalStatus.PENDING } }
  val openReportsCount = remember(adminReports) { adminReports.count { it.status == "OPEN" } }
  val adminBadgeCount = pendingCount + openReportsCount

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Obsidian950)) {
    val useNavRail = maxWidth >= 680.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useNavRail) {
        NavigationRail(
          containerColor = Obsidian900,
          contentColor = TextSecondary,
          modifier = Modifier.fillMaxHeight().statusBarsPadding(),
        ) {
          Spacer(modifier = Modifier.height(12.dp))
          NavigationRailItem(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            icon = { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Chats") },
            label = { Text("Chats") },
            colors =
              NavigationRailItemDefaults.colors(
                selectedIconColor = Color.White,
                selectedTextColor = Amethyst300,
                indicatorColor = Amethyst500,
                unselectedIconColor = TextMuted,
                unselectedTextColor = TextMuted,
              ),
          )
          NavigationRailItem(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            icon = { Icon(Icons.Rounded.Call, contentDescription = "Calls") },
            label = { Text("Calls") },
            colors =
              NavigationRailItemDefaults.colors(
                selectedIconColor = Color.White,
                selectedTextColor = Amethyst300,
                indicatorColor = Amethyst500,
                unselectedIconColor = TextMuted,
                unselectedTextColor = TextMuted,
              ),
          )
          NavigationRailItem(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            icon = {
              BadgedBox(
                badge = {
                  if (isAdmin && adminBadgeCount > 0) {
                    Badge(containerColor = Amethyst500) { Text("$adminBadgeCount") }
                  }
                }
              ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = "Profile")
              }
            },
            label = { Text("Profile") },
            colors =
              NavigationRailItemDefaults.colors(
                selectedIconColor = Color.White,
                selectedTextColor = Amethyst300,
                indicatorColor = Amethyst500,
                unselectedIconColor = TextMuted,
                unselectedTextColor = TextMuted,
              ),
          )
        }
      }

      Scaffold(
        containerColor = Obsidian950,
        contentWindowInsets = WindowInsets.navigationBars,
        bottomBar = {
          if (!useNavRail) {
            NavigationBar(
              containerColor = Obsidian900,
              tonalElevation = 0.dp,
            ) {
              NavigationBarItem(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                icon = { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Chats") },
                label = { Text("Chats") },
                modifier = Modifier.testTag("nav_chats"),
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = Amethyst300,
                    indicatorColor = Amethyst500,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                  ),
              )
              NavigationBarItem(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                icon = { Icon(Icons.Rounded.Call, contentDescription = "Calls") },
                label = { Text("Calls") },
                modifier = Modifier.testTag("nav_calls"),
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = Amethyst300,
                    indicatorColor = Amethyst500,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                  ),
              )
              NavigationBarItem(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                icon = {
                  BadgedBox(
                    badge = {
                      if (isAdmin && adminBadgeCount > 0) {
                        Badge(containerColor = Amethyst500) { Text("$adminBadgeCount") }
                      }
                    }
                  ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = "Profile")
                  }
                },
                label = { Text("Profile") },
                modifier = Modifier.testTag("nav_profile"),
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = Amethyst300,
                    indicatorColor = Amethyst500,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                  ),
              )
            }
          }
        },
        floatingActionButton = {
          if (selectedTab == 0) {
            FloatingActionButton(
              onClick = { showSearchUsersSheet = true },
              containerColor = Amethyst500,
              contentColor = Color.White,
              shape = CircleShape,
              modifier = Modifier.testTag("new_chat_fab"),
            ) {
              Icon(Icons.Rounded.PersonSearch, contentDescription = "Find users by username")
            }
          }
        },
      ) { innerPadding ->
        Box(
          modifier =
            Modifier.fillMaxSize().padding(innerPadding).statusBarsPadding(),
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            when (selectedTab) {
              0 ->
                ChatsInboxTab(
                  currentUser = currentUser,
                  conversations = conversations,
                  usersByUid = usersByUid,
                  blockedByMe = blocks.first,
                  appLockEnabled = appLockEnabled,
                  onToggleAppLock = onToggleAppLock,
                  onOpenWallpaperPicker = { showDefaultWallpaperDialog = true },
                  onLockApp = onLockApp,
                  onOpenSearchUsers = { showSearchUsersSheet = true },
                  onOpenChat = onOpenChat,
                  onClearChatForMe = onClearChatForMe,
                  onDeleteChatForMe = onDeleteChatForMe,
                  onDeleteChatForEveryone = onDeleteChatForEveryone,
                  onClearMyMessages = onClearMyMessages,
                  onDeleteAllChatsForMe = onDeleteAllChatsForMe,
                  onDeleteAllChatsForEveryone = onDeleteAllChatsForEveryone,
                  onOpenAdminConsole = if (isAdmin) ({ showAdminSheet = true }) else null,
                  adminBadgeCount = adminBadgeCount,
                )
              1 ->
                CallHistoryTab(
                  currentUserId = currentUser.uid,
                  calls = calls,
                  usersByUid = usersByUid,
                  onCallback = onStartCall,
                  onDeleteCallForMe = onDeleteCallForMe,
                  onDeleteCallForEveryone = onDeleteCallForEveryone,
                  onClearAllCallsForMe = onClearAllCallsForMe,
                  onDeleteAllCallsForEveryone = onDeleteAllCallsForEveryone,
                )
              2 ->
                ProfileTab(
                  currentUser = currentUser,
                  blockedIds = blocks.first,
                  usersByUid = usersByUid,
                  adminBadgeCount = adminBadgeCount,
                  appLockEnabled = appLockEnabled,
                  onToggleAppLock = onToggleAppLock,
                  onOpenWallpaperPicker = { showDefaultWallpaperDialog = true },
                  onUnblockUser = onUnblockUser,
                  onUpdateProfile = onUpdateProfile,
                  onOpenAdminConsole = if (isAdmin) ({ showAdminSheet = true }) else null,
                  onLockApp = onLockApp,
                  onSignOut = onSignOut,
                )
            }
          }
        }
      }
    }
  }

  if (showSearchUsersSheet) {
    ModalBottomSheet(
      onDismissRequest = { showSearchUsersSheet = false },
      containerColor = Obsidian900,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      SearchUsersSheet(
        currentUid = currentUser.uid,
        approvedUsers = approvedUsers,
        blockedByMe = blocks.first,
        onSelectUser = { user ->
          showSearchUsersSheet = false
          onOpenChat(user)
        },
        onVoiceCall = { user ->
          showSearchUsersSheet = false
          onStartCall(user, CallType.VOICE)
        },
        onVideoCall = { user ->
          showSearchUsersSheet = false
          onStartCall(user, CallType.VIDEO)
        },
      )
    }
  }

  if (showAdminSheet && isAdmin) {
    ModalBottomSheet(
      onDismissRequest = { showAdminSheet = false },
      containerColor = Obsidian900,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      AdminConsoleSheet(
        users = adminUsers,
        reports = adminReports,
        onApprove = onApproveUser,
        onUpdateReport = onUpdateReportStatus,
      )
    }
  }
  if (showDefaultWallpaperDialog) {
    ChatWallpaperPickerDialog(
      title = "Default Chat Wallpaper",
      currentSpec = defaultWallpaperSpec,
      currentDimPercent = wallpaperDimPercent,
      allowPerChat = false,
      onSaveCustomImage = onSaveCustomWallpaper,
      onApplyForAllChats = { spec, dim ->
        showDefaultWallpaperDialog = false
        onSetDefaultWallpaper(spec, dim)
      },
      onDismiss = { showDefaultWallpaperDialog = false },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatsInboxTab(
  currentUser: UserPrivate,
  conversations: List<Conversation>,
  usersByUid: Map<String, UserDirectory>,
  blockedByMe: Set<String>,
  appLockEnabled: Boolean,
  onToggleAppLock: (Boolean) -> Unit,
  onOpenWallpaperPicker: () -> Unit,
  onLockApp: () -> Unit,
  onOpenSearchUsers: () -> Unit,
  onOpenChat: (UserDirectory) -> Unit,
  onClearChatForMe: (String) -> Unit,
  onDeleteChatForMe: (String) -> Unit,
  onDeleteChatForEveryone: (String) -> Unit,
  onClearMyMessages: (String) -> Unit,
  onDeleteAllChatsForMe: () -> Unit,
  onDeleteAllChatsForEveryone: () -> Unit,
  onOpenAdminConsole: (() -> Unit)?,
  adminBadgeCount: Int,
) {
  var filterQuery by remember { mutableStateOf("") }
  var selectedConvForAction by remember { mutableStateOf<Pair<Conversation, UserDirectory>?>(null) }
  var inboxMenuExpanded by remember { mutableStateOf(false) }
  var showDeleteAllChatsDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = "Chatgram",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier =
              Modifier.size(8.dp).clip(CircleShape).background(EmeraldOnline)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "@${currentUser.username} · Private 1-on-1",
            style = MaterialTheme.typography.bodySmall,
            color = Amethyst300,
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        if (onOpenAdminConsole != null) {
          IconButton(
            onClick = onOpenAdminConsole,
            modifier = Modifier.testTag("inbox_admin_button"),
          ) {
            BadgedBox(
              badge = {
                if (adminBadgeCount > 0) {
                  Badge(containerColor = Amethyst500) { Text("$adminBadgeCount") }
                }
              }
            ) {
              Icon(
                imageVector = Icons.Rounded.AdminPanelSettings,
                contentDescription = "Admin console",
                tint = Amethyst300,
              )
            }
          }
        }
        IconButton(
          onClick = onOpenSearchUsers,
          modifier = Modifier.testTag("inbox_search_users_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.PersonSearch,
            contentDescription = "Find member by ID",
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Box {
          IconButton(
            onClick = { inboxMenuExpanded = true },
            modifier = Modifier.testTag("inbox_more_menu"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = "Chatgram settings menu",
              tint = TextSecondary,
            )
          }
          DropdownMenu(
            expanded = inboxMenuExpanded,
            onDismissRequest = { inboxMenuExpanded = false },
            containerColor = Obsidian850,
          ) {
            DropdownMenuItem(
              text = {
                Text(
                  if (appLockEnabled) "App Password Lock: ON" else "App Password Lock: OFF",
                  color = if (appLockEnabled) EmeraldOnline else MaterialTheme.colorScheme.onSurface,
                )
              },
              leadingIcon = {
                Icon(
                  Icons.Rounded.Lock,
                  contentDescription = null,
                  tint = if (appLockEnabled) EmeraldOnline else TextSecondary,
                )
              },
              onClick = {
                inboxMenuExpanded = false
                onToggleAppLock(!appLockEnabled)
              },
              modifier = Modifier.testTag("inbox_menu_app_lock_toggle"),
            )
            DropdownMenuItem(
              text = { Text("Chat Wallpaper") },
              leadingIcon = { Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = Amethyst300) },
              onClick = {
                inboxMenuExpanded = false
                onOpenWallpaperPicker()
              },
              modifier = Modifier.testTag("inbox_menu_wallpaper"),
            )
            DropdownMenuItem(
              text = { Text("Delete All Chats", color = RoseAlert) },
              leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = RoseAlert) },
              onClick = {
                inboxMenuExpanded = false
                showDeleteAllChatsDialog = true
              },
              modifier = Modifier.testTag("inbox_menu_delete_all_chats"),
            )
            DropdownMenuItem(
              text = { Text("Lock App Now") },
              leadingIcon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = Amethyst300) },
              onClick = {
                inboxMenuExpanded = false
                onLockApp()
              },
              modifier = Modifier.testTag("inbox_menu_lock_now"),
            )
          }
        }
      }
    }

    OutlinedTextField(
      value = filterQuery,
      onValueChange = { filterQuery = it },
      placeholder = { Text("Filter private conversations...") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
      singleLine = true,
      shape = RoundedCornerShape(18.dp),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Amethyst400,
          unfocusedBorderColor = Obsidian700,
          focusedContainerColor = Obsidian850,
          unfocusedContainerColor = Obsidian850,
        ),
      modifier =
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).testTag("inbox_filter_input"),
    )

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        onClick = { onToggleAppLock(!appLockEnabled) },
        shape = RoundedCornerShape(50),
        color = if (appLockEnabled) EmeraldOnline.copy(alpha = 0.16f) else Obsidian850,
        border = BorderStroke(1.dp, if (appLockEnabled) EmeraldOnline else ObsidianOutline),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("quick_lock_toggle_chip"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = if (appLockEnabled) EmeraldOnline else TextSecondary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (appLockEnabled) "Lock: ON" else "Lock: OFF",
            style = MaterialTheme.typography.labelLarge,
            color = if (appLockEnabled) EmeraldOnline else MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      Surface(
        onClick = onOpenWallpaperPicker,
        shape = RoundedCornerShape(50),
        color = Obsidian850,
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("quick_wallpaper_chip"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Wallpaper,
            contentDescription = null,
            tint = Amethyst300,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "Wallpaper",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      if (conversations.isNotEmpty()) {
        Surface(
          onClick = { showDeleteAllChatsDialog = true },
          shape = RoundedCornerShape(50),
          color = RoseAlert.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.55f)),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("quick_delete_all_chats_chip"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = null,
              tint = RoseAlert,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "Delete All Chats",
              style = MaterialTheme.typography.labelLarge,
              color = RoseAlert,
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(2.dp))

    val filtered =
      remember(conversations, usersByUid, filterQuery) {
        val q = filterQuery.trim().lowercase()
        conversations.mapNotNull { conv ->
          val peerUid = conv.peerUid(currentUser.uid)
          val peer = usersByUid[peerUid] ?: return@mapNotNull null
          if (
            q.isEmpty() ||
              peer.usernameLower.contains(q) ||
              peer.displayName.lowercase().contains(q)
          ) {
            conv to peer
          } else {
            null
          }
        }
      }

    if (filtered.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(
            modifier =
              Modifier.size(72.dp)
                .clip(CircleShape)
                .background(Amethyst500.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.ChatBubbleOutline,
              contentDescription = null,
              tint = Amethyst300,
              modifier = Modifier.size(34.dp),
            )
          }
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = if (conversations.isEmpty()) "No private chats yet" else "No matching chats",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Search approved members by @username to start a private conversation.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
          Spacer(modifier = Modifier.height(18.dp))
          Button(
            onClick = onOpenSearchUsers,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Amethyst500),
          ) {
            Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Find Users by Username")
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filtered, key = { it.first.id }) { (conv, peer) ->
          val isBlocked = blockedByMe.contains(peer.uid)
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = Obsidian850,
            border = BorderStroke(1.dp, Obsidian700.copy(alpha = 0.7f)),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .combinedClickable(
                  onClick = { onOpenChat(peer) },
                  onLongClick = { selectedConvForAction = conv to peer },
                )
                .testTag("conversation_card_${peer.usernameLower}"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              AvatarView(
                displayName = peer.displayName,
                avatarBase64 = peer.avatarBase64,
                avatarPreset = peer.avatarPreset,
                size = 54.dp,
                showPresence = true,
                isOnline = peer.online,
              )
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                      text = peer.displayName,
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (isBlocked) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = "Blocked",
                        tint = RoseAlert,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                  Text(
                    text = TimeFormatters.formatInboxTime(conv.lastMessageAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                  )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text =
                    if (peer.online) "@${peer.username} · Online"
                    else "@${peer.username} · ${TimeFormatters.formatLastSeen(false, peer.lastSeenAt)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = if (peer.online) EmeraldOnline else TextMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (conv.lastMessageType == "IMAGE") {
                    Icon(
                      imageVector = Icons.Rounded.Photo,
                      contentDescription = null,
                      tint = Amethyst300,
                      modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                  } else if (conv.lastMessageType == "VOICE") {
                    Icon(
                      imageVector = Icons.Rounded.Mic,
                      contentDescription = null,
                      tint = Amethyst300,
                      modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                  }
                  Text(
                    text =
                      conv.lastMessageText.ifBlank { "Tap to send a private message" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  val actionTarget = selectedConvForAction
  if (actionTarget != null) {
    val (conv, peer) = actionTarget
    AlertDialog(
      onDismissRequest = { selectedConvForAction = null },
      containerColor = Obsidian850,
      title = { Text("Chat with @${peer.username}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Manage messages or delete this chat:",
            color = TextSecondary,
          )
          OutlinedButton(
            onClick = {
              selectedConvForAction = null
              onClearChatForMe(conv.id)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ObsidianOutline),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("inbox_clear_chat_for_me_button"),
          ) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Clear Chat (For Me)", color = MaterialTheme.colorScheme.onSurface)
          }
          OutlinedButton(
            onClick = {
              selectedConvForAction = null
              onDeleteChatForMe(conv.id)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("inbox_delete_chat_button"),
          ) {
            Icon(Icons.Rounded.Delete, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete Chat (For Me)", color = RoseAlert)
          }
          OutlinedButton(
            onClick = {
              selectedConvForAction = null
              onClearMyMessages(conv.id)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("inbox_clear_my_messages_button"),
          ) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete All Messages (Everyone)", color = RoseAlert)
          }
          Button(
            onClick = {
              selectedConvForAction = null
              onDeleteChatForEveryone(conv.id)
            },
            colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("inbox_delete_chat_everyone_button"),
          ) {
            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete Chat (Everyone)")
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { selectedConvForAction = null }) { Text("Cancel") }
      },
    )
  }

  if (showDeleteAllChatsDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteAllChatsDialog = false },
      containerColor = Obsidian850,
      title = { Text("Delete All Chats?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Delete every conversation only from your phone, or permanently delete all chats and messages for everyone.",
            color = TextSecondary,
          )
          Button(
            onClick = {
              showDeleteAllChatsDialog = false
              onDeleteAllChatsForEveryone()
            },
            colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("confirm_delete_all_chats_everyone"),
          ) {
            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete All for Everyone")
          }
          OutlinedButton(
            onClick = {
              showDeleteAllChatsDialog = false
              onDeleteAllChatsForMe()
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("confirm_delete_all_chats_me"),
          ) {
            Icon(Icons.Rounded.Delete, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete All for Me", color = RoseAlert)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showDeleteAllChatsDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun SearchUsersSheet(
  currentUid: String,
  approvedUsers: List<UserDirectory>,
  blockedByMe: Set<String>,
  onSelectUser: (UserDirectory) -> Unit,
  onVoiceCall: (UserDirectory) -> Unit,
  onVideoCall: (UserDirectory) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  val cleanQuery = remember(searchQuery) { searchQuery.trim().removePrefix("@").lowercase() }
  val candidates =
    remember(approvedUsers, currentUid, cleanQuery) {
      if (cleanQuery.length < 3) {
        emptyList()
      } else {
        approvedUsers.filter { it.uid != currentUid && it.usernameLower == cleanQuery }
      }
    }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
  ) {
    Text(
      text = "Find Member by ID",
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = "Members are private. Enter their exact @username ID to connect.",
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary,
    )
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it.take(30) },
      placeholder = { Text("Enter exact @username ID...") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Amethyst300) },
      singleLine = true,
      shape = RoundedCornerShape(16.dp),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Amethyst400,
          unfocusedBorderColor = ObsidianOutline,
          focusedContainerColor = Obsidian850,
          unfocusedContainerColor = Obsidian850,
        ),
      modifier = Modifier.fillMaxWidth().testTag("search_username_input"),
    )
    Spacer(modifier = Modifier.height(14.dp))

    if (cleanQuery.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = Amethyst300,
            modifier = Modifier.size(28.dp),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Type exact @username ID above to find someone.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
          )
        }
      }
    } else if (candidates.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text =
            if (cleanQuery.length < 3) "Enter at least 3 characters of the exact @username ID."
            else "No approved member found with ID @$cleanQuery.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextMuted,
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().height(340.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(candidates, key = { it.uid }) { user ->
          val blocked = blockedByMe.contains(user.uid)
          Surface(
            onClick = { onSelectUser(user) },
            shape = RoundedCornerShape(16.dp),
            color = Obsidian800,
            border = BorderStroke(1.dp, Obsidian700),
            modifier = Modifier.fillMaxWidth().testTag("directory_user_${user.usernameLower}"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              AvatarView(
                displayName = user.displayName,
                avatarBase64 = user.avatarBase64,
                avatarPreset = user.avatarPreset,
                size = 46.dp,
                showPresence = true,
                isOnline = user.online,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = user.displayName,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    "@${user.username}" +
                      if (blocked) " · Blocked"
                      else if (user.online) " · Online"
                      else "",
                  style = MaterialTheme.typography.bodySmall,
                  color = if (blocked) RoseAlert else if (user.online) EmeraldOnline else TextSecondary,
                )
              }
              if (!blocked) {
                IconButton(onClick = { onVoiceCall(user) }) {
                  Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Voice call ${user.displayName}",
                    tint = Amethyst300,
                  )
                }
                IconButton(onClick = { onVideoCall(user) }) {
                  Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = "Video call ${user.displayName}",
                    tint = Amethyst300,
                  )
                }
              }
            }
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(16.dp))
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallHistoryTab(
  currentUserId: String,
  calls: List<CallSession>,
  usersByUid: Map<String, UserDirectory>,
  onCallback: (UserDirectory, CallType) -> Unit,
  onDeleteCallForMe: (String) -> Unit,
  onDeleteCallForEveryone: (String) -> Unit,
  onClearAllCallsForMe: () -> Unit,
  onDeleteAllCallsForEveryone: () -> Unit,
) {
  var callToDelete by remember { mutableStateOf<CallSession?>(null) }
  var showClearAllCallsDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Call History",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "1-to-1 encrypted voice and video logs",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
      if (calls.isNotEmpty()) {
        OutlinedButton(
          onClick = { showClearAllCallsDialog = true },
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("clear_all_calls_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteSweep,
            contentDescription = null,
            tint = RoseAlert,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Clear All", color = RoseAlert)
        }
      }
    }

    if (calls.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(
            modifier =
              Modifier.size(72.dp).clip(CircleShape).background(Amethyst500.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Call,
              contentDescription = null,
              tint = Amethyst300,
              modifier = Modifier.size(32.dp),
            )
          }
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = "No calls yet",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Start a private voice or video call from any conversation.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(calls, key = { it.id }) { call ->
          val isOutgoing = call.callerId == currentUserId
          val peerUid = if (isOutgoing) call.calleeId else call.callerId
          val peer = usersByUid[peerUid]
          val peerName =
            peer?.displayName ?: if (isOutgoing) call.calleeDisplayName else call.callerDisplayName
          val peerUsername =
            peer?.username ?: if (isOutgoing) call.calleeUsername else call.callerUsername
          val isMissed =
            call.statusEnum == CallStatus.MISSED || call.statusEnum == CallStatus.REJECTED

          Surface(
            shape = RoundedCornerShape(18.dp),
            color = Obsidian850,
            border = BorderStroke(1.dp, Obsidian700),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .combinedClickable(
                  onClick = {},
                  onLongClick = { callToDelete = call },
                )
                .testTag("call_history_item_${call.id}"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              AvatarView(
                displayName = peerName,
                avatarBase64 = peer?.avatarBase64,
                avatarPreset = peer?.avatarPreset ?: AvatarPreset.AMETHYST.name,
                size = 48.dp,
                showPresence = peer != null,
                isOnline = peer?.online == true,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = peerName,
                  style = MaterialTheme.typography.titleMedium,
                  color = if (isMissed && !isOutgoing) RoseAlert else MaterialTheme.colorScheme.onSurface,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                  val directionIcon =
                    when {
                      isMissed && !isOutgoing -> Icons.AutoMirrored.Rounded.CallMissed
                      isOutgoing -> Icons.AutoMirrored.Rounded.CallMade
                      else -> Icons.AutoMirrored.Rounded.CallReceived
                    }
                  val tint =
                    when {
                      isMissed -> RoseAlert
                      isOutgoing -> Amethyst300
                      else -> EmeraldOnline
                    }
                  Icon(
                    imageVector = directionIcon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(15.dp),
                  )
                  Spacer(modifier = Modifier.width(5.dp))
                  val label =
                    when (call.statusEnum) {
                      CallStatus.MISSED -> if (isOutgoing) "Unanswered" else "Missed call"
                      CallStatus.REJECTED -> if (isOutgoing) "Declined" else "Rejected"
                      else ->
                        if (call.durationSec > 0)
                          "${if (isOutgoing) "Outgoing" else "Incoming"} · ${TimeFormatters.formatDurationSec(call.durationSec)}"
                        else if (isOutgoing) "Outgoing" else "Incoming"
                    }
                  Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isMissed) RoseAlert else TextSecondary,
                  )
                }
                Text(
                  text = "@$peerUsername · ${TimeFormatters.formatCallTimestamp(call.createdAt)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextMuted,
                )
              }
              if (peer != null) {
                IconButton(onClick = { onCallback(peer, CallType.VOICE) }) {
                  Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Voice call $peerName",
                    tint = Amethyst300,
                  )
                }
                IconButton(onClick = { onCallback(peer, CallType.VIDEO) }) {
                  Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = "Video call $peerName",
                    tint = Amethyst300,
                  )
                }
              }
              IconButton(
                onClick = { callToDelete = call },
                modifier = Modifier.testTag("delete_call_button_${call.id}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Delete,
                  contentDescription = "Delete call log",
                  tint = RoseAlert,
                )
              }
            }
          }
        }
      }
    }
  }

  val targetCall = callToDelete
  if (targetCall != null) {
    AlertDialog(
      onDismissRequest = { callToDelete = null },
      containerColor = Obsidian850,
      title = { Text("Delete Call Log?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Remove this call from your history only or delete it for everyone.",
            color = TextSecondary,
          )
          Button(
            onClick = {
              val id = targetCall.id
              callToDelete = null
              if (id.isNotBlank()) onDeleteCallForEveryone(id)
            },
            colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("delete_call_everyone_button"),
          ) {
            Text("Delete for Everyone")
          }
          OutlinedButton(
            onClick = {
              val id = targetCall.id
              callToDelete = null
              if (id.isNotBlank()) onDeleteCallForMe(id)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("delete_call_me_button"),
          ) {
            Text("Delete for Me", color = RoseAlert)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { callToDelete = null }) { Text("Cancel") }
      },
    )
  }

  if (showClearAllCallsDialog) {
    AlertDialog(
      onDismissRequest = { showClearAllCallsDialog = false },
      containerColor = Obsidian850,
      title = { Text("Clear All Call History?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Delete all call logs only from your device, or delete them for everyone.",
            color = TextSecondary,
          )
          Button(
            onClick = {
              showClearAllCallsDialog = false
              onDeleteAllCallsForEveryone()
            },
            colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("clear_calls_everyone_button"),
          ) {
            Text("Delete All for Everyone")
          }
          OutlinedButton(
            onClick = {
              showClearAllCallsDialog = false
              onClearAllCallsForMe()
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("clear_calls_me_button"),
          ) {
            Text("Clear All for Me", color = RoseAlert)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showClearAllCallsDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun ProfileTab(
  currentUser: UserPrivate,
  blockedIds: Set<String>,
  usersByUid: Map<String, UserDirectory>,
  adminBadgeCount: Int,
  appLockEnabled: Boolean,
  onToggleAppLock: (Boolean) -> Unit,
  onOpenWallpaperPicker: () -> Unit,
  onUnblockUser: (String, String) -> Unit,
  onUpdateProfile: (String, String, String?, String, () -> Unit) -> Unit,
  onOpenAdminConsole: (() -> Unit)?,
  onLockApp: () -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var showEditDialog by remember { mutableStateOf(false) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri: Uri? ->
        if (uri != null) {
          scope.launch {
            MediaUtils.encodeImageUriToBase64(context, uri, maxDimension = 256, maxBase64Chars = 110_000)
              .onSuccess { b64 ->
                onUpdateProfile(
                  currentUser.displayName,
                  currentUser.bio,
                  b64,
                  currentUser.avatarPreset,
                ) {}
              }
          }
        }
      },
    )

  Column(
    modifier =
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
  ) {
    Text(
      text = "Profile & Security",
      style = MaterialTheme.typography.headlineMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.height(16.dp))

    Surface(
      shape = RoundedCornerShape(24.dp),
      color = Obsidian850,
      border = BorderStroke(1.dp, ObsidianOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(contentAlignment = Alignment.BottomEnd) {
          AvatarView(
            displayName = currentUser.displayName,
            avatarBase64 = currentUser.avatarBase64,
            avatarPreset = currentUser.avatarPreset,
            size = 92.dp,
            showPresence = true,
            isOnline = currentUser.online,
          )
          Surface(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            shape = CircleShape,
            color = Amethyst500,
            modifier = Modifier.size(48.dp).testTag("profile_photo_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = "Update profile picture",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = currentUser.displayName,
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "@${currentUser.username}",
          style = MaterialTheme.typography.bodyMedium,
          color = Amethyst300,
        )
        if (currentUser.bio.isNotBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = currentUser.bio,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(50),
          color = EmeraldOnline.copy(alpha = 0.14f),
        ) {
          Text(
            text =
              if (currentUser.roleEnum == UserRole.ADMIN) "APPROVED · WORKSPACE ADMIN"
              else "APPROVED PRIVATE MEMBER",
            style = MaterialTheme.typography.labelSmall,
            color = EmeraldOnline,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          )
        }

        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
          onClick = { showEditDialog = true },
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, ObsidianOutline),
          modifier = Modifier.testTag("edit_profile_button"),
        ) {
          Icon(Icons.Rounded.Edit, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Edit Name & Bio", color = MaterialTheme.colorScheme.onSurface)
        }
      }
    }

    if (onOpenAdminConsole != null) {
      Spacer(modifier = Modifier.height(14.dp))
      Surface(
        onClick = onOpenAdminConsole,
        shape = RoundedCornerShape(20.dp),
        color = Amethyst900.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, Amethyst500.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().testTag("open_admin_console_button"),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.AdminPanelSettings,
              contentDescription = null,
              tint = Amethyst300,
              modifier = Modifier.size(26.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text = "Admin Console",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
              )
              Text(
                text = "Approve registrations & review safety reports",
                style = MaterialTheme.typography.bodySmall,
                color = Amethyst300,
              )
            }
          }
          if (adminBadgeCount > 0) {
            Badge(containerColor = Amethyst500) { Text("$adminBadgeCount") }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Surface(
      shape = RoundedCornerShape(20.dp),
      color = Obsidian850,
      border = BorderStroke(1.dp, Obsidian700),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = "App Password Lock",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  if (appLockEnabled) "ON — Ask password when opening app"
                  else "OFF — Open directly after Google Sign-In",
                style = MaterialTheme.typography.bodySmall,
                color = if (appLockEnabled) EmeraldOnline else TextMuted,
              )
            }
          }
          Switch(
            checked = appLockEnabled,
            onCheckedChange = onToggleAppLock,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Amethyst500,
              ),
            modifier = Modifier.testTag("profile_app_lock_switch"),
          )
        }

        Surface(
          onClick = onOpenWallpaperPicker,
          shape = RoundedCornerShape(14.dp),
          color = Obsidian800,
          border = BorderStroke(1.dp, Obsidian700),
          modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("profile_wallpaper_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "Chat Wallpaper",
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Choose theme or custom gallery photo",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            }
            Text("Change", style = MaterialTheme.typography.labelLarge, color = Amethyst300)
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Surface(
      shape = RoundedCornerShape(20.dp),
      color = Obsidian850,
      border = BorderStroke(1.dp, Obsidian700),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Security, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Blocked Users (${blockedIds.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (blockedIds.isEmpty()) {
          Text(
            text = "No blocked users. You can block or report anyone from inside a chat.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
        } else {
          blockedIds.forEach { uid ->
            val peer = usersByUid[uid]
            val uname = peer?.username ?: uid.take(8)
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${peer?.displayName ?: "User"} (@$uname)",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
              TextButton(onClick = { onUnblockUser(uid, uname) }) {
                Text("Unblock", color = Amethyst300)
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(16.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedButton(
        onClick = onLockApp,
        modifier = Modifier.weight(1f).height(50.dp).testTag("lock_app_button"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
      ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Lock App", color = MaterialTheme.colorScheme.onSurface)
      }

      OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier.weight(1f).height(50.dp).testTag("profile_sign_out_button"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.5f)),
      ) {
        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Sign Out", color = RoseAlert)
      }
    }
    Spacer(modifier = Modifier.height(24.dp))
  }

  if (showEditDialog) {
    var nameInput by remember { mutableStateOf(currentUser.displayName) }
    var bioInput by remember { mutableStateOf(currentUser.bio) }
    var presetInput by remember { mutableStateOf(currentUser.avatarPreset) }

    AlertDialog(
      onDismissRequest = { showEditDialog = false },
      containerColor = Obsidian850,
      title = { Text("Edit Profile") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = nameInput,
            onValueChange = { nameInput = it.take(50) },
            label = { Text("Display Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = bioInput,
            onValueChange = { bioInput = it.take(160) },
            label = { Text("Bio") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onUpdateProfile(nameInput, bioInput, currentUser.avatarBase64, presetInput) {
              showEditDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = Amethyst500),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun AdminConsoleSheet(
  users: List<UserDirectory>,
  reports: List<UserReport>,
  onApprove: (String, Boolean) -> Unit,
  onUpdateReport: (String, String) -> Unit,
) {
  var tab by remember { mutableIntStateOf(0) }
  val pending = users.filter { it.approvalEnum == ApprovalStatus.PENDING }
  val approved = users.filter { it.approvalEnum == ApprovalStatus.APPROVED }

  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Text(
      text = "Private Admin Console",
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = "Approve member registrations & review user safety reports",
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary,
    )
    Spacer(modifier = Modifier.height(12.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Surface(
        onClick = { tab = 0 },
        shape = RoundedCornerShape(12.dp),
        color = if (tab == 0) Amethyst500 else Obsidian800,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "Approvals (${pending.size})",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          )
        }
      }
      Surface(
        onClick = { tab = 1 },
        shape = RoundedCornerShape(12.dp),
        color = if (tab == 1) Amethyst500 else Obsidian800,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "Reports (${reports.count { it.status == "OPEN" }})",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    LazyColumn(
      modifier = Modifier.fillMaxWidth().height(360.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (tab == 0) {
        if (pending.isEmpty()) {
          item {
            Text(
              text = "No pending registration requests (${approved.size} active members).",
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
              modifier = Modifier.padding(vertical = 24.dp),
            )
          }
        } else {
          items(pending, key = { it.uid }) { req ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = Obsidian800,
              border = BorderStroke(1.dp, Obsidian700),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                AvatarView(
                  displayName = req.displayName,
                  avatarBase64 = req.avatarBase64,
                  avatarPreset = req.avatarPreset,
                  size = 44.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(req.displayName, style = MaterialTheme.typography.titleMedium)
                  Text("@${req.username}", style = MaterialTheme.typography.bodySmall, color = Amethyst300)
                }
                IconButton(onClick = { onApprove(req.uid, false) }) {
                  Icon(Icons.Rounded.Close, contentDescription = "Decline", tint = RoseAlert)
                }
                IconButton(onClick = { onApprove(req.uid, true) }) {
                  Icon(Icons.Rounded.Check, contentDescription = "Approve", tint = EmeraldOnline)
                }
              }
            }
          }
        }
      } else {
        if (reports.isEmpty()) {
          item {
            Text(
              text = "No safety reports submitted.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
              modifier = Modifier.padding(vertical = 24.dp),
            )
          }
        } else {
          items(reports, key = { it.id }) { report ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = Obsidian800,
              border = BorderStroke(1.dp, Obsidian700),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "@${report.reportedUsername} · ${report.reason}",
                    style = MaterialTheme.typography.titleMedium,
                    color = RoseAlert,
                  )
                  Text(
                    text = report.status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (report.status == "OPEN") AmberPending else EmeraldOnline,
                  )
                }
                if (report.details.isNotBlank()) {
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = report.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                  )
                }
                if (report.status == "OPEN") {
                  Spacer(modifier = Modifier.height(8.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = { onUpdateReport(report.id, "DISMISSED") },
                      shape = RoundedCornerShape(10.dp),
                    ) {
                      Text("Dismiss", color = TextSecondary)
                    }
                    Button(
                      onClick = {
                        onApprove(report.reportedUserId, false)
                        onUpdateReport(report.id, "RESOLVED")
                      },
                      shape = RoundedCornerShape(10.dp),
                      colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
                    ) {
                      Text("Suspend User")
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(16.dp))
  }
}
