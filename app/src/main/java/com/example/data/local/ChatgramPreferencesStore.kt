package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.chatgramDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "chatgram_user_prefs")

data class UserLocalPreferences(
  val loaded: Boolean = false,
  val appLockEnabled: Boolean = false,
  val deletedForMeIds: Set<String> = emptySet(),
  val deletedCallIdsForMe: Set<String> = emptySet(),
  val chatClearedAtMs: Map<String, Long> = emptyMap(),
  val deletedChatHiddenAtMs: Map<String, Long> = emptyMap(),
  val defaultWallpaperSpec: String = DEFAULT_WALLPAPER_SPEC,
  val chatWallpaperSpecs: Map<String, String> = emptyMap(),
  val wallpaperDimPercent: Int = 38,
) {
  fun effectiveWallpaperFor(conversationId: String): String =
    chatWallpaperSpecs[conversationId] ?: defaultWallpaperSpec

  companion object {
    const val DEFAULT_WALLPAPER_SPEC = "PRESET:OBSIDIAN_DEFAULT"
  }
}

class ChatgramPreferencesStore(private val context: Context) {
  private val appContext = context.applicationContext

  fun observeUserPreferences(uid: String): Flow<UserLocalPreferences> {
    val lockKey = booleanPreferencesKey("app_lock_enabled_$uid")
    val deletedIdsKey = stringSetPreferencesKey("deleted_for_me_ids_$uid")
    val deletedCallIdsKey = stringSetPreferencesKey("deleted_call_ids_$uid")
    val clearedSetKey = stringSetPreferencesKey("chat_cleared_at_$uid")
    val hiddenChatSetKey = stringSetPreferencesKey("deleted_chats_at_$uid")
    val defaultWallKey = stringPreferencesKey("default_wallpaper_$uid")
    val chatWallsKey = stringSetPreferencesKey("chat_wallpapers_$uid")
    val dimKey = intPreferencesKey("wallpaper_dim_$uid")

    return appContext.chatgramDataStore.data.map { prefs ->
      UserLocalPreferences(
        loaded = true,
        appLockEnabled = prefs[lockKey] ?: false,
        deletedForMeIds = prefs[deletedIdsKey] ?: emptySet(),
        deletedCallIdsForMe = prefs[deletedCallIdsKey] ?: emptySet(),
        chatClearedAtMs = decodeLongMap(prefs[clearedSetKey]),
        deletedChatHiddenAtMs = decodeLongMap(prefs[hiddenChatSetKey]),
        defaultWallpaperSpec = prefs[defaultWallKey] ?: UserLocalPreferences.DEFAULT_WALLPAPER_SPEC,
        chatWallpaperSpecs = decodeStringMap(prefs[chatWallsKey]),
        wallpaperDimPercent = (prefs[dimKey] ?: 38).coerceIn(0, 75),
      )
    }
  }

  suspend fun setAppLockEnabled(uid: String, enabled: Boolean) {
    val key = booleanPreferencesKey("app_lock_enabled_$uid")
    appContext.chatgramDataStore.edit { it[key] = enabled }
  }

  suspend fun hideMessageForMe(uid: String, messageId: String) {
    if (messageId.isBlank()) return
    val key = stringSetPreferencesKey("deleted_for_me_ids_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      val current = prefs[key] ?: emptySet()
      prefs[key] = (current + messageId).toList().takeLast(2000).toSet()
    }
  }

  suspend fun clearChatForMe(uid: String, conversationId: String, timestampMs: Long) {
    if (conversationId.isBlank()) return
    val clearedKey = stringSetPreferencesKey("chat_cleared_at_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      val map = decodeLongMap(prefs[clearedKey]).toMutableMap()
      map[conversationId] = timestampMs
      prefs[clearedKey] = encodeLongMap(map)
    }
  }

  suspend fun deleteChatForMe(uid: String, conversationId: String, timestampMs: Long) {
    if (conversationId.isBlank()) return
    val clearedKey = stringSetPreferencesKey("chat_cleared_at_$uid")
    val hiddenKey = stringSetPreferencesKey("deleted_chats_at_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      val clearedMap = decodeLongMap(prefs[clearedKey]).toMutableMap()
      clearedMap[conversationId] = timestampMs
      prefs[clearedKey] = encodeLongMap(clearedMap)

      val hiddenMap = decodeLongMap(prefs[hiddenKey]).toMutableMap()
      hiddenMap[conversationId] = timestampMs
      prefs[hiddenKey] = encodeLongMap(hiddenMap)
    }
  }

  suspend fun hideCallForMe(uid: String, callId: String) {
    if (callId.isBlank()) return
    hideCallsForMe(uid, listOf(callId))
  }

  suspend fun hideCallsForMe(uid: String, callIds: List<String>) {
    val valid = callIds.filter { it.isNotBlank() }
    if (valid.isEmpty()) return
    val key = stringSetPreferencesKey("deleted_call_ids_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      val current = prefs[key] ?: emptySet()
      prefs[key] = (current + valid).toList().takeLast(2000).toSet()
    }
  }

