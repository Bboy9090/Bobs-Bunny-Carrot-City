package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import android.content.Context
import android.opengl.Matrix
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CityWorldCollision
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtTeam
import com.bluephoenixstudios.bobsbunnycarrotcity.model.CLOUD_RING_PATH
import com.bluephoenixstudios.bobsbunnycarrotcity.model.COSMIC_COURT_ARENA_PATH
import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.NEW_CARROT_CITY_WORLD_PATH
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import com.bluephoenixstudios.bobsbunnycarrotcity.model.SKY_DOME_PATH
import com.bluephoenixstudios.bobsbunnycarrotcity.model.cityNpcModelPath
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageEnemyModelPath
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageHeroModelPath
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View as FilamentView
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class VerticalSliceSceneMode {
    CARROT_CITY_OPEN_ZONE,
    COSMIC_COURT_2V2
}

private object NextGenFilamentInit {
    @Volatile
    private var done = false

    @Synchronized
    fun ensure() {
        if (!done) {
            Utils.init()
            done = true
        }
    }
}

@Composable
fun NextGen3DWorldView(
    sceneMode: VerticalSliceSceneMode,
    cityEngine: CarrotCityHubEngine,
    courtEngine: CosmicCourtEngine,
    bobModelPath: String = "models/characters/bobs_bunny_classic.glb",
    modifier: Modifier = Modifier,
    onBobModelError: (String?) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var hostRef by remember { mutableStateOf<NextGenFilamentHost?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> hostRef?.start()
                Lifecycle.Event.ON_PAUSE -> hostRef?.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            hostRef?.destroy()
        }
    }

    AndroidView(
        factory = { ctx ->
            NextGenFilamentHost(ctx, cityEngine, courtEngine, sceneMode, bobModelPath).also {
                hostRef = it
                it.start()
            }
        },
        update = {
            it.setSceneMode(sceneMode)
            onBobModelError(it.setBobModelPath(bobModelPath))
        },
        modifier = modifier.fillMaxSize()
    )
}

private class LoadedActor(
    val asset: FilamentAsset,
    val baseScale: Float,
    val minYOffset: Float,
    val instance: FilamentInstance = asset.instance,
    val face: FilamentBobFace? = null
) {
    var visible = false
    val transformGate = TransformChangeGate()
    var cityPlayback = CityClipPlayback()
    var courtPlayback = CityClipPlayback()
    val clipNames by lazy {
        val animator = instance.animator
        List(animator.animationCount) { animator.getAnimationName(it) }
    }
}

