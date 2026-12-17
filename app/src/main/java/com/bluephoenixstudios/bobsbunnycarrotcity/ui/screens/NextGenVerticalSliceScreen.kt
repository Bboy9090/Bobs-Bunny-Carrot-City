package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.data.PlayerProfileState
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtSpecial
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtMatchState
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.CityCharacterClip
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.characterClip
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.FilamentGlbView
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.NextGen3DWorldView
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.VerticalSliceSceneMode

@Composable
fun NextGenVerticalSliceScreen(
    profile: PlayerProfileState,
    soundEngine: CartoonSoundEngine,
    onSaveCityProgress: (carrots: Int, shards: Int, talkedNpcIds: Set<String>) -> Unit,
    onSaveCourtMatch: (won: Boolean, carrots: Int, shards: Int) -> Unit,
    onExitToHub: () -> Unit
) {
    val cityEngine = remember { CarrotCityHubEngine() }
    val courtEngine = remember { CosmicCourtEngine() }
    var sceneMode by remember { mutableStateOf(VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) }
    var showGlbInset by remember { mutableStateOf(false) }
    var bobSkin by remember { mutableStateOf(BobSkin.CLASSIC) }
    var courtMatchRecorded by remember { mutableStateOf(false) }

    // 60 FPS simulation loop
    LaunchedEffect(sceneMode) {
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
            lastNanos = now
            if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                cityEngine.step(dt)
            } else {
                courtEngine.step(dt)
                if (courtEngine.matchState == CourtMatchState.FINISHED && !courtMatchRecorded) {
                    courtMatchRecorded = true
                    val won = courtEngine.homeScore > courtEngine.awayScore
                    if (won) soundEngine.playVictoryFanfare() else soundEngine.playBonk()
                    onSaveCourtMatch(won, if (won) 35 else 10, if (won) 1 else 0)
                }
            }
        }
    }

    val cityClip = if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
        cityEngine.characterClip()
    } else {
        CityCharacterClip("idle", loop = true)
    }
    val activeGlbAsset = if (cityEngine.isControllingPartner && cityEngine.activeHero == PlayableHero.ROXY_SPARKS) {
        "models/characters/roxy_sparks.glb"
    } else {
        bobSkin.modelPath
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(sceneMode) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                        cityEngine.rotateCamera(-dragAmount.x * 0.25f, dragAmount.y * 0.12f)
                    }
                }
            }
    ) {
        NextGen3DWorldView(
            sceneMode = sceneMode,
            cityEngine = cityEngine,
            courtEngine = courtEngine,
            bobModelPath = bobSkin.modelPath
        )

        // Top HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xCC11162B))
                        .border(2.dp, Color(0xFFFFD700), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                        Text(
                            text = "🌆 ${cityEngine.currentDistrict.title} • ${cityEngine.activeHero.displayName}",
                            color = Color(0xFFFFD700),
                            fontWeight = FontWeight.Black,
                            fontSize = 12.5.sp
                        )
                        Text(
                            text = "🥕 ${profile.totalCarrots + cityEngine.collectedCarrots} • 🌟 ${profile.goldenShards + cityEngine.collectedShards} • 🤝 ${(cityEngine.combat.teamworkEnergy * 100).toInt()}% • ${cityEngine.combat.comboCount}x Chaos",
                            color = Color(0xFF80DEEA),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    } else {
                        Text(
                            text = "🏀 COSMIC COURT 2V2 • RENEGADES ${courtEngine.homeScore} - ${courtEngine.awayScore} ZENITH",
                            color = Color(0xFFFFD700),
                            fontWeight = FontWeight.Black,
                            fontSize = 12.5.sp
                        )
                        Text(
                            text = "⏱️ ${"%.1f".format(courtEngine.timeRemainingSeconds)}s • ${courtEngine.matchState.name} • 🤝 ${(courtEngine.teamworkEnergy * 100).toInt()}%",
                            color = Color(0xFF00E5FF),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                        Button(
                            onClick = { cityEngine.rotateCamera(-25f) },
                            modifier = Modifier.heightIn(min = 34.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF283593))
                        ) { Text("Cam ◀", fontSize = 10.sp, color = Color.White) }
                        Button(
                            onClick = { cityEngine.rotateCamera(25f) },
                            modifier = Modifier.heightIn(min = 34.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF283593))
                        ) { Text("Cam ▶", fontSize = 10.sp, color = Color.White) }
                    }
                    Button(
                        onClick = { showGlbInset = !showGlbInset },
                        modifier = Modifier.heightIn(min = 34.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00838F))
                    ) { Text(if (showGlbInset) "GLB On" else "GLB Off", fontSize = 10.sp, color = Color.White) }
                    Button(
                        onClick = {
                            bobSkin = if (bobSkin == BobSkin.CLASSIC) BobSkin.ADVENTURE else BobSkin.CLASSIC
                        },
                        modifier = Modifier.heightIn(min = 34.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A))
                    ) { Text("Skin: ${bobSkin.displayName}", fontSize = 10.sp, color = Color.White) }
                    Button(
                        onClick = {
                            if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                                sceneMode = VerticalSliceSceneMode.COSMIC_COURT_2V2
                                courtMatchRecorded = false
                            } else {
                                sceneMode = VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE
                            }
                        },
                        modifier = Modifier.heightIn(min = 34.dp),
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
                            val talked = cityEngine.npcs.filter { it.rewardClaimed }.map { it.id }.toSet()
                            onSaveCityProgress(cityEngine.collectedCarrots, cityEngine.collectedShards, talked)
                            onExitToHub()
                        },
                        modifier = Modifier.heightIn(min = 34.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935))
                    ) { Text("Save & Hub", fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = Color.White) }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val banner = if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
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

                if (showGlbInset) {
                    FilamentGlbView(
                        assetPath = activeGlbAsset,
                        animationClip = cityClip,
                        description = "Skinned 3D GLB Hero Rig",
                        modifier = Modifier
                            .size(width = 124.dp, height = 112.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.dp, Color(0xFF00E5FF), RoundedCornerShape(12.dp))
                    )
                }
            }
        }

        // Bottom Touch Controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // Directional Pad
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HoldMovePad("◀") { held ->
                    val v = if (held) -1f else 0f
                    cityEngine.inputMoveX = v
                    courtEngine.inputMoveX = v
                }
                HoldMovePad("▲") { held ->
                    val v = if (held) -1f else 0f
                    cityEngine.inputMoveZ = v
                    courtEngine.inputMoveZ = v
                }
                HoldMovePad("▼") { held ->
                    val v = if (held) 1f else 0f
                    cityEngine.inputMoveZ = v
                    courtEngine.inputMoveZ = v
                }
                HoldMovePad("▶") { held ->
                    val v = if (held) 1f else 0f
                    cityEngine.inputMoveX = v
                    courtEngine.inputMoveX = v
                }
            }

            // Context Actions
            if (sceneMode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HoldActionChip("Burrow", Color(0xFF6D4C41)) { held -> cityEngine.inputBurrowHeld = held }
                    ActionChip("Slide", Color(0xFF0288D1)) { cityEngine.triggerSlide() }
                    ActionChip("Talk", Color(0xFF00C853)) { cityEngine.interactWithNearestNpc() }
                    ActionChip("Assist", Color(0xFF00ACC1)) { cityEngine.triggerPartnerAssist() }
                    ActionChip("Switch", Color(0xFF7E57C2)) { cityEngine.switchActiveControl() }
                    ActionChip("Duo!", Color(0xFFFFD600), darkText = true) { cityEngine.triggerDuoFinisher() }
                    ActionChip("Combo", Color(0xFFFF4081)) {
                        soundEngine.playBoing()
                        cityEngine.triggerComboAttack()
                    }
                    ActionChip("Hop", Color(0xFF00E676), darkText = true) {
                        soundEngine.playJump()
                        cityEngine.triggerJump()
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionChip("Switch", Color(0xFF7E57C2)) { courtEngine.switchControlledTeammate() }
                    ActionChip("Cross", Color(0xFF0288D1)) { courtEngine.triggerCrossover() }
                    ActionChip("Steal", Color(0xFFE53935)) { courtEngine.triggerStealOrBlock() }
                    ActionChip("Pass", Color(0xFF00ACC1)) { courtEngine.triggerPassOrAlleyOop() }
                    ActionChip("Shoot", Color(0xFF00E676), darkText = true) {
                        soundEngine.playJump()
                        courtEngine.triggerShot()
                    }
                    ActionChip("Alley-Oop!", Color(0xFFFFD600), darkText = true) {
                        soundEngine.playVictoryFanfare()
                        courtEngine.triggerShot(CosmicCourtSpecial.COSMIC_ALLEY_OOP)
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldMovePad(label: String, onHeld: (Boolean) -> Unit) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(Color(0xCC263238))
            .border(2.dp, Color.White, CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onHeld(true)
                        tryAwaitRelease()
                        onHeld(false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
    }
}

@Composable
private fun HoldActionChip(label: String, bg: Color, onHeld: (Boolean) -> Unit) {
    Box(
        modifier = Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onHeld(true)
                        tryAwaitRelease()
                        onHeld(false)
                    }
                )
            }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.5.sp)
    }
}

@Composable
private fun ActionChip(label: String, bg: Color, darkText: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 42.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg)
    ) {
        Text(
            text = label,
            color = if (darkText) Color.Black else Color.White,
            fontWeight = FontWeight.Black,
            fontSize = 10.5.sp
        )
    }
}
