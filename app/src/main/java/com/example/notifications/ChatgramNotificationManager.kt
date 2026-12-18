package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ChatgramNotificationManager(context: Context) {
  private val appContext = context.applicationContext
  private val notificationManager = NotificationManagerCompat.from(appContext)

  init {
    ensureChannels()
  }

  fun ensureChannels() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val systemManager =
      appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

    val messageSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    val messageAudioAttr =
      AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    val msgChannel =
      NotificationChannel(
          CHANNEL_MESSAGES,
          "Private Messages",
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply {
          description = "Notifications for new 1-to-1 private messages"
          enableVibration(true)
          enableLights(true)
          setShowBadge(true)
          setSound(messageSound, messageAudioAttr)
        }

    val callSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    val callAudioAttr =
      AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    val callChannel =
      NotificationChannel(
          CHANNEL_CALLS,
          "Incoming Calls",
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply {
          description = "Alerts for incoming voice and video calls"
          enableVibration(true)
          enableLights(true)
          setSound(callSound, callAudioAttr)
        }

    systemManager.createNotificationChannel(msgChannel)
    systemManager.createNotificationChannel(callChannel)
  }

  fun hasNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun notifyNewMessage(
    conversationId: String,
    senderUid: String,
    senderDisplayName: String,
    senderUsername: String,
    previewText: String,
    hideSensitiveContent: Boolean = false,
  ) {
    if (!hasNotificationPermission()) return

    val openIntent =
      Intent(appContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_PEER_UID, senderUid)
      }

    val pendingIntent =
      PendingIntent.getActivity(
        appContext,
        conversationId.hashCode(),
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val title =
      if (hideSensitiveContent) {
        "Chatgram"
      } else {
        senderDisplayName.ifBlank { "@${senderUsername.ifBlank { "Member" }}" }
      }

    val body =
      if (hideSensitiveContent) {
        "New private message received"
      } else {
        previewText.ifBlank { "Sent you a private message" }
      }

    val publicNotification =
      NotificationCompat.Builder(appContext, CHANNEL_MESSAGES)
        .setSmallIcon(R.drawable.ic_stat_chatgram)
        .setColor(AMETHYST_ACCENT)
        .setContentTitle("Chatgram")
        .setContentText("New private message")
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .build()

    val builder =
      NotificationCompat.Builder(appContext, CHANNEL_MESSAGES)
        .setSmallIcon(R.drawable.ic_stat_chatgram)
        .setColor(AMETHYST_ACCENT)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setDefaults(NotificationCompat.DEFAULT_ALL)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(publicNotification)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)

    try {
      notificationManager.notify(NOTIFICATION_MESSAGE_BASE + (conversationId.hashCode() and 0x0FFF), builder.build())
    } catch (_: SecurityException) {
    }
  }

  fun cancelMessageNotification(conversationId: String) {
    notificationManager.cancel(NOTIFICATION_MESSAGE_BASE + (conversationId.hashCode() and 0x0FFF))
  }

  fun notifyIncomingCall(
    callId: String,
    callerDisplayName: String,
    callerUsername: String,
    isVideo: Boolean,
  ) {
    if (!hasNotificationPermission()) return

    val openIntent =
      Intent(appContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }

    val pendingIntent =
      PendingIntent.getActivity(
        appContext,
        callId.hashCode(),
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val callLabel = if (isVideo) "Incoming video call" else "Incoming voice call"
    val callerLabel = callerDisplayName.ifBlank { "@${callerUsername.ifBlank { "Member" }}" }

    val builder =
      NotificationCompat.Builder(appContext, CHANNEL_CALLS)
        .setSmallIcon(R.drawable.ic_stat_chatgram)
        .setColor(AMETHYST_ACCENT)
        .setContentTitle(callerLabel)
        .setContentText(callLabel)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setDefaults(NotificationCompat.DEFAULT_ALL)
        .setAutoCancel(true)
        .setOngoing(true)
        .setContentIntent(pendingIntent)

    try {
      notificationManager.notify(NOTIFICATION_CALL_BASE + (callId.hashCode() and 0x0FFF), builder.build())
    } catch (_: SecurityException) {
    }
  }

  fun cancelCallNotification(callId: String) {
    notificationManager.cancel(NOTIFICATION_CALL_BASE + (callId.hashCode() and 0x0FFF))
  }

  companion object {
    const val CHANNEL_MESSAGES = "chatgram_messages"
    const val CHANNEL_CALLS = "chatgram_calls"
    const val EXTRA_PEER_UID = "extra_open_peer_uid"
    private const val NOTIFICATION_MESSAGE_BASE = 2000
    private const val NOTIFICATION_CALL_BASE = 5000
    private const val AMETHYST_ACCENT = 0xFF9333EA.toInt()
  }
}
