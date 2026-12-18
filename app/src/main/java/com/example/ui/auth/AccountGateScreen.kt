package com.example.ui.auth

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.firestore.AuthRepository
import com.example.data.media.MediaUtils
import com.example.data.model.ApprovalStatus
import com.example.data.model.UserPrivate
import com.example.ui.components.AvatarPreset
import com.example.ui.components.AvatarView
import com.example.ui.theme.AmberPending
import com.example.ui.theme.Amethyst300
import com.example.ui.theme.Amethyst400
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun PrivateRegistrationScreen(
  authRepository: AuthRepository,
  defaultDisplayName: String,
  userEmail: String,
  onRegistered: () -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var username by remember { mutableStateOf("") }
  var displayName by remember { mutableStateOf(defaultDisplayName) }
  var bio by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  var avatarBase64 by remember { mutableStateOf<String?>(null) }
  var avatarPreset by remember { mutableStateOf(AvatarPreset.AMETHYST.name) }
  var isSubmitting by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri: Uri? ->
        if (uri != null) {
          scope.launch {
            MediaUtils.encodeImageUriToBase64(context, uri, maxDimension = 256, maxBase64Chars = 110_000)
              .onSuccess { b64 -> avatarBase64 = b64 }
              .onFailure { err -> errorMsg = err.localizedMessage ?: "Could not load photo" }
          }
        }
      },
    )

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(Obsidian950, Obsidian900, Color(0xFF150A26))))
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 520.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Private Registration",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = userEmail,
            style = MaterialTheme.typography.bodySmall,
            color = Amethyst300,
          )
        }
        IconButton(onClick = onSignOut, modifier = Modifier.testTag("reg_sign_out_button")) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Logout,
            contentDescription = "Sign out",
            tint = TextSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      Box(contentAlignment = Alignment.BottomEnd) {
        AvatarView(
          displayName = displayName.ifBlank { username.ifBlank { "C" } },
          avatarBase64 = avatarBase64,
          avatarPreset = avatarPreset,
          size = 96.dp,
        )
        Surface(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          shape = CircleShape,
          color = Amethyst500,
          modifier = Modifier.size(48.dp).testTag("pick_avatar_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.CameraAlt,
              contentDescription = "Choose profile picture",
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AvatarPreset.entries.forEach { preset ->
          val selected = avatarBase64 == null && avatarPreset == preset.name
          Box(
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .size(32.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(preset.startColor, preset.endColor)))
                .border(
                  width = if (selected) 2.5.dp else 1.dp,
                  color = if (selected) Color.White else ObsidianOutline,
                  shape = CircleShape,
                )
                .clickable {
                  avatarBase64 = null
                  avatarPreset = preset.name
                }
          )
        }
      }

      Spacer(modifier = Modifier.height(22.dp))

      val fieldColors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Amethyst400,
          unfocusedBorderColor = ObsidianOutline,
          focusedContainerColor = Obsidian850,
          unfocusedContainerColor = Obsidian850,
        )

      OutlinedTextField(
        value = username,
        onValueChange = { raw ->
          username = raw.filter { it.isLetterOrDigit() || it == '_' || it == '.' }.take(24)
        },
        label = { Text("Unique Username") },
        placeholder = { Text("e.g. alex_noir") },
        leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
        singleLine = true,
        colors = fieldColors,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("reg_username_input"),
      )

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedTextField(
        value = displayName,
        onValueChange = { displayName = it.take(50) },
        label = { Text("Display Name") },
        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
        singleLine = true,
        colors = fieldColors,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("reg_display_name_input"),
      )

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedTextField(
        value = password,
        onValueChange = { password = it.take(64) },
        label = { Text("Chatgram Password (min 6 chars)") },
        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
        trailingIcon = {
          IconButton(onClick = { showPassword = !showPassword }) {
            Icon(
              imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
              contentDescription = "Toggle password visibility",
            )
          }
        },
        visualTransformation =
          if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        colors = fieldColors,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("reg_password_input"),
      )

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedTextField(
        value = bio,
        onValueChange = { bio = it.take(160) },
        label = { Text("Private Bio (optional)") },
        placeholder = { Text("Available for direct messages") },
        maxLines = 2,
        colors = fieldColors,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("reg_bio_input"),
      )

      if (errorMsg != null) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = errorMsg!!,
          style = MaterialTheme.typography.bodySmall,
          color = RoseAlert,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      Spacer(modifier = Modifier.height(22.dp))

      Button(
        onClick = {
          errorMsg = null
          isSubmitting = true
          scope.launch {
            authRepository
              .registerChatgramAccount(
                username = username,
                displayName = displayName,
                password = password,
                bio = bio,
                avatarBase64 = avatarBase64,
                avatarPreset = avatarPreset,
              )
              .onSuccess {
                isSubmitting = false
                onRegistered()
              }
              .onFailure { err ->
                isSubmitting = false
                errorMsg = err.localizedMessage ?: "Registration failed"
              }
          }
        },
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth().height(54.dp).testTag("register_submit_button"),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Amethyst500),
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
          Text(
            text = "Submit Private Registration",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text =
          if (userEmail.equals(AuthRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) {
            "Workspace owner detected — your admin account will activate immediately."
          } else {
            "New accounts require private admin approval before messaging unlocks."
          },
        style = MaterialTheme.typography.bodySmall,
        color = TextMuted,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
fun UsernamePasswordLoginScreen(
  user: UserPrivate,
  authRepository: AuthRepository,
  onUnlocked: () -> Unit,
  onSignOut: () -> Unit,
) {
  var usernameInput by remember(user.username) { mutableStateOf(user.username) }
  var passwordInput by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(Obsidian950, Obsidian900, Color(0xFF150A26))))
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 460.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      AvatarView(
        displayName = user.displayName,
        avatarBase64 = user.avatarBase64,
        avatarPreset = user.avatarPreset,
        size = 84.dp,
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = "Unlock Chatgram",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = "Enter your username and password for @${user.username}",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(24.dp))

      val fieldColors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Amethyst400,
          unfocusedBorderColor = ObsidianOutline,
          focusedContainerColor = Obsidian850,
          unfocusedContainerColor = Obsidian850,
        )

      OutlinedTextField(
        value = usernameInput,
        onValueChange = { usernameInput = it.trim() },
        label = { Text("Username") },
        leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
        singleLine = true,
        colors = fieldColors,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("login_username_input"),
      )

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedTextField(
        value = passwordInput,
        onValueChange = { passwordInput = it },
        label = { Text("Password") },
        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
        trailingIcon = {
          IconButton(onClick = { showPassword = !showPassword }) {
            Icon(
              imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
              contentDescription = "Toggle password",
            )
          }
        },
        visualTransformation =
          if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        colors = fieldColors,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("login_password_input"),
      )

      if (errorMsg != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = errorMsg!!,
          style = MaterialTheme.typography.bodySmall,
          color = RoseAlert,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      Spacer(modifier = Modifier.height(20.dp))

      Button(
        onClick = {
          if (authRepository.verifyCredentials(user, usernameInput, passwordInput)) {
            errorMsg = null
            onUnlocked()
          } else {
            errorMsg = "Invalid username or password."
          }
        },
        modifier = Modifier.fillMaxWidth().height(54.dp).testTag("login_unlock_button"),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Amethyst500),
      ) {
        Text("Sign In to Private Chats", style = MaterialTheme.typography.labelLarge)
      }

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("login_switch_account_button"),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ObsidianOutline),
      ) {
        Text("Switch Google Account", color = TextSecondary)
      }
    }
  }
}

