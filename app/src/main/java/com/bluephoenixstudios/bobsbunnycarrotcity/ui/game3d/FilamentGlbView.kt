package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import android.content.Context
import android.util.Log
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Skybox
import com.google.android.filament.View as FilamentView
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer

private object FilamentRuntime {
    @Volatile
    private var initialized = false

    @Synchronized
    fun ensureInitialized() {
        if (!initialized) {
            Utils.init()
            initialized = true
        }
    }
}

/**
 * Real Google Filament glTF 2.0 / GLB skinned character viewer for packaged
 * assets in `assets/models/` with live animation clip selection.
 */
@Composable
internal fun FilamentGlbView(
    assetPath: String,
    modifier: Modifier = Modifier,
    animationClip: CityCharacterClip = CityCharacterClip("idle", loop = true),
    description: String = "3D GLB Model"
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember(assetPath) { mutableStateOf("Loading GLB…") }
    var preview by remember(assetPath) { mutableStateOf<FilamentTextureHost?>(null) }

    DisposableEffect(lifecycleOwner, preview) {
        val active = preview
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> active?.startRendering()
                Lifecycle.Event.ON_PAUSE -> active?.stopRendering()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            active?.startRendering()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            active?.stopRendering()
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFF0E1428))
            .semantics { contentDescription = description }
    ) {
        key(assetPath) {
            AndroidView(
                factory = { ctx ->
                    FilamentTextureHost(ctx, assetPath, animationClip) { next ->
                        status = next
                    }.also { preview = it }
                },
                modifier = Modifier.fillMaxSize(),
                update = { it.setAnimationClip(animationClip) }
            )
        }
        Text(
            text = status,
            color = Color(0xFF80DEEA),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
        )
    }
}

private class FilamentTextureHost(
    context: Context,
    private val assetPath: String,
    initialAnimationClip: CityCharacterClip,
    private val onStatus: (String) -> Unit
) : TextureView(context) {

    private var modelViewer: ModelViewer? = null
    private var clip = initialAnimationClip
    private var clipNames = emptyList<String>()
    private val playback = CityClipPlayback()
    private var running = false
    private val startTimeNanos = System.nanoTime()

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val mv = modelViewer
            if (mv != null) {
                val animator = mv.animator
                if (animator != null && animator.animationCount > 0) {
                    resolveCityClipIndex(clipNames, clip.name)?.let { idx ->
                        val elapsed = (frameTimeNanos - startTimeNanos) / 1_000_000_000.0f
                        val resolved = if (clipNames[idx] == clip.name) clip else CityCharacterClip("idle", loop = true)
                        animator.applyAnimation(idx, playback.sample(resolved, elapsed, animator.getAnimationDuration(idx)))
                        animator.updateBoneMatrices()
                    }
                }
                mv.render(frameTimeNanos)
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        isOpaque = false
        runCatching {
            FilamentRuntime.ensureInitialized()
            val viewer = ModelViewer(this)
            FilamentLightingHelper.installCartoonPbrLighting(
                engine = viewer.engine,
                scene = viewer.scene,
                view = viewer.view,
                skyR = 0.08f,
                skyG = 0.14f,
                skyB = 0.28f
            )
            viewer.view.blendMode = FilamentView.BlendMode.OPAQUE
            val bytes = context.assets.open(assetPath).use { it.readBytes() }
            viewer.loadModelGlb(ByteBuffer.wrap(bytes))
            viewer.transformToUnitCube()
            modelViewer = viewer
            clipNames = viewer.animator?.let { animator ->
                List(animator.animationCount) { animator.getAnimationName(it) }
            }.orEmpty()
            onStatus("GLB Live (${clipNames.size} clips)")
        }.onFailure { err ->
            Log.e("FilamentGlbView", "Failed to load $assetPath", err)
            onStatus("GLB Fallback: ${err.javaClass.simpleName}")
        }
    }

    fun setAnimationClip(next: CityCharacterClip) {
        clip = next
    }

    fun startRendering() {
        if (!running) {
            running = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun stopRendering() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    override fun onDetachedFromWindow() {
        stopRendering()
        super.onDetachedFromWindow()
    }
}
