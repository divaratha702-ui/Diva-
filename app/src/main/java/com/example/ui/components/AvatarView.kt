package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.media.MediaUtils
import com.example.ui.theme.Amethyst300
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.Amethyst700
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian950

enum class AvatarPreset(val label: String, val startColor: Color, val endColor: Color) {
  AMETHYST("Amethyst", Color(0xFF9D4EDD), Color(0xFF4A148C)),
  COSMIC("Cosmic", Color(0xFF7C3AED), Color(0xFF31105E)),
  ORCHID("Orchid", Color(0xFFC026D3), Color(0xFF581C87)),
  INDIGO("Indigo", Color(0xFF6366F1), Color(0xFF312E81)),
  NOCTURNE("Nocturne", Color(0xFFA855F7), Color(0xFF1E1B4B)),
  VELVET("Velvet", Color(0xFFDB2777), Color(0xFF4C0519));

  companion object {
    fun fromKey(key: String?): AvatarPreset =
      entries.firstOrNull { it.name == key } ?: AMETHYST
  }
}

@Composable
fun AvatarView(
  displayName: String,
  avatarBase64: String?,
  avatarPreset: String,
  size: Dp = 48.dp,
  showPresence: Boolean = false,
  isOnline: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val bitmap = remember(avatarBase64) { MediaUtils.decodeBase64ToBitmap(avatarBase64) }
  val preset = remember(avatarPreset) { AvatarPreset.fromKey(avatarPreset) }
  val initials =
    remember(displayName) {
      displayName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "C" }
    }

  Box(modifier = modifier.size(size)) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .clip(CircleShape)
          .background(
            Brush.linearGradient(
              colors = listOf(preset.startColor, preset.endColor),
            )
          )
          .border(1.5.dp, Amethyst300.copy(alpha = 0.35f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      if (bitmap != null) {
        Image(
          bitmap = bitmap.asImageBitmap(),
          contentDescription = "$displayName profile picture",
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
      } else {
        Text(
          text = initials,
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.Bold,
              fontSize = (size.value * 0.38f).sp,
            ),
          color = Color.White,
        )
      }
    }

    if (showPresence) {
      val dotSize = (size * 0.27f).coerceIn(10.dp, 16.dp)
      Box(
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .offset(x = (-1).dp, y = (-1).dp)
            .size(dotSize)
            .clip(CircleShape)
            .background(if (isOnline) EmeraldOnline else Obsidian700)
            .border(2.dp, Obsidian950, CircleShape)
      )
    }
  }
}
