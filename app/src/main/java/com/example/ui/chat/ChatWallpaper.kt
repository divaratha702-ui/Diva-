package com.example.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserLocalPreferences
import com.example.ui.theme.Amethyst300
import com.example.ui.theme.Amethyst400
import com.example.ui.theme.Amethyst500
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class WallpaperPreset(
  val label: String,
  val colors: List<Color>,
) {
  OBSIDIAN_DEFAULT(
    label = "Obsidian",
    colors = listOf(Obsidian950, Obsidian900, Obsidian950),
  ),
  AMETHYST_NEBULA(
    label = "Amethyst",
    colors = listOf(Color(0xFF140826), Color(0xFF2B1055), Color(0xFF0E0818)),
  ),
  MIDNIGHT_OCEAN(
    label = "Ocean",
    colors = listOf(Color(0xFF071324), Color(0xFF0E3056), Color(0xFF06101D)),
  ),
  EMERALD_FOREST(
    label = "Emerald",
    colors = listOf(Color(0xFF061B16), Color(0xFF0D3B30), Color(0xFF05120E)),
  ),
  CRIMSON_VELVET(
    label = "Velvet",
    colors = listOf(Color(0xFF230815), Color(0xFF47102B), Color(0xFF14050C)),
  ),
  ROYAL_DUSK(
    label = "Aurora",
    colors = listOf(Color(0xFF1B1408), Color(0xFF36240D), Color(0xFF100C06)),
  );

  val spec: String get() = "PRESET:$name"

  companion object {
    fun fromSpec(spec: String): WallpaperPreset {
      val key = spec.removePrefix("PRESET:")
      return entries.firstOrNull { it.name == key } ?: OBSIDIAN_DEFAULT
    }
  }
}

@Composable
fun ChatWallpaperBackground(
  wallpaperSpec: String,
  dimPercent: Int,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  if (wallpaperSpec.startsWith("FILE:")) {
    val fileName = wallpaperSpec.removePrefix("FILE:")
    val bitmap by
      produceState<Bitmap?>(initialValue = null, key1 = fileName) {
        value =
          withContext(Dispatchers.IO) {
            runCatching {
              val file = File(File(context.filesDir, "wallpapers"), fileName)
              if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            }.getOrNull()
          }
      }
    val bmp = bitmap
    if (bmp != null) {
      Box(modifier = modifier) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = (dimPercent.coerceIn(0, 75) / 100f)))
        )
      }
      return
    }
  }

  val preset = WallpaperPreset.fromSpec(wallpaperSpec)
  Box(
    modifier = modifier.background(Brush.verticalGradient(preset.colors))
  )
}

@Composable
fun ChatWallpaperPickerDialog(
  title: String,
  currentSpec: String,
  currentDimPercent: Int,
  allowPerChat: Boolean,
  onSaveCustomImage: suspend (Uri) -> Result<String>,
  onApplyForThisChat: ((String, Int) -> Unit)? = null,
  onApplyForAllChats: (String, Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var selectedSpec by remember(currentSpec) { mutableStateOf(currentSpec) }
  var dimPercent by remember(currentDimPercent) { mutableIntStateOf(currentDimPercent) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  val pickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri ->
        if (uri != null) {
          errorMsg = null
          scope.launch {
            onSaveCustomImage(uri)
              .onSuccess { spec -> selectedSpec = spec }
              .onFailure { err -> errorMsg = err.localizedMessage ?: "Failed to load image" }
          }
        }
      },
    )

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Obsidian850,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(110.dp)
              .clip(RoundedCornerShape(16.dp))
              .border(1.dp, ObsidianOutline, RoundedCornerShape(16.dp)),
        ) {
          ChatWallpaperBackground(
            wallpaperSpec = selectedSpec,
            dimPercent = dimPercent,
            modifier = Modifier.fillMaxSize(),
          )
          Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                  .background(Color(0xFF1F1D2B))
                  .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Text("Hey! How does this wallpaper look?", style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
            Box(
              modifier =
                Modifier.align(Alignment.End)
                  .clip(RoundedCornerShape(12.dp))
                  .background(Amethyst500)
                  .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Text("Looks awesome!", style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
          }
        }

        Text("Theme Presets", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          items(WallpaperPreset.entries) { preset ->
            val selected = selectedSpec == preset.spec
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Box(
                modifier =
                  Modifier.size(48.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(preset.colors))
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) Amethyst300 else ObsidianOutline,
                      shape = CircleShape,
                    )
                    .clickable { selectedSpec = preset.spec },
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(Icons.Rounded.Check, contentDescription = preset.label, tint = Color.White, modifier = Modifier.size(20.dp))
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = preset.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) Amethyst300 else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        OutlinedButton(
          onClick = {
            pickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Amethyst400.copy(alpha = 0.7f)),
          modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("pick_gallery_wallpaper_button"),
        ) {
          Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = Amethyst300, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Choose Custom Photo", color = MaterialTheme.colorScheme.onSurface)
        }

        if (selectedSpec.startsWith("FILE:")) {
          Column {
            Text(
              text = "Photo Dimness: $dimPercent%",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
            Slider(
              value = dimPercent.toFloat(),
              onValueChange = { dimPercent = it.roundToInt().coerceIn(0, 75) },
              valueRange = 0f..75f,
              colors = SliderDefaults.colors(thumbColor = Amethyst400, activeTrackColor = Amethyst500),
            )
          }
        }

        if (errorMsg != null) {
          Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        TextButton(
          onClick = {
            selectedSpec = UserLocalPreferences.DEFAULT_WALLPAPER_SPEC
            dimPercent = 38
          },
          modifier = Modifier.align(Alignment.End),
        ) {
          Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextSecondary)
          Spacer(modifier = Modifier.width(4.dp))
          Text("Reset Default", color = TextSecondary)
        }
      }
    },
    confirmButton = {
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (allowPerChat && onApplyForThisChat != null) {
          Button(
            onClick = { onApplyForThisChat(selectedSpec, dimPercent) },
            colors = ButtonDefaults.buttonColors(containerColor = Amethyst500),
            modifier = Modifier.testTag("apply_wallpaper_this_chat_button"),
          ) {
            Text("Set for This Chat")
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          if (allowPerChat && onApplyForThisChat != null) {
            OutlinedButton(
              onClick = { onApplyForAllChats(selectedSpec, dimPercent) },
              border = BorderStroke(1.dp, ObsidianOutline),
              modifier = Modifier.testTag("apply_wallpaper_all_chats_button"),
            ) {
              Text("All Chats", color = MaterialTheme.colorScheme.onSurface)
            }
          } else {
            Button(
              onClick = { onApplyForAllChats(selectedSpec, dimPercent) },
              colors = ButtonDefaults.buttonColors(containerColor = Amethyst500),
              modifier = Modifier.testTag("apply_wallpaper_all_chats_button"),
            ) {
              Text("Apply Wallpaper")
            }
          }
        }
      }
    },
  )
}
