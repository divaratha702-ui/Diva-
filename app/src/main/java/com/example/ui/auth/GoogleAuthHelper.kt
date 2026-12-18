package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

import android.os.SystemClock
import androidx.credentials.exceptions.GetCredentialException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin

tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
): Job? {
  try {
    if (Firebase.auth.currentUser != null) {
      onAuthSuccess()
      return null
    }
  } catch (_: Throwable) {
    onUnauthenticated()
    return null
  }
  val activity =
    context.findActivity() ?: run {
      onUnauthenticated()
      return null
    }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Throwable) {
      onUnauthenticated()
      return null
    }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  return scope.launch {
    try {
      val response = withTimeoutOrNull(2500L) { credentialManager.getCredential(activity, request) }
      val cred = response?.credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (_: NoCredentialException) {
      onUnauthenticated()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Throwable) {
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
  priorAutoSignInJob: Job? = null,
) {
  val activity =
    context.findActivity() ?: run {
      onAuthError("Unable to launch Google Sign-In without an Activity context")
      return
    }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
      return
    }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val primaryRequest = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

  scope.launch {
    runCatching { priorAutoSignInJob?.cancelAndJoin() }
    val startMs = SystemClock.elapsedRealtime()
    try {
      val cred =
        try {
          credentialManager.getCredential(activity, primaryRequest).credential
        } catch (primaryError: GetCredentialException) {
          val elapsedMs = SystemClock.elapsedRealtime() - startMs
          val shouldTryGoogleIdFallback =
            primaryError !is GetCredentialCancellationException || elapsedMs < 700L
          if (!shouldTryGoogleIdFallback) throw primaryError

          Log.w(
            "Auth",
            "Primary GetSignInWithGoogleOption failed (${primaryError.type}: ${primaryError.errorMessage}); trying GetGoogleIdOption fallback",
          )
          val fallbackOption =
            GetGoogleIdOption.Builder()
              .setFilterByAuthorizedAccounts(false)
              .setServerClientId(clientId)
              .setAutoSelectEnabled(false)
              .build()
          val fallbackRequest =
            GetCredentialRequest.Builder().addCredentialOption(fallbackOption).build()
          credentialManager.getCredential(activity, fallbackRequest).credential
        }

      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("Unexpected credential type")
      }
    } catch (e: GetCredentialCancellationException) {
      val elapsedMs = SystemClock.elapsedRealtime() - startMs
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      if (elapsedMs < 700L) {
        val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: "aborted by Play Services"
        onAuthError(
          "Google Sign-In popup could not open ($detail). Ensure a Google account and screen lock (PIN/Pattern) are enabled and Google Play Services is updated."
        )
      } else {
        onAuthCancelled()
      }
    } catch (e: NoCredentialException) {
      Log.w("Auth", "No Google credentials available: ${e.message}", e)
      onAuthError(
        "No Google account found on this device. Add a Google account in Settings and try again."
      )
    } catch (e: GetCredentialException) {
      Log.e("Auth", "Google Credential Manager error (${e.type}): ${e.errorMessage}", e)
      val detail =
        e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
          ?: e.localizedMessage
          ?: e.type
      onAuthError("Google Sign-In unavailable: $detail")
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Sign in failed")
    }
  }
}

fun signOut(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onBeforeSignOut: suspend () -> Unit = {},
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      runCatching { onBeforeSignOut() }
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}
