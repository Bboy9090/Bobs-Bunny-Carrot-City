package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.google.android.filament.Engine
import com.google.android.filament.gltfio.FilamentInstance

/**
 * Created before releaseSourceData. Bind only renderables whose complete named
 * target contract matches both approved Bob skins. Legacy actors with absent or
 * different expression shapes are never assigned arbitrary morph indices.
 */
internal class FilamentBobFace(engine: Engine, instance: FilamentInstance) {
    private val manager = engine.renderableManager
    private data class Binding(val renderable: Int, val names: List<String>, val weights: FloatArray)
    private val bindings = instance.entities.toList().mapNotNull { entity ->
        val renderable = manager.getInstance(entity)
        if (renderable == 0) return@mapNotNull null
        val count = manager.getMorphTargetCount(renderable)
        if (count != bobFaceNames.size) return@mapNotNull null
        val names = instance.asset.getMorphTargetNames(entity)?.toList() ?: return@mapNotNull null
        if (!isBobFaceContract(names, count)) return@mapNotNull null
        Binding(renderable, names, FloatArray(count))
    }
    val hasBindings: Boolean get() = bindings.isNotEmpty()
    private var lastTime: Float? = null

    /** Apply after skeletal sampling; reused arrays avoid per-frame vertex or texture allocations. */
    fun apply(clip: String, seconds: Float) {
        if (bindings.isEmpty()) return
        val previous = lastTime
        val dt = previous?.let { (seconds - it).coerceAtLeast(0f) }
        lastTime = seconds
        for (binding in bindings) {
            for (i in binding.names.indices) {
                val target = bobFaceWeight(clip, binding.names[i])
                binding.weights[i] = if (dt == null || seconds < previous) target
                    else smoothFaceWeight(binding.weights[i], target, dt)
            }
            manager.setMorphWeights(binding.renderable, binding.weights, 0)
        }
    }
}
