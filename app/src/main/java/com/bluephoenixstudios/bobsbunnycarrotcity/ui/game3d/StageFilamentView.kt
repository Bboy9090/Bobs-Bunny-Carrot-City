package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import android.content.Context
import android.opengl.Matrix
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bluephoenixstudios.bobsbunnycarrotcity.game.LevelBuilder
import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlatformKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageBiomeSkyRgb
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageEnemyHeight
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageEnemyModelPath
import com.google.android.filament.*
import com.google.android.filament.View as FilamentView
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.*
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

internal const val STAGE_WORLD_SCALE = .01f
internal fun stageWorldY(y: Float) = (LevelBuilder.GROUND_Y-y)*STAGE_WORLD_SCALE
internal fun stageClip(f: DioramaFrameSnapshot) = when {
    f.trollDashTimer > 0f -> CityCharacterClip("dash_slam")
    f.isHelicopterGliding -> CityCharacterClip("fall_glide", true)
    f.isBurrowing -> CityCharacterClip("ability_cast", true)
    !f.isGrounded -> if (f.playerVy < 0f) CityCharacterClip("jump") else CityCharacterClip("fall", true)
    abs(f.playerVx) > 1f -> CityCharacterClip("run", true)
    else -> CityCharacterClip("idle", true)
}

/** The platforming simulation remains authoritative. Filament renders its actual
 * immutable snapshot, with the same GLB selected for City/Court. */
@Composable
internal fun StageFilamentView(frames: DioramaFrameBridge, bobPath: String, paused: Boolean,
                               budgetPath: String = bobPath, onUnavailable: (String) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current
    val currentFailure by rememberUpdatedState(onUnavailable)
    var host by remember(frames, bobPath, budgetPath) { mutableStateOf<StageFilamentHost?>(null) }
    var ready by remember(frames, bobPath, budgetPath) { mutableStateOf(false) }
    DisposableEffect(lifecycle, host, paused) {
        val active = host
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !paused) active?.start()
            if (event == Lifecycle.Event.ON_PAUSE) active?.stop()
        }
        lifecycle.lifecycle.addObserver(observer)
        if (lifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            if (!paused || !ready) active?.start() else active?.stop()
        }
        onDispose { lifecycle.lifecycle.removeObserver(observer); active?.stop() }
    }
    DisposableEffect(frames, bobPath, budgetPath) { onDispose { host?.destroy() } }
    Box(Modifier.fillMaxSize()) {
        key(frames, bobPath, budgetPath) {
            AndroidView(factory = { context ->
                StageFilamentHost(context, frames, bobPath, budgetPath, { ready = true }, currentFailure).also { host = it }
            }, modifier = Modifier.fillMaxSize().testTag("stage_filament_surface"))
        }
        if (!ready) Box(Modifier.fillMaxSize().background(Color(0xFF17243A)).testTag("diorama_loading_overlay"), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color(0xFFFFC928))
        }
    }
    LaunchedEffect(host, ready, paused) { if (ready && paused) host?.stop() }
    LaunchedEffect(host, ready) { if (host != null && !ready) { delay(15_000); currentFailure("Stage Filament did not submit its first frame") } }
}

internal data class StagePresentedActor(val modelPath: String, val attempt: DioramaFrameBridge, val frame: DioramaFrameSnapshot)

