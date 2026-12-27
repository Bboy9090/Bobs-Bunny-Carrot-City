package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.ActionAccentOverlay
import com.bluephoenixstudios.bobsbunnycarrotcity.data.PlayerProfileState
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CartoonStageEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.FixedStepGameClock
import com.bluephoenixstudios.bobsbunnycarrotcity.game.hasHeldBinding
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.Cartoon3DDioramaView
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.StageFilamentView
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageHeroModelPath
import com.bluephoenixstudios.bobsbunnycarrotcity.model.resolveBobLod
import androidx.compose.ui.platform.LocalContext
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.DioramaFrameBridge
import com.bluephoenixstudios.bobsbunnycarrotcity.model.StageConfig
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game.CartoonStageCanvas
import kotlinx.coroutines.delay

@Composable
fun GamePlayScreen(
    stageConfig: StageConfig,
    profile: PlayerProfileState,
    soundEngine: CartoonSoundEngine,
    onSelectBobSkin: (BobSkin) -> Unit,
    onStageCompleted: (carrotsEarned: Int, shardsEarned: Int, starsEarned: Int, clearTimeSeconds: Float) -> Unit,
    onExitToMenu: () -> Unit
) {
    // One-shot entry receipt: distinguish an uncommitted composition from a
    // failed navigation or a GL surface that never mounted on slow emulators.
    remember(stageConfig.code) {
        Log.i("BobsBunnyDiorama", "GamePlayScreen entry: " + stageConfig.code)
        true
    }
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val activeHero = profile.selectedHero
    val activeMutator = profile.activeMutator
    val stageContext = LocalContext.current
    val bobStagePath = remember(profile.bobSkin, profile.bobGraphicsQuality,stageContext) {
        val am=stageContext.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val info=android.app.ActivityManager.MemoryInfo();am?.getMemoryInfo(info)
        profile.bobSkin.modelPath(resolveBobLod(profile.bobGraphicsQuality,info.totalMem,am?.isLowRamDevice ?: true))
    }

    val headgear = remember(profile.equippedHeadgearId) {
        GameCatalog.swagItems.firstOrNull { it.id == profile.equippedHeadgearId }
            ?: GameCatalog.swagItems.first { it.id == "head_classic_shades" }
    }
    val hoodie = remember(profile.equippedHoodieId) {
        GameCatalog.swagItems.firstOrNull { it.id == profile.equippedHoodieId }
            ?: GameCatalog.swagItems.first { it.id == "hoodie_orange_drip" }
    }
    val kicks = remember(profile.equippedKicksId) {
        GameCatalog.swagItems.firstOrNull { it.id == profile.equippedKicksId }
            ?: GameCatalog.swagItems.first { it.id == "kicks_high_tops" }
    }
    val trail = remember(profile.equippedTrailId) {
        GameCatalog.swagItems.firstOrNull { it.id == profile.equippedTrailId }
            ?: GameCatalog.swagItems.first { it.id == "trail_stardust" }
    }
    val badge = remember(profile.equippedBadgeId) {
        GameCatalog.swagItems.firstOrNull { it.id == profile.equippedBadgeId }
            ?: GameCatalog.swagItems.first { it.id == "badge_coyote_plus" }
    }

    var attemptKey by remember { mutableStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    var fallbackNotice by remember(stageConfig.id) { mutableStateOf<String?>(null) }
    var use3DDiorama by remember(stageConfig.id) { mutableStateOf(stageConfig.code == "W1-1") }
    var rewardCommitted by remember(stageConfig.id, attemptKey) { mutableStateOf(false) }

    val engine = remember(stageConfig, attemptKey, activeHero.id, activeMutator.id) {
        val startedNanos = android.os.SystemClock.elapsedRealtimeNanos()
        Log.i("BobsBunnyDiorama", "Stage engine init started: " + stageConfig.code)
        CartoonStageEngine(
            stageConfig = stageConfig,
            selectedHero = activeHero,
            weatherMutator = activeMutator,
            equippedBadgeId = badge.id,
            trailColor = trail.primaryColor,
            soundEngine = soundEngine
        ).also {
            Log.i("BobsBunnyDiorama", "Stage engine init completed in " +
                ((android.os.SystemClock.elapsedRealtimeNanos() - startedNanos) / 1_000_000L) + "ms")
        }
    }

    // This bridge belongs to the engine attempt, not a composable renderer mount.
    // The 2D fallback and GL view share the same gameplay simulation.
    val dioramaFrames = remember(engine) {
        Log.i("BobsBunnyDiorama", "Diorama snapshot initial capture started")
        DioramaFrameBridge(engine).also {
            Log.i("BobsBunnyDiorama", "Diorama snapshot initial capture completed")
        }
    }
    LaunchedEffect(engine) {
        Log.i("BobsBunnyDiorama", "GamePlayScreen composition mounted: " + stageConfig.code)
    }

    val heldKeys = remember(engine) { mutableSetOf<Key>() }
    val heldInputs=remember(engine) { StageInputArbiter() }
    fun clearInputs() {
        heldKeys.clear()
        heldInputs.clear()
        engine.releaseHeldInputs()
    }
    fun updateInput(source:StageInputSource,action:StageInput,held:Boolean):Boolean {
        if(isPaused || engine.isStageCleared || engine.isStageFailed) {
            clearInputs()
            return false
        }
        val edge=heldInputs.update(source,action,held)
        engine.inputLeft=heldInputs.active(StageInput.LEFT)
        engine.inputRight=heldInputs.active(StageInput.RIGHT)
        engine.inputBurrowHeld=heldInputs.active(StageInput.BURROW)
        engine.inputJumpHeld=heldInputs.active(StageInput.JUMP)
        return edge
    }
    DisposableEffect(engine) {
        onDispose {
            clearInputs()
        }
    }
    // Backgrounding the app: release every held input and pause a live stage so the player does not
    // return to a running game or to controls whose release events were never delivered.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, engine) {
        val observer = LifecycleEventObserver { _, event ->
            if (GameplayLifecyclePolicy.shouldReleaseHeldInputs(event)) {
                clearInputs()
            }
            if (GameplayLifecyclePolicy.shouldAutoPause(event, engine.isStageCleared, engine.isStageFailed)) {
                isPaused = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(isPaused) { soundEngine.setGameplayPaused(isPaused) }
    DisposableEffect(soundEngine) { onDispose { soundEngine.setGameplayPaused(false) } }
    LaunchedEffect(engine, isPaused, engine.isStageCleared, engine.isStageFailed) {
        if (isPaused || engine.isStageCleared || engine.isStageFailed) {
            clearInputs()
        }
    }

    LaunchedEffect(fallbackNotice) {
        if (fallbackNotice != null) {
            delay(4500L)
            fallbackNotice = null
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    // Deterministic 60-Hz gameplay regardless of 30/60/120-Hz displays.
    // Avoid artificial minimum dt and bounded catch-up after blocked frames.
    LaunchedEffect(engine, isPaused, use3DDiorama) {
        if (use3DDiorama) dioramaFrames.publish(engine)
        val gameClock = FixedStepGameClock()
        var lastFrameNanos = withFrameNanos { it }
        while (!isPaused && !engine.isStageCleared && !engine.isStageFailed) {
            val now = withFrameNanos { it }
            val realDt = ((now - lastFrameNanos) / 1_000_000_000f).coerceAtLeast(0f)
            lastFrameNanos = now
            gameClock.advance(realDt) { step ->
                if (!engine.isStageCleared && !engine.isStageFailed) engine.stepFrame(step)
            }
            if (use3DDiorama) dioramaFrames.publish(engine)
        }
    }

    // Commit rewards once when cleared + HD Haptic Rumble
    LaunchedEffect(engine.isStageCleared) {
        if (engine.isStageCleared && !rewardCommitted) {
            rewardCommitted = true
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onStageCompleted(
                engine.collectedCarrots,
                engine.collectedGoldenShards,
                engine.calculateStarsEarned(),
                engine.stageTimeSeconds
            )
        }
    }

    val progressFraction = (engine.playerX / engine.stageData.goalX).coerceIn(0f, 1f)
    val bossEntity = engine.stageData.enemies.firstOrNull { it.kind.isBoss && it.bossHp > 0 }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onFocusChanged {
                if (!it.isFocused) {
                    clearInputs()
                }
            }
            .focusable()
            .onKeyEvent { event ->
                val isDown = event.type == KeyEventType.KeyDown
                // Aggregate equivalent keyboard keys and independent touch owners.
                if(isDown)heldKeys.add(event.key) else heldKeys.remove(event.key)
                if (isPaused || engine.isStageCleared || engine.isStageFailed) {
                    clearInputs()
                    false
                } else when (event.key) {
                    Key.DirectionLeft, Key.A -> {
                        updateInput(StageInputSource.KEYBOARD,StageInput.LEFT,hasHeldBinding(heldKeys,Key.DirectionLeft,Key.A))
                        true
                    }
                    Key.DirectionRight, Key.D -> {
                        updateInput(StageInputSource.KEYBOARD,StageInput.RIGHT,hasHeldBinding(heldKeys,Key.DirectionRight,Key.D))
                        true
                    }
                    Key.DirectionDown, Key.S, Key.ButtonR2 -> {
                        updateInput(StageInputSource.KEYBOARD,StageInput.BURROW,hasHeldBinding(heldKeys,Key.DirectionDown,Key.S,Key.ButtonR2))
                        true
                    }
                    Key.Spacebar, Key.DirectionUp, Key.W, Key.ButtonA -> {
                        if(updateInput(StageInputSource.KEYBOARD,StageInput.JUMP,hasHeldBinding(heldKeys,Key.Spacebar,Key.DirectionUp,Key.W,Key.ButtonA))
                            && engine.triggerJump()) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        true
                    }
                    Key.Enter, Key.X, Key.ButtonX, Key.ButtonB -> {
                        if(updateInput(StageInputSource.KEYBOARD,StageInput.SPECIAL,hasHeldBinding(heldKeys,Key.Enter,Key.X,Key.ButtonX,Key.ButtonB))
                            && engine.triggerTrollDashOrAction()) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        true
                    }
                    Key.P, Key.ButtonY -> {
                        if(updateInput(StageInputSource.KEYBOARD,StageInput.DRONE,hasHeldBinding(heldKeys,Key.P,Key.ButtonY)))engine.toggleSidekickDrone()
                        true
                    }
                    else -> false
                }
            }
    ) {
        // The compact header is used only on narrow landscape windows (for
        // example 960x540 at 240dpi); wide layouts keep the established HUD.
        val compactHeader = maxWidth < 720.dp

        // 1. Live 3D Diorama (W1-1 Vertical Slice) or 2.5D Cartoon Stage Canvas
        if (use3DDiorama && stageConfig.code == "W1-1") {
            StageFilamentView(frames = dioramaFrames, bobPath = stageHeroModelPath(activeHero, bobStagePath), budgetPath = bobStagePath, paused = isPaused || engine.isStageCleared || engine.isStageFailed, onUnavailable = { cause ->
                use3DDiorama = false
                fallbackNotice = "Rigged 3D unavailable: $cause. Classic 2D remains playable."
            })
        } else if (use3DDiorama) {
            Cartoon3DDioramaView(
                engine = engine,
                frames = dioramaFrames,
                paused = isPaused || engine.isStageCleared || engine.isStageFailed,
                on3DUnavailable = { cause ->
                    use3DDiorama = false
                    fallbackNotice = "3D unavailable: $cause. Classic 2D remains playable."
                }
            )
        } else {
            CartoonStageCanvas(
                engine = engine,
                headgear = headgear,
                hoodie = hoodie,
                kicks = kicks
            )
        }

        if(use3DDiorama && !isPaused && !engine.isStageCleared && !engine.isStageFailed)
            ActionAccentOverlay(soundEngine)
        fallbackNotice?.let { notice ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 330.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xE6212121))
                    .border(2.dp, Color(0xFFFFD700), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(notice, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 2. Top HUD Overlay
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(if (compactHeader) 220.dp else 330.dp)
                        .testTag("gameplay_title_panel")
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            brush = Brush.verticalGradient(
                                listOf(Color(0xE6212121), Color(0xCC0D0D18))
                            )
                        )
                        .border(2.5.dp, Color(0xFFFFD700), RoundedCornerShape(14.dp))
                        .padding(
                            horizontal = if (compactHeader) 8.dp else 14.dp,
                            vertical = if (compactHeader) 6.dp else 9.dp
                        )
                ) {
                    Text(
                        text = "${stageConfig.code} • ${stageConfig.title} (${activeHero.displayName})",
                        modifier = Modifier.testTag("gameplay_stage_title"),
                        color = Color(0xFFFFD700),
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${engine.healthState.displayName} • ${activeMutator.emoji} ${activeMutator.title} • ⏱️ ${"%.1f".format(engine.stageTimeSeconds)}s",
                        color = Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .testTag("gameplay_scoreboard")
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            brush = Brush.verticalGradient(
                                listOf(Color(0xE6212121), Color(0xCC0D0D18))
                            )
                        )
                        .border(2.5.dp, Color(0xFF00E5FF), RoundedCornerShape(14.dp))
                        .padding(
                        horizontal = if (compactHeader) 8.dp else 14.dp,
                        vertical = if (compactHeader) 6.dp else 9.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactHeader) 8.dp else 12.dp)
                ) {
                    Text(
                        text = "🥕 ${engine.collectedCarrots}",
                        color = Color(0xFFFF9100),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (compactHeader) 13.sp else 15.sp
                    )
                    Text(
                        text = "🌟 ${engine.collectedGoldenShards}",
                        color = Color(0xFFFFD700),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (compactHeader) 13.sp else 15.sp
                    )
                    Text(
                        text = "${engine.swagMultiplier}x SWAG",
                        color = Color(0xFF00E676),
                        fontWeight = FontWeight.Black,
                        fontSize = if (compactHeader) 12.sp else 14.sp
                    )
                }

                Row(
                    modifier = Modifier.testTag("gameplay_header_actions"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            fallbackNotice = null
                            use3DDiorama = !use3DDiorama
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (use3DDiorama) Color(0xFF00E5FF) else Color(0xFF455A64)
                        ),
                        contentPadding = if (compactHeader) {
                            PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        } else {
                            PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = if (use3DDiorama) "3D" else "2D",
                            fontWeight = FontWeight.Black,
                            color = if (use3DDiorama) Color.Black else Color.White,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = { isPaused = !isPaused },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                        contentPadding = if (compactHeader) {
                            PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        } else {
                            PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                        },
                        modifier = Modifier
                            .testTag("gameplay_pause")
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.5.dp, Color.White, RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = if (isPaused) "Resume" else "Pause",
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Stage Progress Bar + Swag Meter
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xC40D1928))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (stageConfig.customStudioBlocks != null) "STUDIO PLAY TEST · ${(progressFraction * 100).toInt()}%"
                            else "W${stageConfig.worldNumber} · ${stageConfig.code}  ${(progressFraction * 100).toInt()}%  •  ${badge.badgePerkDescription}",
                        modifier = Modifier.testTag("gameplay_stage_progress"),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFFFFD700),
                        trackColor = Color(0x55FFFFFF)
                    )
                }
                Column(modifier = Modifier.width(120.dp)) {
                    Text(
                        text = "Swag Overdrive",
                        color = Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = { engine.swagMeter },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF00E5FF),
                        trackColor = Color(0x55FFFFFF)
                    )
                }
            }

            engine.activePowerUp?.let { power ->
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(power.color.copy(alpha = 0.9f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${power.emoji} ${power.title} (${"%.1f".format(engine.powerUpRemainingSeconds)}s)",
                        color = Color.Black,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            }

            // Short, high-contrast ghost tracker stays off the playfield.
            Spacer(modifier = Modifier.height(4.dp))
            val ghostLead = engine.playerX - engine.ghostRivalX
            val ghostDetail = if (ghostLead >= 0f) {
                "You lead Holo-Ghost by ${ghostLead.toInt()} units. Hold the lead for 25 bonus carrots."
            } else {
                "Holo-Ghost is ${(-ghostLead).toInt()} units ahead. Catch it before par time."
            }
            Text(
                text = if (ghostLead >= 0f) {
                    "👻 GHOST  •  +${ghostLead.toInt()}u LEAD"
                } else {
                    "👻 GHOST  •  ${(-ghostLead).toInt()}u BEHIND"
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xD411192C))
                    .border(1.dp, if (ghostLead >= 0f) Color(0xFF00E676) else Color(0xFFFF80AB), RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .semantics { contentDescription = ghostDetail },
                color = if (ghostLead >= 0f) Color(0xFF00E676) else Color(0xFFFFB2C8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )

            if (bossEntity != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xDD880E4F))
                        .padding(8.dp)
                ) {
                    Text(
                        text = "BOSS: ${bossEntity.kind.title} (${bossEntity.bossHp}/${bossEntity.bossMaxHp} HP)",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                    LinearProgressIndicator(
                        progress = { bossEntity.bossHp.toFloat() / bossEntity.bossMaxHp.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFFFFEA00),
                        trackColor = Color(0x55000000)
                    )
                }
            }

            engine.floatingTexts.lastOrNull()?.let { callout ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = callout.text,
                    color = callout.color,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp
                )
            }
        }

        // Dialogue uses the reserved slot above the touch controls so the
        // floating callout cannot collide with the top HUD or Bob's jump lane.
        if (engine.quipTimer > 0f && bossEntity == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .systemBarsPadding()
                    .padding(end = 14.dp, bottom = 82.dp)
                    .widthIn(max = 280.dp)
                    .testTag("gameplay_quip")
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xF5FFF8DC))
                    .border(2.dp, Color(0xFFFF6D00), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "💬 ${activeHero.displayName}: \"${engine.bobsQuip}\"",
                    color = Color(0xFF1B0000),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        // 3. Two-thumb arcade controls. Measure after system-bar insets so a
        // narrower window cannot clip Jump, Special, or the movement hitboxes.
        BoxWithConstraints(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .systemBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            val metrics = stageControlLayout(maxWidth.value)
            val controlSize = metrics.buttonDp.dp
            val gap = metrics.gapDp.dp
            val movement: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                ArcadeHoldButton(
                    controlSize = controlSize,
                    label = "◀",
                    subtitle = "LEFT",
                    qaTag = "gameplay_control_left",
                    color = Color(0xCC263238),
                    onPressChanged = { updateInput(StageInputSource.TOUCH,StageInput.LEFT,it) }
                )
                ArcadeHoldButton(
                    controlSize = controlSize,
                    label = "🕳️",
                    subtitle = "BURROW",
                    qaTag = "gameplay_control_burrow",
                    color = Color(0xCC795548),
                    onPressChanged = {
                        if(updateInput(StageInputSource.TOUCH,StageInput.BURROW,it))
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                )
                ArcadeHoldButton(
                    controlSize = controlSize,
                    label = "▶",
                    subtitle = "RIGHT",
                    qaTag = "gameplay_control_right",
                    color = Color(0xCC263238),
                    onPressChanged = { updateInput(StageInputSource.TOUCH,StageInput.RIGHT,it) }
                )
                }
            }
            val actions: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                ArcadeHoldButton(
                    controlSize = controlSize,
                    label = "🤖",
                    subtitle = if (engine.sidekickDroneEnabled) "DRONE ON" else "DRONE OFF",
                    qaTag = "gameplay_control_drone",
                    color = Color(0xCC00838F),
                    onPressChanged = { pressed ->
                        if(updateInput(StageInputSource.TOUCH,StageInput.DRONE,pressed)) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            engine.toggleSidekickDrone()
                        }
                    }
                )
                ArcadeHoldButton(
                    controlSize = controlSize,
                    label = "🌈",
                    subtitle = activeHero.specialMoveLabel,
                    qaTag = "gameplay_control_special",
                    color = Color(0xCCFF4081),
                    onPressChanged = { pressed ->
                        if(updateInput(StageInputSource.TOUCH,StageInput.SPECIAL,pressed) && engine.triggerTrollDashOrAction())
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    }
                )
                ArcadeHoldButton(
                    controlSize = controlSize,
                    label = "🥕⬆",
                    subtitle = "HOP / GLIDE",
                    qaTag = "gameplay_control_jump",
                    color = Color(0xCC00E676),
                    onPressChanged = { pressed ->
                        if(updateInput(StageInputSource.TOUCH,StageInput.JUMP,pressed) && engine.triggerJump())
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                )
                }
            }
            if (metrics.stack) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Box(Modifier.align(Alignment.End)) { actions() }
                    Box(Modifier.align(Alignment.Start)) { movement() }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom) {
                    movement()
                    actions()
                }
            }
        }

        // 4. Pause / Stage Cleared / Stage Failed Modal Overlay (Looney Tunes Bullseye Iris!)
        if (isPaused || engine.isStageCleared || engine.isStageFailed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                // Classic Looney Tunes Concentric Bullseye Iris Rings
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerOffset = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.width.coerceAtLeast(size.height) * 0.75f
                    val ringColors = listOf(
                        Color(0xFF880E4F),
                        Color(0xFFC2185B),
                        Color(0xFFD50000),
                        Color(0xFFFF1744),
                        Color(0xFFFF5252),
                        Color(0xFFFF8A80)
                    )
                    for (i in ringColors.indices.reversed()) {
                        val radius = maxR * ((i + 1f) / ringColors.size.toFloat())
                        drawCircle(
                            color = ringColors[i].copy(alpha = 0.35f),
                            radius = radius,
                            center = centerOffset
                        )
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .padding(16.dp)
                        .border(3.5.dp, Color(0xFFFFD700), RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xF21E1B2E))
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val title = when {
                            engine.isStageCleared && stageConfig.customStudioBlocks != null -> "PLAY TEST COMPLETE"
                            engine.isStageCleared && stageConfig.isBossRush -> "🏆 GRAND BOSS RUSH PANTHEON CONQUERED!"
                            engine.isStageCleared && stageConfig.worldNumber == 11 -> "🎨 LOONEY MULTIVERSE CONQUERED! THAT'S ALL, FOXES!"
                            engine.isStageCleared && stageConfig.worldNumber == 10 -> "👑 24-KARAT GOLDEN WORLD CLEARED!"
                            engine.isStageCleared -> "🎉 WORLD ${stageConfig.worldNumber} CLEARED! THAT'S ALL, FOXES!"
                            engine.isStageFailed -> "🪗 OOPS! OUT OF SWAG!"
                            else -> "⏸️ PAUSED IN ${stageConfig.title.uppercase()}"
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFFFFD700),
                            fontWeight = FontWeight.Black
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stageConfig.recommendedHint,
                            color = Color(0xFFB0BEC5),
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Carrots: 🥕 ${engine.collectedCarrots}  •  Shards: 🌟 ${engine.collectedGoldenShards}  •  Time: ⏱️ ${"%.1f".format(engine.stageTimeSeconds)}s",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        if (stageConfig.customStudioBlocks != null) {
                            Text("Practice only — collected items do not change your saved progress.", color = Color.White)
                        }
                        if (engine.isStageCleared) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val stars = engine.calculateStarsEarned()
                            val beatPar = engine.stageTimeSeconds <= stageConfig.parTimeSeconds
                            Text(
                                text = "Mastery: " + "⭐".repeat(stars) + if (beatPar) " (⚡ BEAT PAR & OUTRAN THE HOLO-GHOST!)" else "",
                                color = Color(0xFF00E676),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        if (isPaused && !engine.isStageCleared && !engine.isStageFailed &&
                            use3DDiorama && stageConfig.code == "W1-1" && activeHero == PlayableHero.BOBS_BUNNY) {
                            val nextSkin = if (profile.bobSkin == BobSkin.CLASSIC) BobSkin.ADVENTURE else BobSkin.CLASSIC
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { clearInputs(); onSelectBobSkin(nextSkin) },
                                modifier = Modifier.testTag("gameplay_bob_skin_switch")
                            ) {
                                Text("Switch to ${nextSkin.displayName}", color = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (isPaused && !engine.isStageCleared && !engine.isStageFailed) {
                                Button(
                                    onClick = { isPaused = false },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                                    modifier = Modifier.border(2.dp, Color(0xFF111111), RoundedCornerShape(12.dp))
                                ) {
                                    Text("Keep Hopping", color = Color.Black, fontWeight = FontWeight.Black)
                                }
                            }
                            Button(
                                onClick = {
                                    isPaused = false
                                    attemptKey++
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9100)),
                                modifier = Modifier.border(2.dp, Color(0xFF111111), RoundedCornerShape(12.dp))
                            ) {
                                Text("Replay Stage", color = Color.Black, fontWeight = FontWeight.Black)
                            }
                            OutlinedButton(
                                onClick = onExitToMenu,
                                modifier = Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp))
                            ) {
                                Text(if (stageConfig.customStudioBlocks != null) "Back to Studio" else "World Hub", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArcadeHoldButton(
    label: String,
    subtitle: String,
    color: Color,
    qaTag: String,
    controlSize: Dp,
    onPressChanged: (Boolean) -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val currentPressChanged by rememberUpdatedState(onPressChanged)
    DisposableEffect(Unit) {
        onDispose { currentPressChanged(false) }
    }
    Box(
        modifier = Modifier
            .size(controlSize)
            .testTag(qaTag)
            .clip(CircleShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = if (isPressed) {
                        listOf(Color(0xFFFFF9C4), Color(0xFFFFD700), Color(0xFFFF8F00))
                    } else {
                        listOf(color.copy(alpha = 0.95f), color, color.copy(alpha = 0.75f))
                    }
                )
            )
            .border(3.5.dp, if (isPressed) Color(0xFF111111) else Color(0xEEFFFFFF), CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = subtitle
                // Accessibility and Compose UI tests activate the same game action.
                onClick(label = subtitle) {
                    currentPressChanged(true)
                    currentPressChanged(false)
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        currentPressChanged(true)
                        try {
                            tryAwaitRelease()
                        } finally {
                            isPressed = false
                            currentPressChanged(false)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Comic Button Top Glint Arc
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
                .size(width = 38.dp, height = 10.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (isPressed) 0.5f else 0.32f))
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = if (isPressed) Color.Black else Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = subtitle,
                color = if (isPressed) Color.Black else Color.White.copy(alpha = 0.92f),
                fontSize = if (subtitle.length > 12) 7.sp else 8.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
