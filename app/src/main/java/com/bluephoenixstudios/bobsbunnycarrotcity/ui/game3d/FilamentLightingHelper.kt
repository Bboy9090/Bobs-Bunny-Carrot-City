package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.Texture
import com.google.android.filament.ToneMapper
import com.google.android.filament.View as FilamentView
import java.nio.ByteBuffer

/**
 * Shared Switch-2 / console-tier Filament PBR lighting pipeline:
 * - Procedural twilight-gold gradient Cubemap for both Skybox and IBL reflections
 * - 3-band spherical harmonic diffuse irradiance
 * - 2048px cascaded directional sunlight + cool rim light
 * - SSAO contact shadows, 4x MSAA, FXAA, Bloom, and ACES filmic tone mapping
 */
internal object FilamentLightingHelper {

    fun installCartoonPbrLighting(
        engine: Engine,
        scene: Scene,
        view: FilamentView,
        skyR: Float = 0.14f,
        skyG: Float = 0.34f,
        skyB: Float = 0.68f
    ): List<Int> {
        val envCubemap = buildGradientCubemap(engine, skyR, skyG, skyB)

        scene.skybox = Skybox.Builder()
            .environment(envCubemap)
            .intensity(26_000.0f)
            .build(engine)

        val sh = floatArrayOf(
            0.95f, 0.98f, 1.05f,
            0.16f, 0.22f, 0.30f,
            0.06f, 0.06f, 0.08f,
            -0.08f, -0.06f, -0.04f,
            0.03f, 0.03f, 0.04f,
            0.00f, 0.00f, 0.00f,
            0.08f, 0.06f, 0.04f,
            0.00f, 0.00f, 0.00f,
            0.05f, 0.04f, 0.03f
        )
        scene.indirectLight = IndirectLight.Builder()
            .reflections(envCubemap)
            .irradiance(3, sh)
            .intensity(38_000.0f)
            .build(engine)

        val sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SUN)
            .color(1.0f, 0.96f, 0.88f)
            .intensity(115_000.0f)
            .direction(-0.42f, -0.84f, -0.34f)
            .castShadows(true)
            .shadowOptions(
                LightManager.ShadowOptions().apply {
                    mapSize = 2048
                    shadowCascades = 2
                    cascadeSplitPositions = floatArrayOf(0.32f)
                }
            )
            .sunAngularRadius(1.9f)
            .build(engine, sunEntity)
        scene.addEntity(sunEntity)

        val rimEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.48f, 0.78f, 1.0f)
            .intensity(46_000.0f)
            .direction(0.65f, -0.35f, 0.67f)
            .castShadows(false)
            .build(engine, rimEntity)
        scene.addEntity(rimEntity)

        val fillEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.84f, 0.62f)
            .intensity(22_000.0f)
            .direction(0.25f, 0.45f, -0.85f)
            .castShadows(false)
            .build(engine, fillEntity)
        scene.addEntity(fillEntity)

        view.antiAliasing = FilamentView.AntiAliasing.FXAA
        view.multiSampleAntiAliasingOptions = FilamentView.MultiSampleAntiAliasingOptions().apply {
            enabled = true
            sampleCount = 4
        }
        view.ambientOcclusionOptions = FilamentView.AmbientOcclusionOptions().apply {
            enabled = true
            radius = 0.45f
            intensity = 1.25f
        }
        view.bloomOptions = FilamentView.BloomOptions().apply {
            enabled = true
            strength = 0.16f
        }
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.ACES())
            .build(engine)

        return listOf(sunEntity, rimEntity, fillEntity)
    }

    private fun buildGradientCubemap(
        engine: Engine,
        skyR: Float,
        skyG: Float,
        skyB: Float
    ): Texture {
        val size = 32
        val tex = Texture.Builder()
            .width(size)
            .height(size)
            .levels(1)
            .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
            .format(Texture.InternalFormat.RGBA8)
            .build(engine)

        val faceSizeBytes = size * size * 4
        val buf = ByteBuffer.allocateDirect(faceSizeBytes * 6)
        val offsets = IntArray(6)

        for (face in 0 until 6) {
            offsets[face] = face * faceSizeBytes
            for (y in 0 until size) {
                val v = 1.0f - 2.0f * (y + 0.5f) / size
                for (x in 0 until size) {
                    val u = 2.0f * (x + 0.5f) / size - 1.0f
                    val (dx, dy, dz) = when (face) {
                        0 -> Triple(1f, v, -u)   // +X
                        1 -> Triple(-1f, v, u)   // -X
                        2 -> Triple(u, 1f, -v)   // +Y
                        3 -> Triple(u, -1f, v)   // -Y
                        4 -> Triple(u, v, 1f)    // +Z
                        else -> Triple(-u, v, -1f) // -Z
                    }
                    val invLen = 1.0f / kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
                    val ny = dy * invLen
                    val (r, g, b) = if (ny >= 0f) {
                        val t = ny.coerceIn(0f, 1f)
                        val horizonR = 0.52f; val horizonG = 0.72f; val horizonB = 0.96f
                        Triple(
                            horizonR * (1f - t) + skyR * t,
                            horizonG * (1f - t) + skyG * t,
                            horizonB * (1f - t) + skyB * t
                        )
                    } else {
                        val t = (-ny).coerceIn(0f, 1f)
                        Triple(
                            0.42f * (1f - t) + 0.14f * t,
                            0.46f * (1f - t) + 0.16f * t,
                            0.52f * (1f - t) + 0.22f * t
                        )
                    }
                    buf.put((r.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buf.put((g.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buf.put((b.coerceIn(0f, 1f) * 255f).toInt().toByte())
                    buf.put(255.toByte())
                }
            }
        }
        buf.flip()
        tex.setImage(
            engine,
            0,
            Texture.PixelBufferDescriptor(
                buf,
                Texture.Format.RGBA,
                Texture.Type.UBYTE
            ),
            offsets
        )
        return tex
    }
}
