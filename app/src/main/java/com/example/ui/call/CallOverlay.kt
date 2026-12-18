package com.example.ui.call

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.UserDirectory
import com.example.ui.components.AvatarPreset
import com.example.ui.components.AvatarView
import com.example.ui.components.TimeFormatters
import com.example.ui.theme.Amethyst300
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.TextSecondary
import com.example.webrtc.WebRtcCallController
import org.webrtc.SurfaceViewRenderer

@Composable
fun IncomingCallOverlay(
  call: CallSession,
  callerProfile: UserDirectory?,
  onAccept: () -> Unit,
  onReject: () -> Unit,
) {
  val context = LocalContext.current
  DisposableEffect(call.id) {
    val vibrator =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
          ?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      }
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator?.vibrate(
          VibrationEffect.createWaveform(longArrayOf(0L, 450L, 600L), 0)
        )
      } else {
        @Suppress("DEPRECATION")
        vibrator?.vibrate(longArrayOf(0L, 450L, 600L), 0)
      }
    }
    onDispose {
      runCatching { vibrator?.cancel() }
    }
  }

  val pulse by rememberInfiniteTransition(label = "incoming_pulse").animateFloat(
    initialValue = 1f,
    targetValue = 1.18f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(900),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "pulse",
  )

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(Obsidian950, Color(0xFF1D0D36), Obsidian950)))
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(28.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(modifier = Modifier.height(24.dp))
        Surface(
          shape = RoundedCornerShape(50),
          color = Amethyst500.copy(alpha = 0.2f),
        ) {
          Text(
            text =
              if (call.typeEnum == CallType.VIDEO) "INCOMING PRIVATE VIDEO CALL"
              else "INCOMING PRIVATE VOICE CALL",
            style = MaterialTheme.typography.labelSmall,
            color = Amethyst300,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
        Spacer(modifier = Modifier.height(36.dp))
        Box(contentAlignment = Alignment.Center) {
          Box(
            modifier =
              Modifier.size(144.dp)
                .scale(pulse)
                .clip(CircleShape)
                .background(Amethyst500.copy(alpha = 0.22f))
          )
          AvatarView(
            displayName = call.callerDisplayName,
            avatarBase64 = callerProfile?.avatarBase64,
            avatarPreset = callerProfile?.avatarPreset ?: AvatarPreset.AMETHYST.name,
            size = 112.dp,
          )
        }
        Spacer(modifier = Modifier.height(22.dp))
        Text(
          text = call.callerDisplayName,
          style = MaterialTheme.typography.headlineMedium,
          color = Color.White,
        )
        Text(
          text = "@${call.callerUsername}",
          style = MaterialTheme.typography.bodyMedium,
          color = Amethyst300,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Surface(
            onClick = onReject,
            shape = CircleShape,
            color = RoseAlert,
            modifier = Modifier.size(72.dp).testTag("reject_call_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.CallEnd,
                contentDescription = "Reject call",
                tint = Color.White,
                modifier = Modifier.size(32.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text("Reject", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Surface(
            onClick = onAccept,
            shape = CircleShape,
            color = EmeraldOnline,
            modifier = Modifier.size(72.dp).testTag("accept_call_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector =
                  if (call.typeEnum == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                contentDescription = "Accept call",
                tint = Color.White,
                modifier = Modifier.size(32.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text("Accept", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }
      }
    }
  }
}

@Composable
fun ActiveCallOverlay(
  call: CallSession,
  currentUserId: String,
  peerProfile: UserDirectory?,
  controller: WebRtcCallController,
  elapsedSec: Long,
  onEndCall: () -> Unit,
) {
  val isOutgoing = call.callerId == currentUserId
  val peerName = if (isOutgoing) call.calleeDisplayName else call.callerDisplayName
  val peerUsername = if (isOutgoing) call.calleeUsername else call.callerUsername
  val isVideo = call.typeEnum == CallType.VIDEO

  val isMuted by controller.isMuted.collectAsStateWithLifecycle()
  val isSpeakerOn by controller.isSpeakerOn.collectAsStateWithLifecycle()
  val isVideoEnabled by controller.isVideoEnabled.collectAsStateWithLifecycle()

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(Obsidian950, Color(0xFF190C30), Obsidian900)))
        .statusBarsPadding()
        .navigationBarsPadding(),
  ) {
    if (isVideo) {
      // Remote video surface
      AndroidView(
        factory = { ctx ->
          SurfaceViewRenderer(ctx).also { controller.attachRemoteRenderer(it) }
        },
        modifier = Modifier.fillMaxSize(),
      )

      // Subtle dark overlay while ringing
      if (call.statusEnum != CallStatus.ACCEPTED) {
        Box(
          modifier = Modifier.fillMaxSize().background(Obsidian950.copy(alpha = 0.75f)),
        )
      }

      // Local PiP camera preview
      if (isVideoEnabled) {
        Box(
          modifier =
            Modifier.align(Alignment.TopEnd)
              .padding(top = 64.dp, end = 16.dp)
              .size(width = 108.dp, height = 152.dp)
              .clip(RoundedCornerShape(18.dp))
              .border(1.5.dp, Amethyst500, RoundedCornerShape(18.dp))
        ) {
          AndroidView(
            factory = { ctx ->
              SurfaceViewRenderer(ctx).also { controller.attachLocalRenderer(it) }
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }

    Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(modifier = Modifier.height(18.dp))
        Text(
          text =
            when (call.statusEnum) {
              CallStatus.RINGING -> if (isOutgoing) "Ringing..." else "Connecting..."
              CallStatus.ACCEPTED -> TimeFormatters.formatDurationSec(elapsedSec)
              else -> "Ending..."
            },
          style = MaterialTheme.typography.labelLarge,
          color = if (call.statusEnum == CallStatus.ACCEPTED) EmeraldOnline else Amethyst300,
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (!isVideo || call.statusEnum != CallStatus.ACCEPTED) {
          AvatarView(
            displayName = peerName,
            avatarBase64 = peerProfile?.avatarBase64,
            avatarPreset = peerProfile?.avatarPreset ?: AvatarPreset.AMETHYST.name,
            size = 104.dp,
          )
          Spacer(modifier = Modifier.height(16.dp))
        }
        Text(
          text = peerName,
          style = MaterialTheme.typography.headlineMedium,
          color = Color.White,
        )
        Text(
          text = "@$peerUsername · ${if (isVideo) "WebRTC Video" else "WebRTC Voice"}",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }

      Surface(
        shape = RoundedCornerShape(28.dp),
        color = Obsidian800.copy(alpha = 0.88f),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CallControlButton(
            icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
            label = if (isMuted) "Unmute" else "Mute",
            active = isMuted,
            onClick = { controller.toggleMute() },
          )
          CallControlButton(
            icon = Icons.Rounded.VolumeUp,
            label = "Speaker",
            active = isSpeakerOn,
            onClick = { controller.toggleSpeaker() },
          )
          if (isVideo) {
            CallControlButton(
              icon = if (isVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
              label = "Camera",
              active = !isVideoEnabled,
              onClick = { controller.toggleVideo() },
            )
            CallControlButton(
              icon = Icons.Rounded.Cameraswitch,
              label = "Flip",
              active = false,
              onClick = { controller.switchCamera() },
            )
          }
          Surface(
            onClick = onEndCall,
            shape = CircleShape,
            color = RoseAlert,
            modifier = Modifier.size(56.dp).testTag("end_call_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.CallEnd,
                contentDescription = "End call",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CallControlButton(
  icon: ImageVector,
  label: String,
  active: Boolean,
  onClick: () -> Unit,
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Surface(
      onClick = onClick,
      shape = CircleShape,
      color = if (active) Amethyst500 else Obsidian700,
      modifier = Modifier.size(50.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(imageVector = icon, contentDescription = label, tint = Color.White)
      }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
  }
}