@Composable
fun ApprovalPendingScreen(
  user: UserPrivate,
  onSignOut: () -> Unit,
) {
  val isRejected = user.approvalEnum == ApprovalStatus.REJECTED

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(Obsidian950, Obsidian900, Color(0xFF150A26))))
        .statusBarsPadding()
        .navigationBarsPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(28.dp),
      color = Obsidian800,
      border = androidx.compose.foundation.BorderStroke(1.dp, ObsidianOutline),
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 440.dp)
          .verticalScroll(rememberScrollState())
          .padding(24.dp),
    ) {
      Column(
        modifier = Modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier =
            Modifier.size(64.dp)
              .clip(CircleShape)
              .background(
                if (isRejected) RoseAlert.copy(alpha = 0.16f)
                else AmberPending.copy(alpha = 0.16f)
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector =
              if (isRejected) Icons.Rounded.WarningAmber else Icons.Rounded.HourglassTop,
            contentDescription = null,
            tint = if (isRejected) RoseAlert else AmberPending,
            modifier = Modifier.size(32.dp),
          )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = if (isRejected) "Registration Declined" else "Awaiting Admin Approval",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            if (isRejected) {
              "Your request for @${user.username} was declined by the workspace administrator."
            } else {
              "Your private account @${user.username} is queued for admin approval. This screen updates automatically once approved."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(22.dp))
        OutlinedButton(
          onClick = onSignOut,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pending_sign_out_button"),
          shape = RoundedCornerShape(16.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, ObsidianOutline),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Logout,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Sign Out", color = TextSecondary)
        }
      }
    }
  }
}
