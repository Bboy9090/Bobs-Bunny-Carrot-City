package com.bluephoenixstudios.bobsbunnycarrotcity.game

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Authored City GLB building bounds in engine coordinates (after legacy basis conversion).
 * Roof overhang and a small body margin are included. No gameplay stats depend on costumes.
 */
internal object CityWorldCollision {
    data class Point(val x:Float,val y:Float,val z:Float)
    private data class Structure(val x:Float,val z:Float,val half:Float,val height:Float)
    private val structures=listOf(
        Structure(-18f,-18f,2.5f,8f), Structure(-6f,-18f,3f,10f),
        Structure(6f,-18f,2f,6f), Structure(18f,-18f,3.5f,12f),
        Structure(-18f,-6f,2.5f,7f), Structure(18f,-6f,3f,9f),
        Structure(-18f,6f,2f,6f), Structure(6f,6f,2.5f,15f),
        Structure(18f,6f,3f,11f), Structure(-18f,18f,3.5f,9f),
        Structure(-6f,18f,2f,7f), Structure(18f,18f,2.5f,8f)
    )
    fun blocks(x:Float,z:Float,y:Float=0f):Boolean = structures.any {
        y < it.height && abs(x-it.x)<it.half+.40f && abs(z-it.z)<it.half+.40f
    }
    /** Axis-separated stepping lets an actor slide along a facade instead of passing through it. */
    fun slide(x:Float,z:Float,nextX:Float,nextZ:Float,y:Float):Pair<Float,Float> {
        val rx=if(blocks(nextX,z,y)) x else nextX
        val rz=if(blocks(rx,nextZ,y)) z else nextZ
        return rx to rz
    }
    /** Combat contact cannot pass through an authored building. */
    fun clearCombatSegment(from:Point,to:Point):Boolean {
        val dx=to.x-from.x; val dy=to.y-from.y; val dz=to.z-from.z
        if(!from.x.isFinite() || !from.y.isFinite() || !from.z.isFinite() ||
            !to.x.isFinite() || !to.y.isFinite() || !to.z.isFinite()) return false
        for(s in structures) {
            var lo=0f; var hi=1f
            fun clip(start:Float,delta:Float,a:Float,b:Float):Boolean {
                if(abs(delta)<.00001f) return start in a..b
                val t0=(a-start)/delta; val t1=(b-start)/delta
                lo=max(lo,min(t0,t1)); hi=min(hi,max(t0,t1))
                return lo<=hi
            }
            if(clip(from.x,dx,s.x-s.half,s.x+s.half) &&
                clip(from.y,dy,0f,s.height) &&
                clip(from.z,dz,s.z-s.half,s.z+s.half)) return false
        }
        return true
    }

    /** Slab intersection along the actual target-to-eye segment, not a distance-only guess. */
    fun cameraEye(target:Point, desired:Point):Point {
        var fraction=1f
        val dx=desired.x-target.x; val dy=desired.y-target.y; val dz=desired.z-target.z
        for(s in structures){
            var lo=0f;var hi=1f
            fun clip(start:Float,delta:Float,a:Float,b:Float):Boolean {
                if(abs(delta)<.00001f)return start in a..b
                val t0=(a-start)/delta;val t1=(b-start)/delta
                lo=max(lo,min(t0,t1));hi=min(hi,max(t0,t1));return lo<=hi
            }
            val half=s.half+.24f
            if(clip(target.x,dx,s.x-half,s.x+half) &&
                clip(target.y,dy,-.25f,s.height+.30f) &&
                clip(target.z,dz,s.z-half,s.z+half) && lo<=1f && hi>=0f)
                fraction=min(fraction,(lo-.035f).coerceAtLeast(0f))
        }
        // Very close facade: look down from the clear player's column rather than
        // compress the near plane onto the character.
        if(fraction==1f) return desired
        if(fraction<.30f) return Point(target.x,target.y+7.5f,target.z+.02f)
        return Point(target.x+dx*fraction,target.y+dy*fraction,target.z+dz*fraction)
    }
}
