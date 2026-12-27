package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import android.app.ActivityManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.AudioCue
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.MusicScene
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.AmbientScene
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CityMusicDirector
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.StrideCue
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.combatAudioCue
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.duoAudioCue
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.ActionAccentOverlay
import com.bluephoenixstudios.bobsbunnycarrotcity.data.PlayerProfileState
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtSpecial
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtMatchState
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtBallEvent
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobGraphicsQuality
import com.bluephoenixstudios.bobsbunnycarrotcity.model.resolveBobLod
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.NextGen3DWorldView
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.VerticalSliceSceneMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NextGenVerticalSliceScreen(
    profile: PlayerProfileState,
    soundEngine: CartoonSoundEngine,
    onSelectBobSkin: (BobSkin) -> Unit,
    onSelectBobGraphicsQuality: (BobGraphicsQuality) -> Unit,
    onSaveCityProgress: (carrots: Int, shards: Int, talkedNpcIds: Set<String>) -> Boolean,
    onSaveCourtMatch: (matchId: String, won: Boolean, carrots: Int, shards: Int) -> Boolean,
    onExitToHub: () -> Unit
) {
    val cityEngine = remember { CarrotCityHubEngine(previouslyTalkedNpcIds = profile.npcTalkedIds) }
    val courtEngine = remember { CosmicCourtEngine() }
    var sceneMode by remember { mutableStateOf(VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) }
    val bobSkin = profile.bobSkin
    val quality = profile.bobGraphicsQuality
    val context = LocalContext.current
    val capability = remember(context) {
        val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memory = ActivityManager.MemoryInfo()
        activity?.getMemoryInfo(memory)
        memory.totalMem to (activity?.isLowRamDevice ?: true)
    }
    val bobLod = resolveBobLod(quality, capability.first, capability.second)
    val bobPath = bobSkin.modelPath(bobLod)
    var bobSkinError by remember { mutableStateOf<String?>(null) }
    var courtMatchRecorded by remember { mutableStateOf(false) }
    var courtSettlementAttempted by remember { mutableStateOf(false) }
    var savedCityCarrots by remember { mutableIntStateOf(0) }
    var savedCityShards by remember { mutableIntStateOf(0) }
    var savedNpcIds by remember { mutableStateOf(profile.npcTalkedIds) }
    var citySaveError by remember { mutableStateOf(false) }
    val saveCityCallback by rememberUpdatedState(onSaveCityProgress)
    val saveCourtCallback by rememberUpdatedState(onSaveCourtMatch)
    fun saveCity(): Boolean {
        val carrots = cityEngine.collectedCarrots
        val shards = cityEngine.collectedShards
        val npcs = cityEngine.npcs.filter { it.rewardClaimed }.map { it.id }.toSet()
        if (carrots == savedCityCarrots && shards == savedCityShards && npcs == savedNpcIds) {
            citySaveError = false
            return true
        }
        val ok = saveCityCallback(carrots - savedCityCarrots, shards - savedCityShards, npcs)
        citySaveError = !ok
        if (ok) {
            savedCityCarrots = carrots; savedCityShards = shards; savedNpcIds = npcs
        }
        return ok
    }
    fun settleCourt(): Boolean {
        if (courtEngine.matchState != CourtMatchState.FINISHED || courtMatchRecorded) return true
        courtSettlementAttempted = true
        val won = courtEngine.homeScore > courtEngine.awayScore
        courtMatchRecorded = saveCourtCallback(courtEngine.matchId, won, if (won) 35 else 10, if (won) 1 else 0)
        if (courtMatchRecorded) {
            if (won) soundEngine.playVictoryFanfare() else soundEngine.playBonk()
        }
        return courtMatchRecorded
    }
    fun saveAndExit() {
        if (saveCity() && settleCourt()) onExitToHub()
    }
    BackHandler { saveAndExit() }

    val assistState by remember(cityEngine) { derivedStateOf {
        @Suppress("UNUSED_VARIABLE") val tick = cityEngine.frameTick
        cityEngine.assistEligibility()
    } }
    val finisherState by remember(cityEngine) { derivedStateOf {
        @Suppress("UNUSED_VARIABLE") val tick = cityEngine.frameTick
        cityEngine.finisherEligibility()
    } }
    val cityMeter by remember(cityEngine) { derivedStateOf {
        @Suppress("UNUSED_VARIABLE") val tick = cityEngine.frameTick
        (cityEngine.combat.teamworkEnergy * 100).toInt() to cityEngine.combat.comboCount
    } }
    val heldDirections = remember { mutableSetOf<String>() }
    fun updateDirections() {
        val x = (if ("right" in heldDirections) 1f else 0f) - (if ("left" in heldDirections) 1f else 0f)
        val z = (if ("down" in heldDirections) 1f else 0f) - (if ("up" in heldDirections) 1f else 0f)
        cityEngine.inputMoveX=x; cityEngine.inputMoveZ=z
        courtEngine.inputMoveX=x; courtEngine.inputMoveZ=z
    }
    fun setDirection(direction:String, held:Boolean) {
        if (held && !(sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE && cityEngine.isDefeated)) heldDirections.add(direction) else heldDirections.remove(direction)
        updateDirections()
    }
    val lifecycleOwner=LocalLifecycleOwner.current
    var resumeGeneration by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner, sceneMode) {
        fun release() {
            heldDirections.clear(); updateDirections()
            cityEngine.inputBurrowHeld=false; cityEngine.inputJumpHeld=false
            cityEngine.cancelBufferedAttack()
        }
        val observer=LifecycleEventObserver { _, event ->
            if(event==Lifecycle.Event.ON_RESUME) resumeGeneration += 1
            if(event==Lifecycle.Event.ON_PAUSE) {
                release()
                saveCity()
                settleCourt()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { release(); lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Simulation is 60 Hz even when the renderer can't submit every vsync.
    LaunchedEffect(sceneMode) {
        soundEngine.selectMusic(if(sceneMode==VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) MusicScene.CITY else MusicScene.COURT)
        soundEngine.selectAmbience(if(sceneMode==VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) AmbientScene.CITY else AmbientScene.COURT)
        val director=CityMusicDirector()
        val stride=StrideCue(.92f,.65f)
        val clock=com.bluephoenixstudios.bobsbunnycarrotcity.game.FixedStepGameClock()
        var prevCarrots=cityEngine.collectedCarrots
        var prevShards=cityEngine.collectedShards
        var prevAssistImpacts=cityEngine.assistImpactCount
        var prevReceivedHits=cityEngine.receivedHitCount
        var wasGrounded=cityEngine.isGrounded
        var lastNanos = withFrameNanos { it }
        var lastResumeGeneration = resumeGeneration
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtLeast(0f)
            lastNanos = now
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) continue
            if (lastResumeGeneration != resumeGeneration) {
                lastResumeGeneration = resumeGeneration
                continue // no catch-up movement or combat after a paused Activity
            }
            clock.advance(dt) { step ->
                if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                    val x=cityEngine.playerX;val z=cityEngine.playerZ;val grounded=cityEngine.isGrounded
                    cityEngine.step(step)
                    cityEngine.consumeBufferedOutcome()?.let { soundEngine.play(combatAudioCue(it)) }
                    if(cityEngine.assistImpactCount > prevAssistImpacts) {
                        soundEngine.play(AudioCue.HIT)
                        prevAssistImpacts = cityEngine.assistImpactCount
                    }
                    if(cityEngine.receivedHitCount > prevReceivedHits) {
                        soundEngine.play(AudioCue.BONK)
                        prevReceivedHits = cityEngine.receivedHitCount
                    }
                    if(stride.update(grounded && cityEngine.isGrounded && !cityEngine.isBurrowing && !cityEngine.isSliding,
                        kotlin.math.hypot(cityEngine.playerX-x,cityEngine.playerZ-z))) soundEngine.play(AudioCue.FOOTSTEP)
                    director.step(cityEngine.nearestCombatTarget()!=null,step)?.let(soundEngine::selectMusic)
                } else {
                    val before=courtEngine.ballEventSequence
                    courtEngine.step(step)
                    if(courtEngine.ballEventSequence!=before) {
                        when(courtEngine.lastBallEvent) {
                            CourtBallEvent.SCORE -> soundEngine.play(AudioCue.SWISH)
                            CourtBallEvent.RIM_MISS -> soundEngine.play(AudioCue.BONK)
                            CourtBallEvent.PASS_CAUGHT -> soundEngine.play(AudioCue.PICKUP)
                            CourtBallEvent.REBOUND -> soundEngine.play(AudioCue.PICKUP)
                            null -> Unit
                        }
                    }
                }
            }
            if(sceneMode==VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE){
                if(cityEngine.collectedShards>prevShards) soundEngine.play(AudioCue.GOLDEN)
                else if(cityEngine.collectedCarrots>prevCarrots) soundEngine.play(AudioCue.PICKUP)
                if(!wasGrounded && cityEngine.isGrounded) soundEngine.play(AudioCue.LAND)
                prevCarrots=cityEngine.collectedCarrots;prevShards=cityEngine.collectedShards
                wasGrounded=cityEngine.isGrounded
            }
            if (sceneMode == VerticalSliceSceneMode.COSMIC_COURT_2V2) {
                if (courtEngine.matchState == CourtMatchState.FINISHED && !courtSettlementAttempted) {
                    settleCourt()
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        NextGen3DWorldView(
            sceneMode = sceneMode,
            cityEngine = cityEngine,
            courtEngine = courtEngine,
            bobModelPath = bobPath,
            modifier = Modifier.pointerInput(sceneMode) {
                detectDragGestures { change, dragAmount ->
                    if(sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                        change.consume()
                        cityEngine.rotateCamera(-dragAmount.x*.25f,dragAmount.y*.12f)
                    }
                }
            },
            onBobModelError = { bobSkinError = it }
        )

        ActionAccentOverlay(soundEngine)

        // Top HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val status: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC11162B))
                            .border(2.dp, Color(0xFFFFD700), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                            Text(
                                text = "${cityEngine.currentDistrict.title} • ${cityEngine.activeHero.displayName} • HP ${cityEngine.playerHealth}/100",
                                color = Color(0xFFFFD700),
                                fontWeight = FontWeight.Black,
                                fontSize = 12.5.sp
                            )
                            Text(
                                text = "🥕 ${profile.totalCarrots + cityEngine.collectedCarrots - savedCityCarrots} • 🌟 ${profile.goldenShards + cityEngine.collectedShards - savedCityShards} • Team ${cityMeter.first}% • ${cityMeter.second}x Chaos",
                                color = Color(0xFF80DEEA),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        } else {
                            Text(
                                text = "COSMIC COURT PRACTICE • ${courtEngine.homeScore} - ${courtEngine.awayScore}",
                                color = Color(0xFFFFD700),
                                fontWeight = FontWeight.Black,
                                fontSize = 12.5.sp
                            )
                            Text(
                                text = "${"%.1f".format(courtEngine.timeRemainingSeconds)}s • ${courtEngine.matchState.name} • Team ${(courtEngine.teamworkEnergy * 100).toInt()}% · Opponent art pending",
                                color = Color(0xFF00E5FF),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }

                }
                val navigation: @Composable () -> Unit = {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                            Button(onClick = { cityEngine.resetCamera() },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF283593))
                            ) { Text("Reset camera", fontSize = 11.sp, color = Color.White) }
                        }
                        Button(
                            onClick = {
                                onSelectBobSkin(if (bobSkin == BobSkin.CLASSIC) BobSkin.ADVENTURE else BobSkin.CLASSIC)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A))
                        ) { Text(if (bobSkinError == null) "Skin: ${bobSkin.displayName}" else "Skin unavailable", fontSize = 10.sp, color = Color.White) }
                        Button(
                            onClick = {
                                if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                                    sceneMode = VerticalSliceSceneMode.COSMIC_COURT_2V2
                                } else {
                                    sceneMode = VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF6D00))
                        ) {
                            Text(
                                text = if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) "🏀 Street Court" else "🌆 Back to City",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.Black
                            )
                        }
                        Button(
                            onClick = {
                                saveAndExit()
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935))
                        ) { Text("Save & Hub", fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = Color.White) }
                    }
                }
                if (maxWidth >= 680.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { status() }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { navigation() }
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        status()
                        navigation()
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val banner = if (citySaveError) {
                        "City progress could not be saved. Retry Save & Hub."
                    } else if (sceneMode == VerticalSliceSceneMode.COSMIC_COURT_2V2 &&
                        courtSettlementAttempted && !courtMatchRecorded) {
                        "Match reward not saved. Retry settlement before starting another match."
                    } else if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                        cityEngine.statusBanner
                    } else {
                        courtEngine.lastPlayCallout
                    }
                    Text(
                        text = banner,
                        color = Color(0xFFFFEA00),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xAA0E1226))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE && cityEngine.activeDialog != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = cityEngine.activeDialog ?: "",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xDD1A237E))
                                .border(1.5.dp, Color(0xFF00E5FF), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Button(
                        onClick = {
                            onSelectBobGraphicsQuality(BobGraphicsQuality.entries[
                                (quality.ordinal + 1) % BobGraphicsQuality.entries.size
                            ])
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF283593))
                    ) {
                        Text("Graphics: ${quality.name} · ${bobLod.displayName}", fontSize = 11.sp, color = Color.White)
                    }
                }
            }
        }

        // Two separated thumb zones, wrapping at narrow widths; no eight-action strip.
        BoxWithConstraints(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .systemBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val joystickSize = 120.dp
            val directions: @Composable () -> Unit = {
                VirtualJoystick4Way(
                    outerSize = joystickSize,
                    onOutputChanged = { output ->
                        setDirection("left", output.left)
                        setDirection("right", output.right)
                        setDirection("up", output.up)
                        setDirection("down", output.down)
                    }
                )
            }
            val actions: @Composable () -> Unit = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE && cityEngine.isDefeated) {
                        ActionChip("Recover at Plaza", Color(0xFF007F8F), primary = true) {
                            heldDirections.clear()
                            if(cityEngine.recoverAtPlaza()) {
                                updateDirections()
                                soundEngine.play(AudioCue.SWITCH)
                            }
                        }
                    } else if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                        Text(
                            "${cityEngine.preferredFinisher().displayName}: ${finisherState.second}  |  Assist: ${assistState.second}",
                            fontSize = 12.sp, color = Color.White,
                            modifier = Modifier.background(Color(0xCC11162B), RoundedCornerShape(8.dp)).padding(6.dp)
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ActionChip("Talk", Color(0xFF007D48)) { soundEngine.play(if(cityEngine.interactWithNearestNpc()!=null) AudioCue.SWITCH else AudioCue.DENY) }
                            ActionChip("Assist", Color(0xFF007F8F), enabled = assistState.first) { soundEngine.play(if(cityEngine.triggerPartnerAssist()) AudioCue.ASSIST else AudioCue.DENY) }
                            ActionChip("Switch hero", Color(0xFF6244AB)) { soundEngine.play(if (cityEngine.switchActiveControl()) AudioCue.SWITCH else AudioCue.DENY) }
                            ActionChip("Team Finish", Color(0xFFFFD600), darkText = true, enabled = finisherState.first) { soundEngine.play(duoAudioCue(cityEngine.triggerDuoFinisher())) }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            HoldActionChip("Burrow", Color(0xFF6D4C41)) { held -> cityEngine.inputBurrowHeld = held }
                            ActionChip("Dodge", Color(0xFF0277BD)) { soundEngine.play(if(cityEngine.triggerSlide()) AudioCue.DASH else AudioCue.DENY) }
                            ActionChip("Heavy", Color(0xFF9C3C21)) { soundEngine.play(combatAudioCue(cityEngine.triggerHeavyAttack())) }
                            ActionChip("Attack", Color(0xFFC62867), primary = true) { cityEngine.requestComboAttack()?.let { soundEngine.play(combatAudioCue(it)) } }
                            HoldActionChip("Jump / glide", Color(0xFF00854C), primary = true) { held ->
                                cityEngine.inputJumpHeld = held
                                if (held) soundEngine.play(if (cityEngine.triggerJump()) AudioCue.JUMP else AudioCue.DENY)
                            }
                        }
                    } else if (courtEngine.matchState == CourtMatchState.FINISHED) {
                        Text(if (courtMatchRecorded) "Match complete · rewards saved" else "Match complete · reward save pending",
                            color = Color.White, fontSize = 13.sp,
                            modifier = Modifier.background(Color(0xCC11162B)).padding(6.dp))
                        if (courtMatchRecorded) {
                            ActionChip("Rematch", Color(0xFF007F8F), primary = true) {
                                heldDirections.clear()
                                if (courtEngine.startRematch()) {
                                    courtMatchRecorded = false
                                    courtSettlementAttempted = false
                                    updateDirections()
                                }
                            }
                        } else ActionChip("Retry reward save", Color(0xFF007F8F)) { settleCourt() }
                    } else {
                        val hasBall = courtEngine.canUseBall()
                        val opponentHasBall = courtEngine.players.any {
                            it.id == courtEngine.ballOwnerId && it.team != courtEngine.controlledPlayer.team
                        }
                        val opponentShot=courtEngine.isBallInFlight &&
                            courtEngine.pendingShotTeam?.let { it!=courtEngine.controlledPlayer.team }==true
                        val special = CosmicCourtSpecial.COSMIC_ALLEY_OOP
                        Text(if (hasBall) "Offense · Team Special requires ${(special.energyCost * 100).toInt()}% energy"
                            else if(opponentShot) "Defense · approach the airborne ball to block"
                            else if (opponentHasBall) "Defense · close the gap to steal" else "Ball loose or teammate possession · move to catch or switch hero",
                            color = Color.White, fontSize = 12.sp,
                            modifier = Modifier.background(Color(0xCC11162B), RoundedCornerShape(8.dp)).padding(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ActionChip("Switch hero", Color(0xFF6244AB)) { soundEngine.play(if (courtEngine.switchControlledTeammate()) AudioCue.SWITCH else AudioCue.DENY) }
                            if (hasBall) {
                                ActionChip("Crossover", Color(0xFF0277BD), enabled = courtEngine.canCrossover()) { soundEngine.play(if(courtEngine.triggerCrossover()) AudioCue.DASH else AudioCue.DENY) }
                                ActionChip("Pass", Color(0xFF007F8F)) { soundEngine.play(if(courtEngine.triggerPassOrAlleyOop()) AudioCue.PASS else AudioCue.DENY) }
                                ActionChip("Shoot", Color(0xFF00E676), darkText = true, primary = true) { soundEngine.play(if(courtEngine.triggerShot()) AudioCue.SHOOT else AudioCue.DENY) }
                            } else if (opponentShot) {
                                ActionChip("Block",Color(0xFFC62828),primary=true) {
                                    soundEngine.play(if(courtEngine.triggerStealOrBlock()) AudioCue.BONK else AudioCue.WHIFF)
                                }
                            } else if (opponentHasBall) {
                                ActionChip("Steal", Color(0xFFC62828), primary = true) { soundEngine.play(if(courtEngine.triggerStealOrBlock()) AudioCue.STEAL else AudioCue.WHIFF) }
                            }
                            ActionChip("Team Special", Color(0xFFFFD600), darkText = true,
                                enabled = hasBall && courtEngine.teamworkEnergy >= special.energyCost) {
                                soundEngine.play(if(courtEngine.triggerShot(special)) AudioCue.ASSIST else AudioCue.DENY)
                            }
                        }
                    }
                }
            }
            if (maxWidth >= 680.dp) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if ((sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE && !cityEngine.isDefeated) || (sceneMode == VerticalSliceSceneMode.COSMIC_COURT_2V2 && courtEngine.matchState != CourtMatchState.FINISHED)) directions()
                    Box(Modifier.weight(1f), contentAlignment = Alignment.BottomEnd) { actions() }
                }
            } else {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    actions()
                    if ((sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE && !cityEngine.isDefeated) || (sceneMode == VerticalSliceSceneMode.COSMIC_COURT_2V2 && courtEngine.matchState != CourtMatchState.FINISHED)) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) { directions() }
                    }
                }
            }
        }

    }
}

