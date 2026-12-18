package com.example.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.theme.Amethyst300
import com.example.ui.theme.Amethyst400
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextSecondary

import kotlinx.coroutines.Job

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) {
    val host = context.findActivity() ?: context
    runCatching { CredentialManager.create(host) }.getOrNull()
  }

  var isCheckingAuto by remember { mutableStateOf(credentialManager != null) }
  var isSigningIn by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var autoSignInJob by remember { mutableStateOf<Job?>(null) }

  LaunchedEffect(credentialManager) {
    val cm = credentialManager
    if (cm == null) {
      isCheckingAuto = false
      return@LaunchedEffect
    }
    autoSignInJob =
      attemptAutoSignIn(
        context = context,
        credentialManager = cm,
        onAuthSuccess = {
          isCheckingAuto = false
          onAuthSuccess()
        },
        onUnauthenticated = { isCheckingAuto = false },
        scope = scope,
      )
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(Obsidian950, Obsidian900, Color(0xFF150A26)),
          )
        )
        .statusBarsPadding()
        .navigationBarsPadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 520.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(152.dp)
              .clip(RoundedCornerShape(24.dp))
              .border(1.dp, ObsidianOutline.copy(alpha = 0.6f), RoundedCornerShape(24.dp)),
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_chatgram_hero_1797525332077),
            contentDescription = "Chatgram private network artwork",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Obsidian950.copy(alpha = 0.9f)),
                  )
                )
          )
          Surface(
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            shape = RoundedCornerShape(50),
            color = Obsidian800.copy(alpha = 0.88f),
            border = androidx.compose.foundation.BorderStroke(1.dp, Amethyst500.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = Amethyst300,
                modifier = Modifier.size(14.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "INVITE-ONLY PRIVATE MESSENGER",
                style = MaterialTheme.typography.labelSmall,
                color = Amethyst300,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
          text = "Chatgram",
          style = MaterialTheme.typography.displaySmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text =
            "Private 1-to-1 conversations, voice notes, and HD audio/video calls. Zero feeds, zero noise.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          FeatureRow(
            icon = Icons.Rounded.VerifiedUser,
            title = "Admin-Approved Access",
            subtitle = "Private username & password login gated by workspace approval.",
          )
          FeatureRow(
            icon = Icons.Rounded.Shield,
            title = "Strict 1-to-1 Privacy",
            subtitle = "Live delivery & seen receipts, presence tracking, and block/report.",
          )
          FeatureRow(
            icon = Icons.Rounded.Videocam,
            title = "Encrypted Audio & Video Calls",
            subtitle = "Instant WebRTC calling with missed call logs and call history.",
          )
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
      ) {
        if (errorMessage != null) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = RoseAlert.copy(alpha = 0.14f),
            border = androidx.compose.foundation.BorderStroke(1.dp, RoseAlert.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
          ) {
            Text(
              text = errorMessage!!,
              style = MaterialTheme.typography.bodySmall,
              color = RoseAlert,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        Button(
          onClick = {
            val cm = credentialManager
            if (cm == null) {
              errorMessage = "Google Credential Manager is unavailable on this device."
              return@Button
            }
            val inFlightAutoJob = autoSignInJob
            autoSignInJob = null
            errorMessage = null
            isCheckingAuto = false
            isSigningIn = true
            onGoogleSignInClicked(
              context = context,
              credentialManager = cm,
              onAuthSuccess = {
                isSigningIn = false
                onAuthSuccess()
              },
              onAuthError = { msg ->
                isSigningIn = false
                errorMessage = msg
              },
              scope = scope,
              onAuthCancelled = { isSigningIn = false },
              priorAutoSignInJob = inFlightAutoJob,
            )
          },
          enabled = !isSigningIn,
          modifier =
            Modifier.fillMaxWidth().height(56.dp).testTag("google_sign_in_button"),
          shape = RoundedCornerShape(18.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = Amethyst500,
              contentColor = Color.White,
            ),
        ) {
          if (isSigningIn) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              color = Color.White,
              strokeWidth = 2.5.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = "Connecting...",
              style = MaterialTheme.typography.labelLarge,
            )
          } else {
            Text(
              text = "Continue with Google to Enter",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text =
            if (isCheckingAuto) "Checking saved session..."
            else "Google verification secures your device session before username login.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary.copy(alpha = 0.7f),
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun FeatureRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Obsidian800.copy(alpha = 0.7f),
    border = androidx.compose.foundation.BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(38.dp)
            .clip(CircleShape)
            .background(Amethyst500.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = Amethyst400,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
    }
  }
}
