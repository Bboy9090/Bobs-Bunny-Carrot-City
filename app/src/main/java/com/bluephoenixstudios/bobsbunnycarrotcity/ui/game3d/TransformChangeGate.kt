package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

/** Exact render transform de-duplication. No epsilon / quantization of motion. */
internal class TransformChangeGate {
    private var initialized=false
    private var x=0f;private var y=0f;private var z=0f;private var yaw=0f
    private var scale=0f;private var scaleY=0f;private var pitch=0f
    fun changed(x:Float,y:Float,z:Float,yaw:Float,scale:Float,scaleY:Float,pitch:Float):Boolean {
        if(initialized && this.x==x && this.y==y && this.z==z && this.yaw==yaw &&
            this.scale==scale && this.scaleY==scaleY && this.pitch==pitch) return false
        initialized=true;this.x=x;this.y=y;this.z=z;this.yaw=yaw
        this.scale=scale;this.scaleY=scaleY;this.pitch=pitch
        return true
    }
}
