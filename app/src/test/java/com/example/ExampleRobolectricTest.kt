package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.PasswordHasher
import com.example.data.firestore.ChatRepository
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context)
    }
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Chatgram", appName)
  }

  @Test
  fun `password hasher verifies matching and rejects wrong password`() {
    val salt = PasswordHasher.generateSalt()
    val hash = PasswordHasher.hashPassword("SecretPass#1", salt)
    assertTrue(PasswordHasher.verify("SecretPass#1", salt, hash))
    assertFalse(PasswordHasher.verify("WrongPass", salt, hash))
  }

  @Test
  fun `conversation id is deterministic regardless of participant order`() {
    val id1 = ChatRepository.deterministicConversationId("uid_alpha", "uid_beta")
    val id2 = ChatRepository.deterministicConversationId("uid_beta", "uid_alpha")
    assertEquals(id1, id2)
    assertEquals("uid_alpha_uid_beta", id1)
  }

  @Test
  fun `main activity displays chatgram auth screen`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Chatgram").assertIsDisplayed()
    composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
  }
}

