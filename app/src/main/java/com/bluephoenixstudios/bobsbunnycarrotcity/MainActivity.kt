package com.bluephoenixstudios.bobsbunnycarrotcity

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.MusicScene
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.AmbientScene
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.AudioCue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.data.GameProgressRepository
import com.bluephoenixstudios.bobsbunnycarrotcity.model.StageConfig
import com.bluephoenixstudios.bobsbunnycarrotcity.model.StudioLevel
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.AsymmetricMultiplayerScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.CarrotCityLifeScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.CartoonStudioScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.GamePlayScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.HomeHubScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.MainMenuScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.MasterRoadmapScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.NextGenVerticalSliceScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.SwagShopScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens.TitleScreen
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.theme.MyApplicationTheme

private sealed interface AppDestination {
    data object Title : AppDestination
    data object MainMenu : AppDestination
    data object Hub : AppDestination
    data class StagePlay(val stage: StageConfig) : AppDestination
    data object CityLife : AppDestination
    data class CartoonStudio(val draftCode: String? = null) : AppDestination
    data object SwagShop : AppDestination
    data object Multiplayer : AppDestination
    data object MasterRoadmap : AppDestination
    data object NextGen3DCity : AppDestination
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = GameProgressRepository(applicationContext)
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0E0921)
                ) {
                    BobsBunnyCarrotCityApp(repository = repository)
                }
            }
        }
    }
}