@Composable
private fun HoldMovePad(label: String, description: String, onHeld: (Boolean) -> Unit) {
    val hold by rememberUpdatedState(onHeld)
    var pressed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { hold(false) } }
    Box(
        modifier = Modifier
            .size(54.dp)
            .semantics { role = Role.Button; contentDescription = description }
            .clip(CircleShape)
            .background(if (pressed) Color(0xFF087E8D) else Color(0xCC263238))
            .border(2.dp, if (pressed) Color(0xFFFFD600) else Color.White, CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        hold(true)
                        try { tryAwaitRelease() } finally { pressed = false; hold(false) }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
    }
}

@Composable
private fun HoldActionChip(label: String, bg: Color, primary: Boolean = false, onHeld: (Boolean) -> Unit) {
    val hold by rememberUpdatedState(onHeld)
    var pressed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { hold(false) } }
    Box(
        modifier = Modifier
            .height(if (primary) 64.dp else 48.dp)
            .widthIn(min = if (primary) 64.dp else 48.dp)
            .semantics { role = Role.Button; contentDescription = label }
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) androidx.compose.ui.graphics.lerp(bg, Color.White, .20f) else bg)
            .border(1.5.dp, if (pressed) Color(0xFFFFD600) else Color.White, RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        hold(true)
                        try { tryAwaitRelease() } finally { pressed = false; hold(false) }
                    }
                )
            }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun ActionChip(label: String, bg: Color, darkText: Boolean = false, enabled: Boolean = true,
                       primary: Boolean = false, onClick: () -> Unit) {
    Button(
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.heightIn(min = if (primary) 64.dp else 48.dp)
            .widthIn(min = if (primary) 64.dp else 48.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg)
    ) {
        Text(
            text = label,
            color = if (darkText) Color.Black else Color.White,
            fontWeight = FontWeight.Black,
            fontSize = 12.sp
        )
    }
}
