package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.ControlSettings
import com.example.data.ControlSettingsStore
import com.example.data.GyroMode
import com.example.data.HudControlId
import com.example.engine.BattleAudioEngine
import com.example.engine.BattleSoundEffect
import com.example.engine.BattleVoiceLine
import com.example.ui.AuthScreen
import com.example.ui.ControlSettingsDialog
import com.example.ui.HudLayoutEditorOverlay
import com.example.ui.theme.FrontlineTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `app strings and firebase database resource are configured`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Frontline 1944", context.getString(R.string.app_name))
    assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    assertTrue(context.getString(R.string.default_web_client_id).isNotBlank())
  }

  @Test
  fun `control settings store persists sensitivity gyro and hud positions`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = ControlSettingsStore(context)
    val custom = ControlSettings(
      lookSensitivity = 1.85f,
      scopeSensitivity = 0.55f,
      gyroMode = GyroMode.ALWAYS_ON,
      gyroSensitivity = 2.1f,
      invertGyroY = true,
      buttonScale = 1.15f,
    ).withPosition(HudControlId.FIRE, 0.80f, 0.70f)

    store.saveSettings(custom)
    val loaded = store.settingsFlow.first()

    assertEquals(1.85f, loaded.lookSensitivity, 0.01f)
    assertEquals(0.55f, loaded.scopeSensitivity, 0.01f)
    assertEquals(GyroMode.ALWAYS_ON, loaded.gyroMode)
    assertEquals(2.1f, loaded.gyroSensitivity, 0.01f)
    assertTrue(loaded.invertGyroY)
    assertEquals(1.15f, loaded.buttonScale, 0.01f)
    assertEquals(0.80f, loaded.firePos.xFrac, 0.01f)
    assertEquals(0.70f, loaded.firePos.yFrac, 0.01f)
  }

  @Test
  fun `battle audio engine handles sfx voice mute and shutdown safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = BattleAudioEngine(context)
    engine.playSfx(BattleSoundEffect.RIFLE_SHOT, 0.8f)
    engine.speakVoice(BattleVoiceLine.ORDER_ATTACK)
    engine.isMuted = true
    engine.playSfx(BattleSoundEffect.EXPLOSION, 0.9f)
    engine.shutdown()
    // Calling after shutdown must not throw RejectedExecutionException
    engine.playSfx(BattleSoundEffect.HIT_MARKER, 0.8f)
    engine.speakVoice(BattleVoiceLine.VICTORY)
  }

  @Test
  fun `auth screen renders google sign in and guest offline play`() {
    var chosenGuestRole: com.example.data.CombatRole? = null
    composeTestRule.setContent {
      FrontlineTheme {
        AuthScreen(
          onAuthSuccess = {},
          onPlayGuestOffline = { chosenGuestRole = it }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("guest_role_tank").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("guest_offline_play_button").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(com.example.data.CombatRole.TANK, chosenGuestRole)

    // Verify BattleViewModel initializes and runs cleanly in offline guest mode (repository = null)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val offlineVm = com.example.ui.BattleViewModel(
      repository = null,
      currentUserId = "local_guest",
      args = com.example.ui.BattleLaunchArgs(
        matchId = "guest_test",
        mode = com.example.data.MatchMode.SOLO,
        team = com.example.data.TeamFaction.ALLIES,
        role = com.example.data.CombatRole.TANK,
        commandRank = com.example.data.CommandRank.FIELD_COMMANDER,
        callsign = "ضيف",
        isHost = false,
      ),
      appContext = context,
      settingsStore = ControlSettingsStore(context),
    )
    offlineVm.simulation.step(0.016f)
    assertEquals(com.example.data.CombatRole.TANK, offlineVm.simulation.playerRole)
  }

  @Test
  fun `control settings dialog and hud layout editor work cleanly`() {
    var savedFromEditor: ControlSettings? = null
    var latestSettings = ControlSettings()

    composeTestRule.setContent {
      var settings by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(ControlSettings()) }
      var showEditor by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

      FrontlineTheme {
        if (!showEditor) {
          ControlSettingsDialog(
            settings = settings,
            gyroAvailable = true,
            onSettingsChanged = {
              settings = it
              latestSettings = it
            },
            onOpenLayoutEditor = { showEditor = true },
            onDismiss = {}
          )
        } else {
          HudLayoutEditorOverlay(
            initialSettings = settings,
            onSave = {
              savedFromEditor = it
              showEditor = false
            },
            onCancel = { showEditor = false }
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("gyro_mode_always_on")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals(GyroMode.ALWAYS_ON, latestSettings.gyroMode)

    composeTestRule.onNodeWithTag("open_hud_editor_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    composeTestRule.waitForIdle()

    for (id in HudControlId.entries) {
      composeTestRule.onNodeWithTag("drag_control_${id.name.lowercase()}").assertIsDisplayed()
    }
    composeTestRule.onNodeWithTag("reset_hud_layout_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("save_hud_layout_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    assertTrue(savedFromEditor != null)
  }
}