@Composable
private fun BobsBunnyCarrotCityApp(repository: GameProgressRepository) {
    val profile by repository.state.collectAsState()
    val context=LocalContext.current
    val soundEngine = remember(context.applicationContext) { CartoonSoundEngine(context.applicationContext) }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var showAudioSettings by remember { mutableStateOf(false) }
    var musicLevel by remember { mutableStateOf(soundEngine.musicVolume) }
    var sfxLevel by remember { mutableStateOf(soundEngine.sfxVolume) }
    var destination by remember {
        mutableStateOf<AppDestination>(AppDestination.Title)
    }

    DisposableEffect(lifecycle,soundEngine) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_RESUME) soundEngine.setForeground(true)
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) soundEngine.setForeground(false)
        }
        lifecycle.addObserver(observer)
        soundEngine.setForeground(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose { lifecycle.removeObserver(observer);soundEngine.release() }
    }
    LaunchedEffect(destination) {
        soundEngine.setGameplayPaused(false)
        soundEngine.selectAmbience(when(destination) {
            is AppDestination.StagePlay -> AmbientScene.STAGE
            AppDestination.CityLife, AppDestination.NextGen3DCity -> AmbientScene.CITY
            else -> null
        })
        soundEngine.selectMusic(when(val dest=destination){
            is AppDestination.StagePlay -> if(dest.stage.isBossStage || dest.stage.isBossRush || dest.stage.isHeistStage) MusicScene.CHASE else MusicScene.STAGE
            AppDestination.NextGen3DCity -> MusicScene.CITY
            AppDestination.CityLife -> MusicScene.CITY
            AppDestination.Multiplayer -> MusicScene.CHASE
            AppDestination.Title, AppDestination.MainMenu -> MusicScene.HUB
            else -> MusicScene.HUB
        })
    }
    if(showAudioSettings) AlertDialog(
        onDismissRequest={showAudioSettings=false},
        title={Text("Audio mix")},
        text={Column {
            Text("Music: ${(musicLevel*100).toInt()}%")
            Slider(value=musicLevel,onValueChange={musicLevel=it;soundEngine.setVolumes(musicLevel,sfxLevel)})
            Text("Sound effects: ${(sfxLevel*100).toInt()}%")
            Slider(value=sfxLevel,onValueChange={sfxLevel=it;soundEngine.setVolumes(musicLevel,sfxLevel)})
        }},
        confirmButton={Button(onClick={showAudioSettings=false}) {Text("Done")}}
    )

    fun exitStage(stage: StageConfig): AppDestination = stage.customStudioBlocks?.let { blocks ->
        AppDestination.CartoonStudio(StudioLevel.encode(StudioLevel.Layout(stage.biome, blocks)))
    } ?: AppDestination.Hub

    BackHandler(enabled = destination !is AppDestination.Title) {
        val active = destination
        destination = when {
            active is AppDestination.MainMenu -> AppDestination.Title
            active is AppDestination.StagePlay -> exitStage(active.stage)
            active is AppDestination.Hub -> AppDestination.MainMenu
            else -> AppDestination.MainMenu
        }
    }

    when (val current = destination) {
        is AppDestination.Title -> {
            TitleScreen(
                onStart = {
                    soundEngine.playBoing()
                    destination = AppDestination.MainMenu
                }
            )
        }
        is AppDestination.MainMenu -> {
            MainMenuScreen(
                onStoryMode = {
                    soundEngine.play(AudioCue.SWITCH)
                    destination = AppDestination.NextGen3DCity
                },
                onFreePlay = {
                    soundEngine.playJump()
                    destination = AppDestination.Hub
                },
                onMultiplayer = {
                    soundEngine.playBoing()
                    destination = AppDestination.Multiplayer
                },
                onSettings = { showAudioSettings = true }
            )
        }
        is AppDestination.Hub -> {
            HomeHubScreen(
                profile = profile,
                onSelectStage = { stage ->
                    Log.i("BobsBunnyDiorama", "StagePlay navigation requested: " + stage.code)
                    soundEngine.playJump()
                    destination = AppDestination.StagePlay(stage)
                },
                onOpenCityLife = {
                    soundEngine.playCarrotPickup(isGolden = true)
                    destination = AppDestination.CityLife
                },
                onOpenCartoonStudio = {
                    soundEngine.playVictoryFanfare()
                    destination = AppDestination.CartoonStudio()
                },
                onOpenSwagShop = {
                    soundEngine.playCarrotPickup()
                    destination = AppDestination.SwagShop
                },
                onOpenMultiplayer = {
                    soundEngine.playBoing()
                    destination = AppDestination.Multiplayer
                },
                onOpenMasterRoadmap = {
                    soundEngine.playCarrotPickup(isGolden = true)
                    destination = AppDestination.MasterRoadmap
                },
                onOpenNextGen3DCity = {
                    soundEngine.play(AudioCue.SWITCH)
                    destination = AppDestination.NextGen3DCity
                },
                onOpenAudioSettings = { showAudioSettings=true }
            )
        }
        is AppDestination.StagePlay -> {
            GamePlayScreen(
                stageConfig = current.stage,
                profile = profile,
                soundEngine = soundEngine,
                onSelectBobSkin = repository::selectBobSkin,
                onStageCompleted = { carrots, shards, stars, clearTimeSec ->
                    if (current.stage.customStudioBlocks != null) {
                        // A player-authored play test cannot mint progression rewards.
                    } else if (current.stage.id <= 20) {
                        repository.recordStageClear(
                            stageId = current.stage.id,
                            carrotsEarned = carrots,
                            shardsEarned = shards,
                            starsEarned = stars,
                            clearTimeSeconds = clearTimeSec
                        )
                    } else {
                        repository.addCarrotsAndShards(carrots = carrots, shards = shards)
                    }
                },
                onExitToMenu = {
                    destination = exitStage(current.stage)
                }
            )
        }
        is AppDestination.CityLife -> {
            CarrotCityLifeScreen(
                profile = profile,
                onSelectHero = { hero ->
                    soundEngine.playVictoryFanfare()
                    repository.selectHero(hero)
                },
                onSelectMutator = { mutator ->
                    soundEngine.playCarrotPickup(isGolden = true)
                    repository.selectWeatherMutator(mutator)
                },
                onClaimQuest = { questId, carrots, shards ->
                    val ok = repository.claimCityQuest(questId, carrots, shards)
                    if (ok) soundEngine.playVictoryFanfare() else soundEngine.playBonk()
                    ok
                },
                onWarpToStage = { stage ->
                    soundEngine.playBoing()
                    destination = AppDestination.StagePlay(stage)
                },
                onBack = { destination = AppDestination.Hub }
            )
        }
        is AppDestination.CartoonStudio -> {
            CartoonStudioScreen(
                profile = profile,
                initialDraftCode = current.draftCode,
                onSaveStudioCode = { code ->
                    val saved = repository.saveCustomStudioCode(code)
                    if (saved) soundEngine.playCarrotPickup(isGolden = true) else soundEngine.playBonk()
                    saved
                },
                onPlayCustomStage = { customStage ->
                    soundEngine.playVictoryFanfare()
                    destination = AppDestination.StagePlay(customStage)
                },
                onBack = { destination = AppDestination.Hub }
            )
        }
        is AppDestination.SwagShop -> {
            SwagShopScreen(
                profile = profile,
                onBuyOrEquip = { itemId, categoryName, cost ->
                    val ok = repository.purchaseOrEquipItem(itemId, categoryName, cost)
                    if (ok) soundEngine.playCarrotPickup(isGolden = true) else soundEngine.playBonk()
                    ok
                },
                onBack = { destination = AppDestination.Hub }
            )
        }
        is AppDestination.Multiplayer -> {
            AsymmetricMultiplayerScreen(
                soundEngine = soundEngine,
                onMatchReward = { carrots, won ->
                    repository.addCarrotsAndShards(carrots = carrots, shards = if (won) 1 else 0, mpWin = won)
                },
                onBack = { destination = AppDestination.Hub }
            )
        }
        is AppDestination.MasterRoadmap -> {
            MasterRoadmapScreen(
                profile = profile,
                onBack = { destination = AppDestination.Hub }
            )
        }
        is AppDestination.NextGen3DCity -> {
            NextGenVerticalSliceScreen(
                profile = profile,
                soundEngine = soundEngine,
                onSelectBobSkin = repository::selectBobSkin,
                onSelectBobGraphicsQuality = repository::selectBobGraphicsQuality,
                onSaveCityProgress = { carrots, shards, talkedNpcs ->
                    repository.recordCityProgress(carrots, shards, talkedNpcs)
                },
                onSaveCourtMatch = { matchId, won, carrots, shards ->
                    repository.recordCosmicCourtMatch(matchId, won, carrots, shards)
                },
                onExitToHub = { destination = AppDestination.MainMenu }
            )
        }
    }
}