private class NextGenFilamentHost(
    context: Context,
    private val cityEngine: CarrotCityHubEngine,
    private val courtEngine: CosmicCourtEngine,
    initialMode: VerticalSliceSceneMode,
    private var bobModelPath: String = "models/characters/bobs_bunny_classic.glb"
) : SurfaceView(context) {

    @Volatile
    private var mode: VerticalSliceSceneMode = initialMode
    private var activeSceneApplied: VerticalSliceSceneMode? = null
    private var running = false
    private var lastFrameNanos = 0L
    private var elapsedRenderSeconds = 0f
    private var cityAnimationSeconds = 0f
    private var courtAnimationSeconds = 0f
    private var destroyed = false

    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val filamentView: FilamentView
    private val camera: Camera
    private val uiHelper: UiHelper
    private val materialProvider: UbershaderProvider
    private val assetLoader: AssetLoader
    private val resourceLoader: ResourceLoader
    private var swapChain: SwapChain? = null
    private val lightEntities: List<Int>

    // City assets
    private var cityWorld: LoadedActor? = null
    // One Bob actor shared by mutually exclusive city and court scenes.
    private var cityBob: LoadedActor? = null
    private var cityPartner: LoadedActor? = null
    private val cityEnemies = MutableList<LoadedActor?>(3) { null }
    private val cityCarrots = mutableListOf<LoadedActor>()
    private var cityPortal: LoadedActor? = null

    // Sky & cloud assets (shared across both scenes)
    private var preservedSkyDome: LoadedActor? = null
    private var cloudRing: LoadedActor? = null
    private val npcMarkers = mutableListOf<LoadedActor>()
    private var enemyTargetMarker: LoadedActor? = null
    private val impactTrackers=Array(cityEngine.enemies.size){CinematicCombatState.ImpactTracker()}
    private val impactBursts=mutableListOf<LoadedActor>()
    private val cameraLead=CinematicCombatState.CameraLead()
    private var lastCityRenderSeconds:Float?=null
    private var cityFrameCount = 0

    // Cosmic Court assets
    private var courtArena: LoadedActor? = null
    private var courtBall: LoadedActor? = null
    private val courtPlayers = linkedMapOf<String, LoadedActor>()
    private var lastBobRequest: String? = null
    private var bobModelError: String? = null
    private var loggedFrameKey: String? = null
    private val telemetry=NativeFrameWindow(context,"city-court")

    private val tempMat = FloatArray(16)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running || destroyed) return
            val dt = if (lastFrameNanos == 0L) 0f else
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, .25f)
            lastFrameNanos = frameTimeNanos
            elapsedRenderSeconds += dt
            if (mode == VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE) cityAnimationSeconds += dt
            else courtAnimationSeconds += dt
            val elapsedSec = elapsedRenderSeconds
            syncSceneMembership()
            val sc = swapChain
            if (sc != null && uiHelper.isReadyToRender && renderer.beginFrame(sc, frameTimeNanos)) {
                try {
                    updateSceneTransformsAndAnimations(elapsedSec)
                    renderer.render(filamentView)
                } finally { renderer.endFrame() }
                telemetry.submitted(filamentView,"${mode.name}:$bobModelPath")
                val key = "${mode.name}:$bobModelPath"
                if (cityBob != null && loggedFrameKey != key) {
                    Log.i("NextGen3DWorldView", "Bob frame submitted: $key")
                    loggedFrameKey = key
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        NextGenFilamentInit.ensure()
        engine = createQualifiedFilamentEngine(context)
        telemetry.recordBackend(engine.backend)
        renderer = engine.createRenderer()
        scene = engine.createScene()
        filamentView = engine.createView()
        camera = engine.createCamera(engine.entityManager.create())

        filamentView.scene = scene
        filamentView.camera = camera
        lightEntities = FilamentLightingHelper.installCartoonPbrLighting(engine, scene, filamentView, lowBudget=bobModelPath.endsWith("_lod2.glb"))
        FilamentLightingHelper.applyModelBudget(filamentView,bobModelPath)

        materialProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine)

        loadAllAssets(context)

        uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
            renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    swapChain?.let { engine.destroySwapChain(it) }
                    swapChain = engine.createSwapChain(surface)
                }

                override fun onDetachedFromSurface() {
                    swapChain?.let { engine.destroySwapChain(it) }
                    swapChain = null
                }

                override fun onResized(width: Int, height: Int) {
                    filamentView.viewport = Viewport(0, 0, width, height)
                    val aspect = width.toDouble() / max(1, height).toDouble()
                    camera.setProjection(45.0, aspect, 0.25, 350.0, Camera.Fov.VERTICAL)
                }
            }
            attachTo(this@NextGenFilamentHost)
        }
    }

    private fun loadGlbBuffer(
        buffer: ByteBuffer,
        targetHeight: Float? = null,
        targetSpan: Float? = null,
        groundAtZero: Boolean = false,
        withFace: Boolean = false
    ): LoadedActor? {
        var pendingAsset: FilamentAsset? = null
        return runCatching {
            val asset = assetLoader.createAsset(buffer) ?: return null
            pendingAsset = asset
            resourceLoader.loadResources(asset)
            val face = if (withFace) FilamentBobFace(engine, asset.instance) else null
            asset.releaseSourceData()
            val box = asset.boundingBox
            val half = box.halfExtent
            val center = box.center
            val h = (half[1] * 2f).coerceAtLeast(0.01f)
            val span = max(half[0] * 2f, half[2] * 2f).coerceAtLeast(0.01f)
            val scale = when {
                targetHeight != null -> targetHeight / h
                targetSpan != null -> targetSpan / span
                else -> 1.0f
            }
            val minY = if (groundAtZero) 0f else (center[1] - half[1]) * scale
            LoadedActor(asset, scale, -minY, face = face)
        }.onFailure {
            pendingAsset?.let { assetLoader.destroyAsset(it) }
            Log.e("NextGen3DWorldView", "Failed loading GLB asset", it)
        }.getOrNull()
    }

    private fun loadAssetFromAssets(
        context: Context,
        path: String,
        targetHeight: Float? = null,
        targetSpan: Float? = null,
        groundAtZero: Boolean = false,
        withFace: Boolean = false
    ): LoadedActor? {
        val bytes = runCatching { context.assets.open(path).use { it.readBytes() } }.getOrNull() ?: return null
        return loadGlbBuffer(
            ByteBuffer.wrap(bytes),
            targetHeight = targetHeight,
            targetSpan = targetSpan,
            groundAtZero = groundAtZero,
            withFace = withFace
        )
    }

    private fun loadInstancedGroup(buffer: ByteBuffer, count: Int, targetHeight: Float? = null,
                                    groundAtZero: Boolean = false): List<LoadedActor> {
        if(count <= 0) return emptyList()
        var pending: FilamentAsset? = null
        return runCatching {
            val slots = arrayOfNulls<FilamentInstance>(count)
            val asset = assetLoader.createInstancedAsset(buffer, slots)
                ?: error("Unable to create pooled City GLB")
            pending = asset
            resourceLoader.loadResources(asset)
            asset.releaseSourceData()
            val box=asset.boundingBox
            val height=(box.halfExtent[1]*2f).coerceAtLeast(.01f)
            val scale=targetHeight?.div(height) ?: 1f
            val minY=if(groundAtZero) 0f else (box.center[1]-box.halfExtent[1])*scale
            slots.map { LoadedActor(asset,scale,-minY,checkNotNull(it)) }
        }.onFailure {
            pending?.let(assetLoader::destroyAsset)
            Log.e("NextGen3DWorldView","Unable to load $count shared City instances",it)
        }.getOrElse { emptyList() }
    }

    private fun loadAllAssets(context: Context) {
        // Carrot City Open-Zone assets
        // Legacy static GLBs were authored with Y-up data before Blender glTF conversion.
        // Keep authored units/origin; placeLegacyWorld restores the engine basis.
        cityWorld = loadAssetFromAssets(context, NEW_CARROT_CITY_WORLD_PATH, groundAtZero = true)
        cityBob = loadAssetFromAssets(
            context,
            bobModelPath,
            targetHeight = 2.0f,
            withFace = bobModelPath.contains("bobs_bunny_")
        )
        if (cityBob != null && cityBob?.face?.hasBindings != true)
            Log.e("NextGen3DWorldView", "Bob facial target contract unavailable: $bobModelPath")
        cityPartner = loadAssetFromAssets(context, stageHeroModelPath(PlayableHero.ROXY_SPARKS, bobModelPath), targetHeight = 1.95f)
        val slyPath = stageEnemyModelPath(EnemyKind.SLY_SCOUT)
        val slyBuffer=ByteBuffer.wrap(context.assets.open(slyPath).use { it.readBytes() })
        loadInstancedGroup(slyBuffer,2,targetHeight=2.05f).forEachIndexed { i,actor -> cityEnemies[i]=actor }
        cityEnemies[2]=loadAssetFromAssets(context,stageEnemyModelPath(EnemyKind.WRENCH_FOX),targetHeight=2.05f)
        cityCarrots += loadInstancedGroup(FilamentProceduralGlb.createCarrotCollectibleGlb(),cityEngine.collectibles.size)
        // NPC character models loaded from registry; target marker stays procedural.
        for (npc in cityEngine.npcs) {
            loadAssetFromAssets(context, cityNpcModelPath(npc.id), targetHeight = 1.6f)?.let { npcMarkers.add(it) }
        }
        cityPortal=loadGlbBuffer(FilamentProceduralGlb.createPortalPadGlb())
        enemyTargetMarker=loadGlbBuffer(FilamentProceduralGlb.createPortalPadGlb(),groundAtZero=true)
        impactBursts+=loadInstancedGroup(FilamentProceduralGlb.createCombatImpactGlb(),cityEngine.enemies.size,groundAtZero=true)

        // Sky & cloud assets (shared across both scenes)
        // The preserved sky_dome.glb exports a solid-white emissive material, not
        // its authored procedural gradient. Use the configured native skybox
        // explicitly until a verified textured dome is available.
        preservedSkyDome = loadAssetFromAssets(context, SKY_DOME_PATH, groundAtZero = true)
        Log.w("NextGen3DWorldView", "Unbaked legacy sky dome preserved but not drawn; using native skybox")
        cloudRing = loadAssetFromAssets(context, CLOUD_RING_PATH, groundAtZero = true)

        // Cosmic Court 2v2 assets
        courtArena = loadAssetFromAssets(context, COSMIC_COURT_ARENA_PATH, groundAtZero = true)
        courtBall = loadGlbBuffer(FilamentProceduralGlb.createBasketballGlb())
        // The modes are exclusive. Reuse existing actors and their separate
        // city/court playback clocks instead of allocating duplicate textures.
        cityPartner?.let { courtPlayers["partner"]=it }
        cityEnemies.getOrNull(0)?.let { courtPlayers["gravox"]=it }
        cityEnemies.getOrNull(2)?.let { courtPlayers["voltaris"]=it }
        (listOfNotNull(cityWorld,courtArena,cloudRing,cityPortal,courtBall,enemyTargetMarker)+cityCarrots+npcMarkers+impactBursts)
            .forEach { FilamentLightingHelper.disableCastShadows(engine,it.instance.entities) }
        Log.i("NextGen3DWorldView","City actors=${allLoadedActors().size}; shared GLB allocations=${allLoadedActors().map { it.asset }.distinct().size}")
        if (cityBob == null) {
            bobModelError = "Bob model failed to load"
            lastBobRequest = bobModelPath
        }
    }

    /** Load replacement first, then dispose the old shared actor. Both modes see the same asset. */
    fun setBobModelPath(next: String): String? {
        if (next == lastBobRequest) return bobModelError
        if (next == bobModelPath && cityBob != null) {
            lastBobRequest = next
            bobModelError = null
            return null
        }
        lastBobRequest = next
        val newCity = loadAssetFromAssets(
            context,
            next,
            targetHeight = 2.0f,
            withFace = next.contains("bobs_bunny_")
        )
        if (newCity == null) {
            bobModelError = "Bob model failed to load"
            Log.e("NextGen3DWorldView", "Could not switch Bob model: " + next)
            return bobModelError
        }
        cityBob?.let { old ->
            newCity.cityPlayback = old.cityPlayback
            newCity.courtPlayback = old.courtPlayback
            destroyActor(old)
        }
        cityBob = newCity
        if (newCity.face?.hasBindings != true)
            Log.e("NextGen3DWorldView", "Bob facial target contract unavailable: $next")
        Log.i("NextGen3DWorldView", "Bob asset switched: $next; one shared actor")
        bobModelPath = next
        FilamentLightingHelper.applyModelBudget(filamentView,next)
        telemetry.reset()
        bobModelError = null
        activeSceneApplied = null
        return null
    }

    private fun destroyActor(actor: LoadedActor) {
        setVisible(actor,false)
        assetLoader.destroyAsset(actor.asset)
    }

    fun setSceneMode(next: VerticalSliceSceneMode) {
        mode = next
    }

    fun start() {
        if (!running && !destroyed) {
            lastFrameNanos = 0L
            running = true
            telemetry.reset()
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        stop()
        uiHelper.detach()
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = null
        val actors=allLoadedActors()
        actors.forEach { setVisible(it,false) }
        actors.map { it.asset }.distinct().forEach(assetLoader::destroyAsset)
        lightEntities.forEach {
            scene.removeEntity(it)
            engine.destroyEntity(it)
        }
        assetLoader.destroy()
        resourceLoader.destroy()
        materialProvider.destroyMaterials()
        materialProvider.destroy()
        engine.destroyRenderer(renderer)
        engine.destroyView(filamentView)
        scene.skybox?.let { sky -> scene.skybox = null; engine.destroySkybox(sky) }
        scene.indirectLight?.let { light -> scene.indirectLight = null; engine.destroyIndirectLight(light) }
        engine.destroyScene(scene)
        engine.destroyCameraComponent(camera.entity)
        engine.destroy()
    }

    private fun allLoadedActors(): List<LoadedActor> = buildList {
        cityWorld?.let { add(it) }
        cityBob?.let { add(it) }
        cityPartner?.let { add(it) }
        addAll(cityEnemies.filterNotNull())
        addAll(cityCarrots)
        cityPortal?.let { add(it) }
        preservedSkyDome?.let { add(it) }
        cloudRing?.let { add(it) }
        addAll(npcMarkers)
        enemyTargetMarker?.let { add(it) }
        addAll(impactBursts)
        courtArena?.let { add(it) }
        courtBall?.let { add(it) }
        addAll(courtPlayers.values)
    }.distinct()

    private fun setVisible(actor: LoadedActor, visible: Boolean) {
        if(actor.visible==visible) return
        if(visible) scene.addEntities(actor.instance.entities) else scene.removeEntities(actor.instance.entities)
        actor.visible=visible
    }

    private fun syncSceneMembership() {
        if (activeSceneApplied == mode) return
        allLoadedActors().forEach { setVisible(it,false) }
        cloudRing?.let { setVisible(it,true) }
        when(mode) {
            VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE -> {
                listOfNotNull(cityWorld,cityBob,cityPartner,cityPortal).forEach { setVisible(it,true) }
                npcMarkers.forEach { setVisible(it,true) }
                cameraLead.reset();lastCityRenderSeconds=null
                cityEngine.enemies.forEachIndexed { i,e -> impactTrackers.getOrNull(i)?.reset(e.hp) }
                // Dynamic actors are added only by the update below when still active.
            }
            VerticalSliceSceneMode.COSMIC_COURT_2V2 -> {
                listOfNotNull(courtArena,courtBall,cityBob).forEach { setVisible(it,true) }
                courtPlayers.values.forEach { setVisible(it,true) }
            }
        }
        activeSceneApplied=mode
    }

    private fun updateSceneTransformsAndAnimations(elapsedSec: Float) {
        cloudRing?.let {
            val driftYaw = elapsedSec * 0.015f
            placeLegacyWorld(it, y = 0f, yawRad = driftYaw)
        }
        when (mode) {
            VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE -> updateCityScene(elapsedSec)
            VerticalSliceSceneMode.COSMIC_COURT_2V2 -> updateCourtScene(elapsedSec)
        }
    }

    private fun updateCityScene(elapsedSec: Float) {
        cityFrameCount++
        val camYaw = Math.toRadians(cityEngine.cameraYawDeg.toDouble()).toFloat()
        val camPitch = Math.toRadians(cityEngine.cameraPitchDeg.toDouble()).toFloat()
        val dist = 8.8f
        val eyeX = cityEngine.playerX - sin(camYaw) * cos(camPitch) * dist
        val eyeY = (cityEngine.playerY + 2.6f + sin(camPitch) * dist).coerceAtLeast(3.0f)
        val eyeZ = cityEngine.playerZ + cos(camYaw) * cos(camPitch) * dist
        val target=CityWorldCollision.Point(cityEngine.playerX,cityEngine.playerY+1.2f,cityEngine.playerZ)
        val eye=CityWorldCollision.cameraEye(target,CityWorldCollision.Point(eyeX,eyeY,eyeZ))
        val cameraDt=lastCityRenderSeconds?.let { (elapsedSec-it).coerceAtLeast(0f) } ?: 0f
        lastCityRenderSeconds=elapsedSec
        cameraLead.update(cityEngine.playerVx,cityEngine.playerVz,cameraDt)
        // Keep collision-resolved eye and input yaw intact. Only the aim leads actual motion.
        camera.lookAt(
            eye.x.toDouble(), eye.y.toDouble(), eye.z.toDouble(),
            (target.x+cameraLead.x).toDouble(),target.y.toDouble(),(target.z+cameraLead.z).toDouble(),
            0.0, 1.0, 0.0
        )

        cityWorld?.let { placeLegacyWorld(it, y = -0.05f) }

        // Only Bob and Roxy currently have loaded city actor slots. When Roxy is
        // selected, move the same models between the controlled and follower slots.
        val controllingRoxy = cityEngine.isControllingPartner &&
            cityEngine.activeHero == PlayableHero.ROXY_SPARKS && cityPartner != null
        val controlledActor = if (controllingRoxy) cityPartner else cityBob
        val followerActor = if (controllingRoxy) cityBob else cityPartner
        controlledActor?.let { actor ->
            val scaleY = if (cityEngine.isBurrowing) 0.45f else 1.0f
            val yawRad = Math.toRadians(cityEngine.facingYawDeg.toDouble()).toFloat()
            placeActor(actor, cityEngine.playerX, cityEngine.playerY, cityEngine.playerZ, yawRad, scaleY = scaleY)
            animateCityCharacter(actor, cityEngine.characterClip(), cityAnimationSeconds, phase = cityEngine.characterActionPhase())
        }

        followerActor?.let { actor ->
            val yaw = travelYaw(cityEngine.partnerVx,cityEngine.partnerVz,
                cityEngine.playerX-cityEngine.partnerX,cityEngine.playerZ-cityEngine.partnerZ)
            placeActor(actor, cityEngine.partnerX, cityEngine.partnerY, cityEngine.partnerZ, yaw)
            val followerClip = when {
                cityEngine.duoAnimationTimer > 0f -> CityCharacterClip("ability_cast")
                cityEngine.partnerAttackTimer > 0f -> CityCharacterClip("attack_2")
                cityEngine.partnerMoving -> CityCharacterClip("run", loop = true)
                else -> CityCharacterClip("idle", loop = true)
            }
            val inAction = cityEngine.duoAnimationTimer > 0f || cityEngine.partnerAttackTimer > 0f
            val phase = when {
                cityEngine.duoAnimationTimer > 0f -> actionPhase(cityEngine.duoAnimationTimer, .8f)
                cityEngine.partnerAttackTimer > 0f -> actionPhase(cityEngine.partnerAttackTimer, .45f)
                else -> null
            }
            if (inAction || cityFrameCount % 2 == 0) {
                animateCityCharacter(actor, followerClip, cityAnimationSeconds, phase = phase)
            }
        }

        cityEngine.enemies.forEachIndexed { idx, enemy ->
            val tracker=impactTrackers.getOrNull(idx)
            tracker?.observe(enemy.hp,elapsedSec,enemy.x,enemy.y+1.05f,enemy.z)
            impactBursts.getOrNull(idx)?.let { burst ->
                val pulse=if(bobModelPath.endsWith("_lod2.glb")) null else tracker?.sample(elapsedSec)
                setVisible(burst,pulse!=null)
                if(pulse!=null) placeActor(burst,pulse.x,pulse.y,pulse.z,camYaw+pulse.progress*.65f,scaleMult=pulse.scale)
            }
            val actor = cityEnemies.getOrNull(idx) ?: return@forEachIndexed
            if (enemy.defeated) {
                setVisible(actor,false)
            } else {
                val dx = cityEngine.playerX - enemy.x
                val dz = cityEngine.playerZ - enemy.z
                val distSq = dx * dx + dz * dz
                if (distSq > 20f * 20f) {
                    setVisible(actor, false)
                } else {
                    setVisible(actor,true)
                    val yaw = travelYaw(enemy.actualVx,0f, dx, dz)
                    placeActor(actor, enemy.x, enemy.y, enemy.z, yaw, scaleY = if (enemy.flattenedTimer > 0f) 0.38f else 1f)
                    val inCombat = enemy.attackWindup > 0f || enemy.attackFollowThrough > 0f || enemy.hitStunTimer > 0f
                    val clip=enemyCityClip(enemy,cityEngine.isDefeated)
                    val phase=when {
                        enemy.attackWindup>0f -> actionPhase(enemy.attackWindup+.25f,.65f)
                        enemy.attackFollowThrough>0f -> actionPhase(enemy.attackFollowThrough,.65f)
                        enemy.hitStunTimer>0f -> actionPhase(enemy.hitStunTimer,.75f)
                        else -> null
                    }
                    if (inCombat || cityFrameCount % 2 == 0) {
                        animateCityCharacter(actor,clip,cityAnimationSeconds,phase=phase)
                    }
                }
            }
        }

        cityEngine.collectibles.forEachIndexed { idx, col ->
            val actor = cityCarrots.getOrNull(idx) ?: return@forEachIndexed
            if (col.collected) {
                setVisible(actor,false)
            } else {
                val dx = cityEngine.playerX - col.x
                val dz = cityEngine.playerZ - col.z
                if (dx * dx + dz * dz > 14f * 14f) {
                    setVisible(actor, false)
                } else {
                    setVisible(actor,true)
                    val hoverY = col.y + sin(elapsedSec * 3.2f + idx) * 0.12f
                    placeActor(actor, col.x, hoverY, col.z, elapsedSec * 1.8f + idx,scaleMult=if(col.isGoldenShard)1.4f else 1f)
                }
            }
        }

        cityPortal?.let {
            placeActor(it, 14f, 0.02f, 8f, elapsedSec * 0.7f)
        }
        cityEngine.npcs.forEachIndexed { idx, npc ->
            npcMarkers.getOrNull(idx)?.let { actor ->
                val dx = cityEngine.playerX - npc.x
                val dz = cityEngine.playerZ - npc.z
                val distSq = dx * dx + dz * dz
                if (distSq > 15f * 15f) {
                    setVisible(actor, false)
                } else {
                    val facePlayer = travelYaw(0f, 0f, dx, dz)
                    placeActor(actor, npc.x, 0f, npc.z, facePlayer)
                    if (distSq < 8f * 8f && cityFrameCount % 3 == 0) {
                        animateCityCharacter(actor, CityCharacterClip("idle", true), cityAnimationSeconds)
                    }
                }
            }
        }
        enemyTargetMarker?.let { marker ->
            val target = cityEngine.nearestCombatTarget()
            if (target == null) setVisible(marker,false) else {
                setVisible(marker,true)
                placeActor(marker, target.x, 0.05f, target.z, 0f, scaleMult = 0.27f)
            }
        }
    }

    private fun updateCourtScene(elapsedSec: Float) {
        val focusX = (courtEngine.ballX * 0.35f).coerceIn(-6f, 6f)
        camera.lookAt(
            focusX.toDouble(), 10.5, 19.5,
            focusX.toDouble(), 1.6, 0.0,
            0.0, 1.0, 0.0
        )

        courtArena?.let { placeLegacyWorld(it) }
        courtBall?.let {
            placeActor(
                it,
                courtEngine.ballX,
                courtEngine.ballY.coerceAtLeast(0.25f),
                courtEngine.ballZ,
                elapsedSec * 4.5f
            )
        }

        courtEngine.players.forEach { p ->
            val actor = (if (p.id == "bob") cityBob else courtPlayers[p.id]) ?: return@forEach
            val action=p.poseAction
            val yaw=if(action!=null && p.ankleBrokenTimer<=0f)travelYaw(0f,0f,p.aimX,p.aimZ)
                else travelYaw(p.vx,p.vz,courtEngine.ballX-p.x,courtEngine.ballZ-p.z)
            placeActor(actor, p.x, p.y, p.z, yaw, scaleMult = if (p.id == "bob") 1.025f else 1f)
            val clip=selectCourtCharacterClip(p.y,p.ankleBrokenTimer>0f,p.vx,p.vz,action)
            val phase=if(p.ankleBrokenTimer>0f)actionPhase(p.ankleBrokenTimer,1.4f)
                else action?.let { actionPhase(p.poseRemaining,it.duration) }
            animateCityCharacter(actor,clip,courtAnimationSeconds,actor.courtPlayback,phase)
        }
    }

    // Inverse of the legacy Blender export basis (x, y, z) -> (x, z, -y).
    // Apply to static environments only: character and runtime procedural GLBs
    // already use the engine Y-up basis.
    private fun placeLegacyWorld(actor: LoadedActor, y: Float = 0f, yawRad: Float = 0f) {
        placeActor(actor, 0f, y, 0f, yawRad, pitchDegrees = 90f)
    }

    private fun placeActor(
        actor: LoadedActor,
        x: Float,
        y: Float,
        z: Float,
        yawRad: Float,
        scaleMult: Float = 1.0f,
        scaleY: Float = 1.0f,
        pitchDegrees: Float = 0f
    ) {
        val tm = engine.transformManager
        val inst = tm.getInstance(actor.instance.root)
        if (inst == 0 || !actor.transformGate.changed(x,y,z,yawRad,scaleMult,scaleY,pitchDegrees)) return
        Matrix.setIdentityM(tempMat, 0)
        Matrix.translateM(tempMat, 0, x, y + actor.minYOffset * scaleMult * scaleY, z)
        Matrix.rotateM(tempMat, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        if (pitchDegrees != 0f) Matrix.rotateM(tempMat, 0, pitchDegrees, 1f, 0f, 0f)
        val s = actor.baseScale * scaleMult
        Matrix.scaleM(tempMat, 0, s, s * scaleY, s)
        tm.setTransform(inst, tempMat)
    }

    private fun animateCityCharacter(
        actor: LoadedActor, clip: CityCharacterClip, elapsedSec: Float,
        playback: CityClipPlayback = actor.cityPlayback, phase: Float? = null
    ) {
        val animator = actor.instance.animator
        val idx = resolveCityClipIndex(actor.clipNames, clip.name) ?: return
        val resolved = if (actor.clipNames[idx] == clip.name) clip else CityCharacterClip("idle", loop = true)
        val time = playback.sample(resolved, elapsedSec, animator.getAnimationDuration(idx), phase)
        animator.applyAnimation(idx, time)
        animator.updateBoneMatrices()
        actor.face?.apply(resolved.name, elapsedSec)
    }

}