internal class StageFilamentHost(context: Context, private val frames: DioramaFrameBridge,
                                 private val bobPath: String, private val budgetPath: String, private val ready: () -> Unit,
                                 private val failed: (String) -> Unit) : SurfaceView(context) {
    companion object { val completedFirstFrames = AtomicInteger(0) }
    private data class Actor(val instance: FilamentInstance, val scale: Float, val minY: Float,
                             val playback: CityClipPlayback = CityClipPlayback(), var visible: Boolean = false,
                             val face: FilamentBobFace? = null,
                             val transformGate: TransformChangeGate = TransformChangeGate()) {
        val clipNames by lazy { val a=instance.animator; List(a.animationCount) { a.getAnimationName(it) } }
    }
    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val view: FilamentView
    private val camera: Camera
    private val provider: UbershaderProvider
    private val loader: AssetLoader
    private val resources: ResourceLoader
    private val lights: List<Int>
    private val helper: UiHelper
    private var swap: SwapChain?=null
    private val assets=mutableListOf<FilamentAsset>()
    private var terrain: FilamentAsset?=null
    private var layout: List<DioramaPlatform> = emptyList()
    private var bob: Actor?=null
    private var carrots: List<Actor> = emptyList()
    private var powers: Map<Int,Actor> = emptyMap()
    private var enemies: Map<EnemyKind,List<Actor>> = emptyMap()
    private val enemyDrawCounts = HashMap<EnemyKind, Int>()
    private val background=mutableListOf<Actor>()
    private var goal: Actor?=null
    private val matrix=FloatArray(16)
    private var running=false
    private var destroyed=false
    private var submitted=false
    private var lastPresentedFrame: DioramaFrameSnapshot? = null
    private var loadError: String?=null
    private var gameSeconds=0f
    private val telemetry=NativeFrameWindow(context,"stage")
    private var lastFrameNanos=0L
    private var camX=frames.snapshot().playerX*STAGE_WORLD_SCALE+1f
    private var camY=1.2f
    private val callback=object: Choreographer.FrameCallback {
        override fun doFrame(time: Long) {
            if (!running || destroyed) return
            try {
                draw(time)
            } catch (err: RuntimeException) {
                Log.e("StageFilament", "Stage frame failed", err); stop(); failed(err.message ?: "Native stage rendering failed"); return
            }
            if (running) Choreographer.getInstance().postFrameCallback(this)
        }
    }
    init {
        Utils.init()
        engine=createQualifiedFilamentEngine(context); telemetry.recordBackend(engine.backend); renderer=engine.createRenderer(); scene=engine.createScene(); view=engine.createView()
        camera=engine.createCamera(engine.entityManager.create()); view.scene=scene; view.camera=camera
        val initial = frames.snapshot()
        val sky = stageBiomeSkyRgb(initial.biome)
        lights = FilamentLightingHelper.installCartoonPbrLighting(engine, scene, view, sky.r, sky.g, sky.b, lowBudget = budgetPath.endsWith("_lod2.glb"))
        FilamentLightingHelper.applyModelBudget(view,budgetPath)
        provider=UbershaderProvider(engine); loader=AssetLoader(engine,provider,EntityManager.get()); resources=ResourceLoader(engine)
        // Model and instance pools are created once, they share mesh/texture storage.
        try {
            val stage=initial.stageData
            bob=pool(bytes(bobPath),1,1.72f,withFace=bobPath.contains("bobs_bunny_")).single()
            if (bobPath.contains("bobs_bunny_") && bob?.face?.hasBindings != true)
                Log.e("StageFilament", "Bob facial target contract unavailable: $bobPath")
            carrots=pool(FilamentProceduralGlb.createCarrotCollectibleGlb(),stage.carrots.size,shadows=false)
            powers=buildMap {
                stage.powerUps.withIndex().groupBy { it.value.type }.forEach { (type,items) ->
                    val actors=pool(FilamentProceduralGlb.createStagePowerGlb(type),items.size,shadows=false)
                    items.forEachIndexed { i,item -> put(item.index,actors[i]) }
                }
            }
            Log.i("StageFilament", "Enemy init: snapshot has ${stage.enemies.size} enemies, kinds=${stage.enemies.map { it.kind }.distinct()}")
            val enemyPlans = planStageEnemyPools(stage.enemies)
            Log.i("StageFilament", "Enemy plans: ${enemyPlans.joinToString { "${it.modelPath}(${it.totalInstances})" }}")
            enemies=buildMap {
                for (plan in enemyPlans) {
                    val buf = bytes(plan.modelPath)
                    Log.i("StageFilament", "Loading enemy GLB ${plan.modelPath}: ${buf.remaining()} bytes, kinds=${plan.kindCounts}")
                    val loaded = poolByKind(buf, plan.kindCounts)
                    Log.i("StageFilament", "Loaded enemy pool: ${loaded.entries.joinToString { "${it.key}=${it.value.size}" }}")
                    putAll(loaded)
                }
            }
            Log.i("StageFilament", "Enemy init complete: ${enemies.size} kinds, ${enemies.values.sumOf { it.size }} total actors")
            // This scenic forest is distinct from the collision terrain; use compact
            // batched tiles near the camera, never duplicate the whole city.
            val tiles=(stage.goalX*STAGE_WORLD_SCALE/24f).toInt()+2
            background.addAll(pool(FilamentProceduralGlb.createStageBackdropGlb(detailed=!budgetPath.endsWith("_lod2.glb")),tiles,shadows=false))
            background.forEachIndexed { i,a ->
                val x=(i-1)*24f
                if(abs(x+12f-camX)<27f)place(a,x,-.2f,-5.5f,0f,minAdjust=false)
            }
            goal=pool(FilamentProceduralGlb.createPortalPadGlb(),1).single()
            updateTerrain(stage.platforms)
        } catch (err: Exception) { Log.e("StageFilament", "Stage asset load failed",err); loadError=err.message ?: "Stage assets failed" }
        helper=UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
            renderCallback=object:UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) { swap?.let(engine::destroySwapChain); swap=engine.createSwapChain(surface) }
                override fun onDetachedFromSurface() { swap?.let(engine::destroySwapChain); swap=null }
                override fun onResized(width:Int,height:Int) { view.viewport=Viewport(0,0,width,height); camera.setProjection(42.0,width.toDouble()/height.coerceAtLeast(1),.15,240.0,Camera.Fov.VERTICAL) }
            }
            attachTo(this@StageFilamentHost)
        }
    }
    private fun bytes(path:String)=ByteBuffer.wrap(context.assets.open(path).use { it.readBytes() })
    private fun pool(buffer:ByteBuffer,count:Int,height:Float?=null,shadows:Boolean=true,withFace:Boolean=false):List<Actor> {
        if (count==0) return emptyList()
        val slots=arrayOfNulls<FilamentInstance>(count)
        // A single actor uses the same native asset/instance path as City, including
        // named morph metadata. Only true multi-actor pools require instancing.
        val asset=if(count==1) {
            val single=loader.createAsset(buffer) ?: error("Unable to create single stage GLB")
            slots[0]=single.instance
            single
        } else loader.createInstancedAsset(buffer,slots) ?: error("Unable to create pooled stage GLB")
        assets.add(asset); resources.loadResources(asset)
        val faces=slots.map { slot -> if(withFace) FilamentBobFace(engine,checkNotNull(slot)) else null }
        asset.releaseSourceData()
        if(!shadows)slots.forEach { it?.let { v -> FilamentLightingHelper.disableCastShadows(engine,v.entities) } }
        val box=asset.boundingBox; val h=(box.halfExtent[1]*2f).coerceAtLeast(.01f)
        val scale=height?.div(h) ?: 1f; val minY=(box.center[1]-box.halfExtent[1])*scale
        return slots.mapIndexed { i,slot -> Actor(checkNotNull(slot),scale,minY,face=faces[i]) }
    }
    private fun poolByKind(buffer:ByteBuffer,kindCounts:Map<EnemyKind,Int>,shadows:Boolean=true):Map<EnemyKind,List<Actor>> {
        val total=kindCounts.values.sum()
        if (total==0) return emptyMap()
        val slots=arrayOfNulls<FilamentInstance>(total)
        val asset=if(total==1) {
            val single=loader.createAsset(buffer) ?: error("Unable to create single enemy GLB")
            slots[0]=single.instance
            single
        } else loader.createInstancedAsset(buffer,slots) ?: error("Unable to create shared enemy GLB pool")
        assets.add(asset); resources.loadResources(asset)
        asset.releaseSourceData()
        if(!shadows)slots.forEach { it?.let { v -> FilamentLightingHelper.disableCastShadows(engine,v.entities) } }
        val box=asset.boundingBox; val h=(box.halfExtent[1]*2f).coerceAtLeast(.01f)
        val baseMinY=box.center[1]-box.halfExtent[1]
        var cursor=0
        return buildMap {
            for ((kind,count) in kindCounts) {
                val scale=stageEnemyHeight(kind)/h
                val minY=baseMinY*scale
                val group=List(count) { Actor(checkNotNull(slots[cursor++]),scale,minY) }
                put(kind,group)
            }
        }
    }
    private fun visible(actor:Actor,next:Boolean) {
        if(actor.visible==next)return
        if(next)scene.addEntities(actor.instance.entities) else scene.removeEntities(actor.instance.entities)
        actor.visible=next
    }
    private fun place(a:Actor,x:Float,y:Float,z:Float,yaw:Float,scale:Float=1f,scaleY:Float=1f,minAdjust:Boolean=true,pitch:Float=0f) {
        if(a.transformGate.changed(x,y,z,yaw,scale,scaleY,pitch)) {
            val inst=engine.transformManager.getInstance(a.instance.root); if(inst==0)return
            Matrix.setIdentityM(matrix,0); Matrix.translateM(matrix,0,x,y-(if(minAdjust)a.minY*scale*scaleY else 0f),z)
            Matrix.rotateM(matrix,0,yaw,0f,1f,0f); if(pitch!=0f) Matrix.rotateM(matrix,0,pitch,1f,0f,0f)
            val s=a.scale*scale; Matrix.scaleM(matrix,0,s,s*scaleY,s); engine.transformManager.setTransform(inst,matrix)
        }
        visible(a,true)
    }
    private fun animate(a:Actor,clip:CityCharacterClip,phase:Float?=null) {
        val an=a.instance.animator; val i=resolveCityClipIndex(a.clipNames,clip.name) ?: return
        val actual=if(a.clipNames[i]==clip.name) clip else CityCharacterClip("idle",true)
        an.applyAnimation(i,a.playback.sample(actual,gameSeconds,an.getAnimationDuration(i),phase)); an.updateBoneMatrices()
        a.face?.apply(actual.name,gameSeconds)
    }
    private fun updateTerrain(next:List<DioramaPlatform>) {
        if(terrain!=null && next==layout) return
        val asset=loader.createAsset(FilamentProceduralGlb.createStageTerrainGlb(next)) ?: error("Stage terrain load failed")
        assets.add(asset); resources.loadResources(asset); asset.releaseSourceData()
        FilamentLightingHelper.disableCastShadows(engine,asset.entities)
        scene.addEntities(asset.entities)
        terrain?.let { scene.removeEntities(it.entities); loader.destroyAsset(it); assets.remove(it) }
        terrain=asset; layout=next
    }
    private fun draw(time:Long) {
        val dt=if(lastFrameNanos==0L)1f/60f else ((time-lastFrameNanos)/1_000_000_000f).coerceIn(0f,.25f)
        lastFrameNanos=time
        val error=loadError; if(error!=null) { stop(); failed(error); return }
        val f=frames.snapshot()
        updateTerrain(f.stageData.platforms)
        val sc=swap ?: return
        if(!helper.isReadyToRender || !renderer.beginFrame(sc,time)) return
        try {
        gameSeconds=f.stageTimeSeconds
        val px=f.playerX*STAGE_WORLD_SCALE; val py=stageWorldY(f.playerY)
        val targetX=(px + (if(f.facingRight) 1.2f else -1.2f)).coerceAtLeast(1.7f)
        camX=DioramaCameraSmoothing.approach(camX,targetX,8f,dt); camY=DioramaCameraSmoothing.approach(camY,(py*.50f+1.15f).coerceIn(.9f,4.5f),7f,dt)
        val shake=sin(gameSeconds*60f)*.045f*stageImpactStrength(f.screenShakeTimer,f.screenShakeIntensity,android.animation.ValueAnimator.areAnimatorsEnabled())
        camera.lookAt((camX+shake).toDouble(),(camY+1.4f).toDouble(),9.2,(camX+shake).toDouble(),camY.toDouble(),0.0,0.0,1.0,0.0)
        background.forEachIndexed { i,a ->
            val x=(i-1)*24f
            if(abs(x+12f-camX)<27f) { if(!a.visible)place(a,x,-.2f,-5.5f,0f,minAdjust=false) }
            else visible(a,false)
        }
        bob?.let { place(it,px,py,0f,if(f.facingRight) 65f else -65f,scaleY=if(f.isBurrowing).48f else f.squashStretchY.coerceIn(.55f,1.3f)); animate(it,stageClip(f),if(f.trollDashTimer>0f)actionPhase(f.trollDashTimer,f.specialDuration) else null) }
        f.stageData.carrots.forEachIndexed { i,c -> carrots.getOrNull(i)?.let { a -> val wx=c.x*STAGE_WORLD_SCALE; if(c.collected || !isStageActorInView(wx,camX))visible(a,false) else place(a,wx,stageWorldY(c.y)+sin(gameSeconds*4f+i)*.08f,0f,gameSeconds*110f,scale=if(c.isGoldenShard)1.35f else .65f,minAdjust=false) } }
        f.stageData.powerUps.forEachIndexed { i,p -> powers[i]?.let { a -> val wx=p.x*STAGE_WORLD_SCALE; if(p.collected || !isStageActorInView(wx,camX)) visible(a,false) else place(a,wx,stageWorldY(p.y),0f,gameSeconds*90f,minAdjust=false) } }
        enemyDrawCounts.clear()
        for (e in f.stageData.enemies) {
            val idx=enemyDrawCounts[e.kind] ?: 0
            enemyDrawCounts[e.kind]=idx+1
            val a=enemies[e.kind]?.getOrNull(idx) ?: continue
            val wx=e.x*STAGE_WORLD_SCALE
            if (!isStageActorInView(wx,camX)) visible(a,false)
            else {
                place(a,wx,stageWorldY(e.y),0f,if(e.vx<0f)-65f else 65f,
                    scaleY=if(e.isFlattenedAccordion).15f else 1f)
                animate(a,stageEnemyClip(e))
            }
        }
        for ((kind,pool) in enemies) {
            val used=enemyDrawCounts[kind] ?: 0
            for (i in used until pool.size) visible(pool[i],false)
        }
        goal?.let {
            val goalWorldX=f.stageData.goalX*STAGE_WORLD_SCALE
            if (!isStageActorInView(goalWorldX,camX,halfExtent=13f)) visible(it,false)
            else place(it,goalWorldX,0f,0f,gameSeconds*35f,scale=.45f,minAdjust=false)
        }
        renderer.render(view)
        } finally { renderer.endFrame() }
        lastPresentedFrame = f
        telemetry.submitted(view,bobPath)
        if(!submitted) { submitted=true; completedFirstFrames.incrementAndGet(); Log.i("StageFilament","Stage GLB frame submitted: "+bobPath+"; enemies in frame="+f.stageData.enemies.size+", loaded kinds="+enemies.size+", loaded actors="+enemies.values.sumOf { it.size }); ready() }
    }
    /** Read only on the UI thread; evidence belongs to this successfully submitted actor, not a requested skin. */
    internal fun presentedActor(): StagePresentedActor? {
        if (destroyed || !submitted || bob?.visible != true) return null
        return lastPresentedFrame?.let { StagePresentedActor(bobPath, frames, it) }
    }
    fun start(){ if(!running&&!destroyed){lastFrameNanos=0L;telemetry.reset();running=true;Choreographer.getInstance().postFrameCallback(callback)} }
    fun stop(){running=false;Choreographer.getInstance().removeFrameCallback(callback)}
    fun destroy(){ if(destroyed)return;destroyed=true;stop();helper.detach();swap?.let(engine::destroySwapChain);swap=null
        assets.forEach { scene.removeEntities(it.entities); loader.destroyAsset(it) };assets.clear()
        lights.forEach { scene.removeEntity(it);engine.destroyEntity(it) };scene.skybox?.let { scene.skybox=null;engine.destroySkybox(it) };scene.indirectLight?.let { scene.indirectLight=null;engine.destroyIndirectLight(it) }
        loader.destroy();resources.destroy();provider.destroyMaterials();provider.destroy();engine.destroyRenderer(renderer);engine.destroyView(view);engine.destroyScene(scene);engine.destroyCameraComponent(camera.entity);engine.destroy()
    }
    override fun onDetachedFromWindow(){stop();super.onDetachedFromWindow()}
}
