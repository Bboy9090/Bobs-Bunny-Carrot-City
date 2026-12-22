package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import android.util.Log
import android.content.Context
import android.content.pm.ApplicationInfo
import java.io.File
import com.google.android.filament.View
import com.google.android.filament.Engine

/** Measures real completed renderer submissions; not a presentation/FPS guarantee. */
internal class NativeFrameWindow(context:Context, private val tag:String) {
    private val debugTrace=if((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)!=0) File(context.cacheDir,"wave2h-native-frame-windows.txt") else null
    private var backend="unknown"
    fun recordBackend(value:Engine.Backend){backend=value.name}
    private var first=0L
    private var completed=0
    private val scale=FloatArray(2)
    fun reset(){ first=0L;completed=0 }
    fun submitted(view: View, route:String) {
        val now=System.nanoTime()
        if(first==0L){first=now;return}
        completed++
        val elapsed=(now-first)/1_000_000_000.0
        if(elapsed>=5.0){
            view.getLastDynamicResolutionScale(scale)
            val line="$tag backend=$backend route=$route submitted=$completed seconds=$elapsed rate=${completed/elapsed} scale=${scale[0]}x${scale[1]}"
            Log.i("BobsNativeFrames",line)
            debugTrace?.let { trace -> runCatching { if(trace.length()<256_000L)trace.appendText(line+"\n") }.onFailure { Log.w("BobsNativeFrames","Unable to record debug frame window",it) } }
            first=now;completed=0
        }
    }
}


/** Explicit, local debug-only backend A/B; never silently changes release behavior. */
internal fun createQualifiedFilamentEngine(context:Context):Engine {
    val debug=(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)!=0
    val requested=debug && File(context.cacheDir,"wave2h-vulkan-request").isFile
    if(requested && context.packageManager.hasSystemFeature("android.hardware.vulkan.level")){
        return try { Engine.create(Engine.Backend.VULKAN) } catch(e:RuntimeException){
            Log.w("BobsNativeFrames","Vulkan requested but initialization failed; using default backend",e)
            Engine.create()
        }
    }
    return Engine.create()
}
