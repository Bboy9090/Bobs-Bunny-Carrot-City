package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.ToneMapper
import com.google.android.filament.View as FilamentView

internal data class FilamentBudgetProfile(
    val shadowMapSize: Int,
    val lowHdrColorBuffer: Boolean,
    val enableFxaa: Boolean,
    val enableBloom: Boolean,
    val enableDynamicResolution: Boolean,
    val minScale: Float,
    val maxScale: Float
)

internal fun resolveModelBudgetProfile(modelPath: String): FilamentBudgetProfile {
    val low = modelPath.endsWith("_lod2.glb")
    val medium = modelPath.endsWith("_lod1.glb")
    return FilamentBudgetProfile(
        shadowMapSize = if (low) 512 else 1024,
        lowHdrColorBuffer = low,
        enableFxaa = !low,
        enableBloom = !low,
        enableDynamicResolution = low || medium,
        minScale = if (low) 0.55f else 0.70f,
        maxScale = if (low) 0.72f else 0.90f
    )
}

/**
 * Shared Filament PBR lighting, 3-band spherical-harmonic IBL, skybox, and
 * ACES post-processing configuration reused across 3D viewports.
 */
internal object FilamentLightingHelper {

    fun installCartoonPbrLighting(
        engine: Engine,
        scene: Scene,
        view: FilamentView,
        skyR: Float = 0.10f,
        skyG: Float = 0.22f,
        skyB: Float = 0.44f,
        lowBudget: Boolean = false
    ): List<Int> {
        scene.skybox = Skybox.Builder()
            .color(skyR, skyG, skyB, 1.0f)
            .build(engine)

        // 3-band spherical harmonic irradiance so PBR fur, cloth, and court materials
        // have rich sky/ground ambient bounce without requiring external KTX files.
        val skyLuminance = (0.2126f * skyR + 0.7152f * skyG + 0.0722f * skyB).coerceIn(0f, 1f)
        val ambientTint = 0.18f
        val sh = floatArrayOf(
            0.85f + ambientTint * (skyR - skyLuminance),
            0.90f + ambientTint * (skyG - skyLuminance),
            1.00f + ambientTint * (skyB - skyLuminance),
            0.12f, 0.16f, 0.22f,
            0.05f, 0.05f, 0.06f,
            -0.06f, -0.05f, -0.03f,
            0.02f, 0.02f, 0.03f,
            0.00f, 0.00f, 0.00f,
            0.06f, 0.05f, 0.04f,
            0.00f, 0.00f, 0.00f,
            0.04f, 0.03f, 0.02f
        )
        scene.indirectLight = IndirectLight.Builder()
            .irradiance(3, sh)
            .intensity(32_000.0f)
            .build(engine)

        val sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SUN)
            .color(1.0f, 0.96f, 0.88f)
            .intensity(110_000.0f)
            .direction(-0.45f, -0.82f, -0.35f)
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = if (lowBudget) 512 else 1024; shadowCascades = 1
            })
            .sunAngularRadius(1.9f)
            .build(engine, sunEntity)
        scene.addEntity(sunEntity)

        val rimEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.45f, 0.72f, 1.0f)
            .intensity(42_000.0f)
            .direction(0.65f, -0.35f, 0.67f)
            .castShadows(false)
            .build(engine, rimEntity)
        scene.addEntity(rimEntity)

        view.antiAliasing = FilamentView.AntiAliasing.FXAA
        view.bloomOptions = FilamentView.BloomOptions().apply {
            enabled = true
            strength = 0.12f
        }
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.ACES())
            .build(engine)

        return listOf(sunEntity, rimEntity)
    }

    fun applyModelBudget(view: FilamentView, modelPath: String) {
        val profile = resolveModelBudgetProfile(modelPath)
        val qualityLevel = if (profile.lowHdrColorBuffer) FilamentView.QualityLevel.LOW else FilamentView.QualityLevel.MEDIUM
        view.renderQuality = FilamentView.RenderQuality().apply {
            hdrColorBuffer = qualityLevel
        }
        view.antiAliasing = if (profile.enableFxaa) FilamentView.AntiAliasing.FXAA else FilamentView.AntiAliasing.NONE
        view.bloomOptions = FilamentView.BloomOptions().apply { enabled = profile.enableBloom; strength = .12f }
        view.dynamicResolutionOptions = FilamentView.DynamicResolutionOptions().apply {
            enabled = profile.enableDynamicResolution
            minScale = profile.minScale
            maxScale = profile.maxScale
            homogeneousScaling = true
            quality = qualityLevel
        }
    }

    fun disableCastShadows(engine: Engine, entities:IntArray) {
        val rm=engine.renderableManager
        for(e in entities){val i=rm.getInstance(e);if(i!=0)rm.setCastShadows(i,false)}
    }
}
