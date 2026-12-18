package com.example.data.crypto

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

object PasswordHasher {
  private val secureRandom = SecureRandom()

  fun generateSalt(): String {
    val bytes = ByteArray(16)
    secureRandom.nextBytes(bytes)
    return Base64.encodeToString(bytes, Base64.NO_WRAP)
  }

  fun hashPassword(password: String, salt: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    var current = "$salt:$password".toByteArray(Charsets.UTF_8)
    // Key stretching with 2,500 SHA-256 rounds
    repeat(2500) {
      digest.reset()
      current = digest.digest(current)
    }
    return current.joinToString("") { "%02x".format(it) }
  }

  fun verify(password: String, salt: String, expectedHash: String): Boolean {
    val actual = hashPassword(password, salt)
    return MessageDigest.isEqual(
      actual.toByteArray(Charsets.UTF_8),
      expectedHash.toByteArray(Charsets.UTF_8),
    )
  }
}
