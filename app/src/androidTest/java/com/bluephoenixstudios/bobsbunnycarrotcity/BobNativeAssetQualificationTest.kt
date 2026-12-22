package com.bluephoenixstudios.bobsbunnycarrotcity

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobLod
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.FilamentBobFace
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.createQualifiedFilamentEngine
import com.google.android.filament.EntityManager
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device-only native import/pose admission. Does not launch gameplay, touch saves,
 * score frames, certify appearance, or substitute for live visual deformation.
 */
@RunWith(AndroidJUnit4::class)
class BobNativeAssetQualificationTest {
    @Test fun bothSkinsAllLodsLoadNamedMorphsAndSampleAllClips() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        var failure:Throwable?=null
        instrumentation.runOnMainSync {
            try { checkAssets(context) } catch(t:Throwable) { failure=t }
        }
        failure?.let { throw AssertionError("Native Bob asset qualification failed",it) }
    }

    private fun checkAssets(context:Context) {
        Utils.init()
        val engine=createQualifiedFilamentEngine(context)
        val provider=UbershaderProvider(engine)
        val loader=AssetLoader(engine,provider,EntityManager.get())
        val resources=ResourceLoader(engine)
        val clips=setOf("ability_cast","attack_1","attack_2","attack_3","breathing","dash_slam",
            "defeat","dodge","fall","fall_glide","heavy_strike","hit_reaction","hit_stagger",
            "idle","jump","landing","parry","roar","run","sprint","victory","walk")
        try {
            for(skin in BobSkin.entries) for(lod in BobLod.entries) {
                val path=skin.modelPath(lod)
                val buffer=ByteBuffer.wrap(context.assets.open(path).use { it.readBytes() })
                val asset=checkNotNull(loader.createAsset(buffer)) { "GLB import failed: $path" }
                try {
                    resources.loadResources(asset)
                    val instance=asset.instance
                    assertEquals("$path skeleton",1,instance.skinCount)
                    assertEquals("$path joint count",36,instance.getJointCountAt(0))
                    val face=FilamentBobFace(engine,instance)
                    assertTrue("$path missing native named facial target contract",face.hasBindings)
                    asset.releaseSourceData()
                    val animator=instance.animator
                    assertEquals("$path animation count",22,animator.animationCount)
                    val actual=(0 until animator.animationCount).map { animator.getAnimationName(it) }
                    assertEquals("$path animation names",clips,actual.toSet())
                    for(i in actual.indices) {
                        val duration=animator.getAnimationDuration(i)
                        assertTrue("$path ${actual[i]} duration",duration.isFinite() && duration>0f)
                        for(fraction in listOf(0f,.25f,.5f,.75f,1f)) {
                            animator.applyAnimation(i,duration*fraction)
                            animator.updateBoneMatrices()
                        }
                    }
                    var time=0f
                    for(clip in listOf("idle","run","heavy_strike","dodge","hit_reaction","victory","defeat","idle")) {
                        face.apply(clip,time);time+=.1f
                    }
                } finally { loader.destroyAsset(asset) }
            }
        } finally {
            loader.destroy()
            resources.destroy()
            provider.destroyMaterials()
            provider.destroy()
            engine.destroy()
        }
    }
}
