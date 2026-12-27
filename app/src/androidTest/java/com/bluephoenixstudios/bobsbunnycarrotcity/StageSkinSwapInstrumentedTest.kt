package com.bluephoenixstudios.bobsbunnycarrotcity

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.data.PlayerProfileState
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.StageFilamentHost
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.StagePresentedActor
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.GamePlayScreen
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses an in-memory profile and the actual StageFilamentHost, never installed save data. */
@RunWith(AndroidJUnit4::class)
class StageSkinSwapInstrumentedTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun findHost(view: View): StageFilamentHost? {
        if (view is StageFilamentHost) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) {
            findHost(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun awaitActor(description: String, accepts: (StagePresentedActor) -> Boolean): StagePresentedActor {
        val deadline = SystemClock.elapsedRealtime() + 45_000
        do {
            composeRule.mainClock.advanceTimeBy(16)
            var actual: StagePresentedActor? = null
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                actual = findHost(composeRule.activity.window.decorView)?.presentedActor()
            }
            actual?.let { if (accepts(it)) return it }
            SystemClock.sleep(100)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("No native stage actor submission for $description")
    }

    @Test fun skinSwitchesActualStageActorWithoutResettingAttempt() {
        val profile = mutableStateOf(PlayerProfileState(bobSkin = BobSkin.CLASSIC))
        val sound = CartoonSoundEngine().apply { soundEnabled = false }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaterialTheme {
                GamePlayScreen(
                    stageConfig = GameCatalog.stages.first { it.code == "W1-1" },
                    profile = profile.value,
                    soundEngine = sound,
                    onSelectBobSkin = { profile.value = profile.value.copy(bobSkin = it) },
                    onStageCompleted = { _, _, _, _ -> error("Unexpected stage completion") },
                    onExitToMenu = { error("Unexpected stage exit") }
                )
            }
        }

        val classic = awaitActor("initial Classic skin") { it.modelPath.contains("bobs_bunny_classic") }
        composeRule.onNodeWithTag("gameplay_joystick").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(width * 0.5f, 0f))
        }
        composeRule.mainClock.advanceTimeBy(350)
        composeRule.onNodeWithTag("gameplay_joystick").performTouchInput { up() }
        val moved = awaitActor("moving Classic skin") {
            it.modelPath.contains("bobs_bunny_classic") && it.frame.playerX > classic.frame.playerX + 1f
        }
        assertSame(classic.attempt, moved.attempt)

        composeRule.onNodeWithTag("gameplay_pause").performClick()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNodeWithTag("gameplay_bob_skin_switch").performScrollTo().assertIsDisplayed().performClick()
        val adventure = awaitActor("Adventure skin") { it.modelPath.contains("bobs_bunny_adventure") }
        assertSame(moved.attempt, adventure.attempt)
        assertTrue(adventure.frame.stageTimeSeconds >= moved.frame.stageTimeSeconds)
        assertTrue(adventure.frame.playerX >= moved.frame.playerX - 1f)

        composeRule.onNodeWithTag("gameplay_bob_skin_switch").performScrollTo().performClick()
        val restored = awaitActor("restored Classic skin") { it.modelPath.contains("bobs_bunny_classic") }
        assertSame(adventure.attempt, restored.attempt)
        assertTrue(restored.frame.stageTimeSeconds >= adventure.frame.stageTimeSeconds)
        assertTrue(restored.frame.playerX >= adventure.frame.playerX - 1f)
        composeRule.onNodeWithText("Keep Hopping").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(200)
        val resumed = awaitActor("resumed stage") {
            it.modelPath.contains("bobs_bunny_classic") && it.frame.stageTimeSeconds > restored.frame.stageTimeSeconds
        }
        assertSame(restored.attempt, resumed.attempt)
        composeRule.onNodeWithTag("gameplay_pause").performClick()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.mainClock.autoAdvance = true
    }
}
