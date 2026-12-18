package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

object MediaUtils {
  private val bitmapCache = object : LruCache<Int, Bitmap>(48) {}

  suspend fun encodeImageUriToBase64(
    context: Context,
    uri: Uri,
    maxDimension: Int = 720,
    maxBase64Chars: Int = 240_000,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rawBytes =
          context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Could not read selected image")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        var sampleSize = 1
        while (
          (bounds.outWidth / sampleSize) > maxDimension * 2 ||
            (bounds.outHeight / sampleSize) > maxDimension * 2
        ) {
          sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded =
          BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: error("Unsupported image format")
        val scaled = scaleBitmap(decoded, maxDimension)
        if (scaled !== decoded) decoded.recycle()

        var quality = 78
        var encoded: String
        do {
          val out = ByteArrayOutputStream()
          scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
          encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
          quality -= 12
        } while (encoded.length > maxBase64Chars && quality >= 24)
        scaled.recycle()
        if (encoded.length > maxBase64Chars) {
          error("Image is too large even after compression")
        }
        encoded
      }
    }

  private fun scaleBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= maxDimension && height <= maxDimension) return bitmap
    val ratio = width.toFloat() / height.toFloat()
    val targetWidth: Int
    val targetHeight: Int
    if (ratio >= 1f) {
      targetWidth = maxDimension
      targetHeight = (maxDimension / ratio).toInt().coerceAtLeast(1)
    } else {
      targetHeight = maxDimension
      targetWidth = (maxDimension * ratio).toInt().coerceAtLeast(1)
    }
    return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
  }

  fun decodeBase64ToBitmap(base64: String?): Bitmap? {
    if (base64.isNullOrBlank()) return null
    val key = base64.hashCode()
    bitmapCache.get(key)?.let { return it }
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also {
          bitmapCache.put(key, it)
        }
      }
      .getOrNull()
  }
}

class VoiceRecorderHelper(private val context: Context) {
  private var recorder: MediaRecorder? = null
  private var outputFile: File? = null
  private var startTimeMs: Long = 0L
  private val amplitudes = mutableListOf<Long>()

  fun start(): Result<Unit> = runCatching {
    stopAndDiscard()
    val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
    val mr =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
      } else {
        @Suppress("DEPRECATION") MediaRecorder()
      }
    mr.setAudioSource(MediaRecorder.AudioSource.MIC)
    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
    mr.setAudioEncodingBitRate(24_000)
    mr.setAudioSamplingRate(16_000)
    mr.setAudioChannels(1)
    mr.setMaxDuration(45_000)
    mr.setOutputFile(file.absolutePath)
    mr.prepare()
    mr.start()
    recorder = mr
    outputFile = file
    startTimeMs = System.currentTimeMillis()
    amplitudes.clear()
  }

  fun sampleAmplitude(): Long {
    val amp =
      runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0).coerceIn(0, 32767)
    val normalized = ((amp / 32767f) * 100f).toLong().coerceIn(8L, 100L)
    if (amplitudes.size < 32) {
      amplitudes.add(normalized)
    } else {
      amplitudes.removeAt(0)
      amplitudes.add(normalized)
    }
    return normalized
  }

  fun currentDurationMs(): Long =
    if (startTimeMs == 0L) 0L else (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)

  suspend fun stopAndEncode(): Result<VoiceRecordingResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        val mr = recorder ?: error("No active recording")
        val file = outputFile ?: error("Missing audio file")
        val duration = currentDurationMs().coerceAtLeast(400L)
        runCatching { mr.stop() }
        runCatching { mr.release() }
        recorder = null
        startTimeMs = 0L

        val bytes = file.readBytes()
        file.delete()
        outputFile = null
        if (bytes.isEmpty()) error("Recorded voice note was empty")
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        if (b64.length > 340_000) error("Voice message exceeds maximum length")
        val bars =
          if (amplitudes.isEmpty()) List(20) { 35L }
          else amplitudes.takeLast(24).ifEmpty { listOf(30L) }
        VoiceRecordingResult(base64 = b64, durationMs = duration, waveform = bars)
      }
    }

  fun stopAndDiscard() {
    runCatching { recorder?.stop() }
    runCatching { recorder?.release() }
    recorder = null
    outputFile?.delete()
    outputFile = null
    startTimeMs = 0L
    amplitudes.clear()
  }
}

data class VoiceRecordingResult(
  val base64: String,
  val durationMs: Long,
  val waveform: List<Long>,
)

class VoicePlayerManager(private val context: Context) {
  private var player: MediaPlayer? = null
  private var tempFile: File? = null

  private val _playingMessageId = MutableStateFlow<String?>(null)
  val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

  private val _progress = MutableStateFlow(0f)
  val progress: StateFlow<Float> = _progress.asStateFlow()

  suspend fun togglePlay(messageId: String, base64: String) {
    if (_playingMessageId.value == messageId) {
      stop()
      return
    }
    stop()
    withContext(Dispatchers.IO) {
      runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        val file = File(context.cacheDir, "play_$messageId.m4a")
        file.writeBytes(bytes)
        tempFile = file
        val mp = MediaPlayer()
        mp.setDataSource(file.absolutePath)
        mp.prepare()
        mp.setOnCompletionListener {
          stop()
        }
        mp.start()
        player = mp
        _playingMessageId.value = messageId
        _progress.value = 0f
      }.onFailure {
        stop()
      }
    }
  }

  fun refreshProgress() {
    val mp = player ?: return
    runCatching {
      if (mp.isPlaying && mp.duration > 0) {
        _progress.value = (mp.currentPosition.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
      }
    }
  }

  fun stop() {
    runCatching { player?.stop() }
    runCatching { player?.release() }
    player = null
    tempFile?.delete()
    tempFile = null
    _playingMessageId.value = null
    _progress.value = 0f
  }
}
