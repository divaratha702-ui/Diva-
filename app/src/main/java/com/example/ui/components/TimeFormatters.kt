package com.example.ui.components

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatters {
  private val msgTimeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
  private val inboxDateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
  private val lastSeenFullFormat = SimpleDateFormat("MMM d, yyyy 'at' h:mm:ss a", Locale.getDefault())
  private val callDateTimeFormat = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())

  fun formatMessageTime(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return ""
    return msgTimeFormat.format(date)
  }

  fun formatInboxTime(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return ""
    val now = System.currentTimeMillis()
    val diff = now - date.time
    return if (diff < 24 * 60 * 60 * 1000L) {
      msgTimeFormat.format(date)
    } else {
      inboxDateFormat.format(date)
    }
  }

  fun formatLastSeen(online: Boolean, lastSeenAt: Timestamp?): String {
    if (online) return "Online"
    val date = lastSeenAt?.toDate() ?: return "Offline"
    return "Last seen ${lastSeenFullFormat.format(date)}"
  }

  fun formatCallTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: Date()
    return callDateTimeFormat.format(date)
  }

  fun formatDurationSec(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
  }

  fun formatDurationMs(ms: Long): String {
    val totalSecs = (ms / 1000L).coerceAtLeast(0L)
    return formatDurationSec(totalSecs)
  }
}