  suspend fun deleteAllChatsForMe(uid: String, conversationIds: List<String>, timestampMs: Long) {
    val valid = conversationIds.filter { it.isNotBlank() }
    if (valid.isEmpty()) return
    val clearedKey = stringSetPreferencesKey("chat_cleared_at_$uid")
    val hiddenKey = stringSetPreferencesKey("deleted_chats_at_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      val clearedMap = decodeLongMap(prefs[clearedKey]).toMutableMap()
      val hiddenMap = decodeLongMap(prefs[hiddenKey]).toMutableMap()
      valid.forEach { id ->
        clearedMap[id] = timestampMs
        hiddenMap[id] = timestampMs
      }
      prefs[clearedKey] = encodeLongMap(clearedMap)
      prefs[hiddenKey] = encodeLongMap(hiddenMap)
    }
  }

  suspend fun unhideConversation(uid: String, conversationId: String) {
    if (conversationId.isBlank()) return
    val hiddenKey = stringSetPreferencesKey("deleted_chats_at_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      val hiddenMap = decodeLongMap(prefs[hiddenKey]).toMutableMap()
      if (hiddenMap.remove(conversationId) != null) {
        prefs[hiddenKey] = encodeLongMap(hiddenMap)
      }
    }
  }

  suspend fun setDefaultWallpaper(uid: String, spec: String, dimPercent: Int) {
    val defaultWallKey = stringPreferencesKey("default_wallpaper_$uid")
    val dimKey = intPreferencesKey("wallpaper_dim_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      prefs[defaultWallKey] = spec
      prefs[dimKey] = dimPercent.coerceIn(0, 75)
    }
  }

  suspend fun setConversationWallpaper(
    uid: String,
    conversationId: String,
    spec: String?,
    dimPercent: Int,
  ) {
    val chatWallsKey = stringSetPreferencesKey("chat_wallpapers_$uid")
    val dimKey = intPreferencesKey("wallpaper_dim_$uid")
    appContext.chatgramDataStore.edit { prefs ->
      val map = decodeStringMap(prefs[chatWallsKey]).toMutableMap()
      if (spec.isNullOrBlank()) {
        map.remove(conversationId)
      } else {
        map[conversationId] = spec
      }
      prefs[chatWallsKey] = encodeStringMap(map)
      prefs[dimKey] = dimPercent.coerceIn(0, 75)
    }
  }

  suspend fun saveCustomWallpaperFromUri(uri: Uri, targetName: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val bytes =
          appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Could not open selected wallpaper image")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val maxDim = 1280
        var sample = 1
        while ((bounds.outWidth / sample) > maxDim * 2 || (bounds.outHeight / sample) > maxDim * 2) {
          sample *= 2
        }
        val decoded =
          BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
          ) ?: error("Unsupported image format")

        val ratio = decoded.width.toFloat() / decoded.height.toFloat().coerceAtLeast(1f)
        val (w, h) =
          if (decoded.width <= maxDim && decoded.height <= maxDim) {
            decoded.width to decoded.height
          } else if (ratio >= 1f) {
            maxDim to (maxDim / ratio).toInt().coerceAtLeast(1)
          } else {
            (maxDim * ratio).toInt().coerceAtLeast(1) to maxDim
          }
        val scaled =
          if (w == decoded.width && h == decoded.height) decoded
          else Bitmap.createScaledBitmap(decoded, w, h, true)

        val dir = File(appContext.filesDir, "wallpapers").apply { mkdirs() }
        val safeName = targetName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val fileName = "${safeName}_${System.currentTimeMillis()}.jpg"
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { fos ->
          scaled.compress(Bitmap.CompressFormat.JPEG, 86, fos)
        }
        if (scaled !== decoded) decoded.recycle()
        scaled.recycle()
        "FILE:$fileName"
      }
    }

  private fun decodeLongMap(entries: Set<String>?): Map<String, Long> =
    entries
      ?.mapNotNull { entry ->
        val idx = entry.lastIndexOf('|')
        if (idx <= 0) null
        else {
          val k = entry.substring(0, idx)
          val v = entry.substring(idx + 1).toLongOrNull() ?: return@mapNotNull null
          k to v
        }
      }
      ?.toMap() ?: emptyMap()

  private fun encodeLongMap(map: Map<String, Long>): Set<String> =
    map.entries.map { "${it.key}|${it.value}" }.toSet()

  private fun decodeStringMap(entries: Set<String>?): Map<String, String> =
    entries
      ?.mapNotNull { entry ->
        val idx = entry.indexOf('|')
        if (idx <= 0) null
        else entry.substring(0, idx) to entry.substring(idx + 1)
      }
      ?.toMap() ?: emptyMap()

  private fun encodeStringMap(map: Map<String, String>): Set<String> =
    map.entries.map { "${it.key}|${it.value}" }.toSet()
}
