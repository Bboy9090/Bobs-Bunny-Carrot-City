package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import android.content.Context
import android.opengl.Matrix
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtTeam
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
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
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var hostRef: NextGenFilamentHost? = remember { null }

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
        update = { it.setSceneMode(sceneMode) },
        modifier = modifier.fillMaxSize()
    )
}

private class LoadedActor(
    val asset: FilamentAsset,
    val baseScale: Float,
    val minYOffset: Float
) {
    val cityPlayback = CityClipPlayback()
    val clipNames by lazy {
        val animator = asset.instance.animator
        List(animator.animationCount) { animator.getAnimationName(it) }
    }
}

private class NextGenFilamentHost(
    context: Context,
    private val cityEngine: CarrotCityHubEngine,
    private val courtEngine: CosmicCourtEngine,
    initialMode: VerticalSliceSceneMode,
    private val bobModelPath: String = "models/characters/bobs_bunny_classic.glb"
) : TextureView(context) {

    @Volatile
    private var mode: VerticalSliceSceneMode = initialMode
    private var activeSceneApplied: VerticalSliceSceneMode? = null
    private var running = false
    private val startTimeNanos = System.nanoTime()

    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val filamentView: FilamentView
    private val camera: Camera
    private val uiHelper: UiHelper
    private val assetLoader: AssetLoader
    private val resourceLoader: ResourceLoader
    private var swapChain: SwapChain? = null
    private val lightEntities: List<Int>

    // City assets
    private var cityWorld: LoadedActor? = null
    private var cityBob: LoadedActor? = null
    private var cityPartner: LoadedActor? = null
    private val cityEnemies = mutableListOf<LoadedActor>()
    private val cityCarrots = mutableListOf<LoadedActor>()
    private var cityPortal: LoadedActor? = null

    // Sky & cloud assets (shared across both scenes)
    private var skyDome: LoadedActor? = null
    private var cloudRing: LoadedActor? = null

    // Cosmic Court assets
    private var courtArena: LoadedActor? = null
    private var courtBall: LoadedActor? = null
    private val courtPlayers = mutableListOf<LoadedActor>()

    private val tempMat = FloatArray(16)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val elapsedSec = (frameTimeNanos - startTimeNanos) / 1_000_000_000.0f
            syncSceneMembership()
            updateSceneTransformsAndAnimations(elapsedSec)
            val sc = swapChain
            if (sc != null && uiHelper.isReadyToRender && renderer.beginFrame(sc, frameTimeNanos)) {
                renderer.render(filamentView)
                renderer.endFrame()
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        NextGenFilamentInit.ensure()
        isOpaque = false
        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        filamentView = engine.createView()
        camera = engine.createCamera(engine.entityManager.create())

        filamentView.scene = scene
        filamentView.camera = camera
        lightEntities = FilamentLightingHelper.installCartoonPbrLighting(engine, scene, filamentView)

        assetLoader = AssetLoader(engine, UbershaderProvider(engine), EntityManager.get())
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
        groundAtZero: Boolean = false
    ): LoadedActor? {
        return runCatching {
            val asset = assetLoader.createAsset(buffer) ?: return null
            resourceLoader.loadResources(asset)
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
            LoadedActor(asset, scale, -minY)
        }.onFailure {
            Log.e("NextGen3DWorldView", "Failed loading GLB asset", it)
        }.getOrNull()
    }

    private fun loadAssetFromAssets(
        context: Context,
        path: String,
        targetHeight: Float? = null,
        targetSpan: Float? = null,
        groundAtZero: Boolean = false
    ): LoadedActor? {
        val bytes = runCatching { context.assets.open(path).use { it.readBytes() } }.getOrNull() ?: return null
        return loadGlbBuffer(
            ByteBuffer.wrap(bytes),
            targetHeight = targetHeight,
            targetSpan = targetSpan,
            groundAtZero = groundAtZero
        )
    }

    private fun loadAllAssets(context: Context) {
        // Carrot City Open-Zone assets
        cityWorld = loadAssetFromAssets(context, "models/worlds/world_01_new_carrot_city.glb", targetSpan = 56f, groundAtZero = true)
        cityBob = loadAssetFromAssets(context, bobModelPath, targetHeight = 2.0f)
        cityPartner = loadAssetFromAssets(context, "models/characters/roxy_sparks.glb", targetHeight = 1.95f)
        listOf(
            "models/villains/sly_scout_fox.glb",
            "models/villains/wrench_fox.glb",
            "models/villains/don_foxone.glb"
        ).forEach { path ->
            loadAssetFromAssets(context, path, targetHeight = 2.05f)?.let { cityEnemies += it }
        }
        repeat(cityEngine.collectibles.size) {
            loadGlbBuffer(FilamentProceduralGlb.createCarrotCollectibleGlb())?.let { cityCarrots += it }
        }
        cityPortal = loadGlbBuffer(FilamentProceduralGlb.createPortalPadGlb())

        // Sky & cloud assets (shared across both scenes)
        skyDome = loadAssetFromAssets(context, "models/sky/sky_dome.glb", targetSpan = 200f)
        cloudRing = loadAssetFromAssets(context, "models/sky/cloud_ring.glb", targetSpan = 120f)

        // Cosmic Court 2v2 assets
        courtArena = loadAssetFromAssets(context, "models/worlds/cosmic_court_arena.glb", targetSpan = 32f, groundAtZero = true)
        courtBall = loadGlbBuffer(FilamentProceduralGlb.createBasketballGlb())
        listOf(
            bobModelPath,
            "models/characters/roxy_sparks.glb",
            "models/villains/sly_scout_fox.glb",
            "models/villains/wrench_fox.glb"
        ).forEach { path ->
            loadAssetFromAssets(context, path, targetHeight = 2.05f)?.let { courtPlayers += it }
        }
    }

    fun setSceneMode(next: VerticalSliceSceneMode) {
        mode = next
    }

    fun start() {
        if (!running) {
            running = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    fun destroy() {
        stop()
        uiHelper.detach()
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = null
        allLoadedActors().forEach {
            scene.removeEntities(it.asset.entities)
            assetLoader.destroyAsset(it.asset)
        }
        lightEntities.forEach {
            scene.removeEntity(it)
            engine.destroyEntity(it)
        }
        assetLoader.destroy()
        resourceLoader.destroy()
        engine.destroyRenderer(renderer)
        engine.destroyView(filamentView)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(camera.entity)
        engine.destroy()
    }

    private fun allLoadedActors(): List<LoadedActor> = buildList {
        cityWorld?.let { add(it) }
        cityBob?.let { add(it) }
        cityPartner?.let { add(it) }
        addAll(cityEnemies)
        addAll(cityCarrots)
        cityPortal?.let { add(it) }
        skyDome?.let { add(it) }
        cloudRing?.let { add(it) }
        courtArena?.let { add(it) }
        courtBall?.let { add(it) }
        addAll(courtPlayers)
    }

    private fun syncSceneMembership() {
        if (activeSceneApplied == mode) return
        allLoadedActors().forEach { scene.removeEntities(it.asset.entities) }
        skyDome?.let { scene.addEntities(it.asset.entities) }
        cloudRing?.let { scene.addEntities(it.asset.entities) }
        when (mode) {
            VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE -> {
                cityWorld?.let { scene.addEntities(it.asset.entities) }
                cityBob?.let { scene.addEntities(it.asset.entities) }
                cityPartner?.let { scene.addEntities(it.asset.entities) }
                cityEnemies.forEach { scene.addEntities(it.asset.entities) }
                cityCarrots.forEach { scene.addEntities(it.asset.entities) }
                cityPortal?.let { scene.addEntities(it.asset.entities) }
            }
            VerticalSliceSceneMode.COSMIC_COURT_2V2 -> {
                courtArena?.let { scene.addEntities(it.asset.entities) }
                courtBall?.let { scene.addEntities(it.asset.entities) }
                courtPlayers.forEach { scene.addEntities(it.asset.entities) }
            }
        }
        activeSceneApplied = mode
    }

    private fun updateSceneTransformsAndAnimations(elapsedSec: Float) {
        skyDome?.let { placeActor(it, 0f, 0f, 0f, 0f) }
        cloudRing?.let {
            val driftYaw = elapsedSec * 0.015f
            placeActor(it, 0f, 30f, 0f, driftYaw)
        }
        when (mode) {
            VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE -> updateCityScene(elapsedSec)
            VerticalSliceSceneMode.COSMIC_COURT_2V2 -> updateCourtScene(elapsedSec)
        }
    }

    private fun updateCityScene(elapsedSec: Float) {
        val camYaw = Math.toRadians(cityEngine.cameraYawDeg.toDouble()).toFloat()
        val camPitch = Math.toRadians(cityEngine.cameraPitchDeg.toDouble()).toFloat()
        val dist = 13.5f
        val eyeX = cityEngine.playerX - sin(camYaw) * cos(camPitch) * dist
        val eyeY = (cityEngine.playerY + 2.6f + sin(camPitch) * dist).coerceAtLeast(3.0f)
        val eyeZ = cityEngine.playerZ + cos(camYaw) * cos(camPitch) * dist
        camera.lookAt(
            eyeX.toDouble(), eyeY.toDouble(), eyeZ.toDouble(),
            cityEngine.playerX.toDouble(), (cityEngine.playerY + 1.2f).toDouble(), cityEngine.playerZ.toDouble(),
            0.0, 1.0, 0.0
        )

        cityWorld?.let { placeActor(it, 0f, -0.05f, -12f, 0f, scaleMult = 1.0f) }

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
            animateCityCharacter(actor, cityEngine.characterClip(), elapsedSec)
        }

        followerActor?.let { actor ->
            val yaw = atan2(
                (cityEngine.playerX - cityEngine.partnerX).toDouble(),
                (cityEngine.playerZ - cityEngine.partnerZ).toDouble()
            ).toFloat()
            placeActor(actor, cityEngine.partnerX, cityEngine.partnerY, cityEngine.partnerZ, yaw)
            animateCityCharacter(actor, CityCharacterClip("idle", loop = true), elapsedSec)
        }

        cityEngine.enemies.forEachIndexed { idx, enemy ->
            val actor = cityEnemies.getOrNull(idx) ?: return@forEachIndexed
            if (enemy.defeated) {
                placeActor(actor, enemy.x, -8f, enemy.z, 0f, scaleMult = 0.01f)
            } else {
                val yaw = atan2(
                    (cityEngine.playerX - enemy.x).toDouble(),
                    (cityEngine.playerZ - enemy.z).toDouble()
                ).toFloat()
                placeActor(actor, enemy.x, 0f, enemy.z, yaw)
                animateActor(actor, 12, elapsedSec + idx * 0.4f)
            }
        }

        cityEngine.collectibles.forEachIndexed { idx, col ->
            val actor = cityCarrots.getOrNull(idx) ?: return@forEachIndexed
            if (col.collected) {
                placeActor(actor, col.x, -8f, col.z, 0f, scaleMult = 0.01f)
            } else {
                val hoverY = 0.7f + sin(elapsedSec * 3.2f + idx) * 0.18f
                placeActor(actor, col.x, hoverY, col.z, elapsedSec * 1.8f + idx)
            }
        }

        cityPortal?.let {
            placeActor(it, 14.5f, 0.02f, 8.5f, elapsedSec * 0.7f)
        }
    }

    private fun updateCourtScene(elapsedSec: Float) {
        val focusX = (courtEngine.ballX * 0.35f).coerceIn(-6f, 6f)
        camera.lookAt(
            focusX.toDouble(), 10.5, 19.5,
            focusX.toDouble(), 1.6, 0.0,
            0.0, 1.0, 0.0
        )

        courtArena?.let { placeActor(it, 0f, 0f, 0f, 0f) }
        courtBall?.let {
            placeActor(
                it,
                courtEngine.ballX,
                courtEngine.ballY.coerceAtLeast(0.25f),
                courtEngine.ballZ,
                elapsedSec * 4.5f
            )
        }

        val teamOrder = courtEngine.players.sortedBy { if (it.team == CourtTeam.RENEGADES) 0 else 1 }
        teamOrder.forEachIndexed { idx, p ->
            val actor = courtPlayers.getOrNull(idx) ?: return@forEachIndexed
            val yaw = atan2(
                (courtEngine.ballX - p.x).toDouble(),
                (courtEngine.ballZ - p.z).toDouble()
            ).toFloat()
            placeActor(actor, p.x, p.y, p.z, yaw)
            val clip = when {
                p.y > 0.25f -> 11
                courtEngine.ballOwnerId == p.id -> 16
                else -> 10
            }
            animateActor(actor, clip, elapsedSec + idx * 0.25f)
        }
    }

    private fun placeActor(
        actor: LoadedActor,
        x: Float,
        y: Float,
        z: Float,
        yawRad: Float,
        scaleMult: Float = 1.0f,
        scaleY: Float = 1.0f
    ) {
        val tm = engine.transformManager
        val inst = tm.getInstance(actor.asset.root)
        if (inst == 0) return
        Matrix.setIdentityM(tempMat, 0)
        Matrix.translateM(tempMat, 0, x, y + actor.minYOffset * scaleMult * scaleY, z)
        Matrix.rotateM(tempMat, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        val s = actor.baseScale * scaleMult
        Matrix.scaleM(tempMat, 0, s, s * scaleY, s)
        tm.setTransform(inst, tempMat)
    }

    private fun animateCityCharacter(actor: LoadedActor, clip: CityCharacterClip, elapsedSec: Float) {
        val animator = actor.asset.instance.animator
        val idx = resolveCityClipIndex(actor.clipNames, clip.name) ?: return
        val resolved = if (actor.clipNames[idx] == clip.name) clip else CityCharacterClip("idle", loop = true)
        val time = actor.cityPlayback.sample(resolved, elapsedSec, animator.getAnimationDuration(idx))
        animator.applyAnimation(idx, time)
        animator.updateBoneMatrices()
    }

    private fun animateActor(actor: LoadedActor, clipIndex: Int, elapsedSec: Float) {
        val animator = actor.asset.instance.animator
        if (animator.animationCount <= 0) return
        val idx = clipIndex.coerceIn(0, animator.animationCount - 1)
        val dur = animator.getAnimationDuration(idx).coerceAtLeast(0.1f)
        animator.applyAnimation(idx, elapsedSec % dur)
        animator.updateBoneMatrices()
    }
}
