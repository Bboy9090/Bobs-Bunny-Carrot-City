package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.AudioCue
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Comic screen-space accent, not a fabricated hit location. Only active on real
 * accepted gameplay events; no idle frame loop and no touch interception. */
@Composable
internal fun ActionAccentOverlay(soundEngine: CartoonSoundEngine, modifier: Modifier=Modifier) {
    val progress=remember { Animatable(1f) }
    var accent by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(soundEngine) {
        soundEngine.feedback.filter { it in setOf(AudioCue.HIT,AudioCue.HEAVY,AudioCue.BONK,AudioCue.DUO,AudioCue.ASSIST,AudioCue.GOLDEN,AudioCue.SWISH,AudioCue.DASH) }.collectLatest { cue ->
            val color=when(cue) {
                AudioCue.HIT -> Color(0xFFFFD05A)
                AudioCue.HEAVY,AudioCue.BONK -> Color(0xFFFF703E)
                AudioCue.DUO,AudioCue.ASSIST -> Color(0xFFAB72FF)
                AudioCue.GOLDEN,AudioCue.SWISH -> Color(0xFFFFE45E)
                AudioCue.DASH -> Color(0xFF36E7FF)
                else -> null
            } ?: return@collectLatest
            accent=color
            progress.snapTo(0f)
            progress.animateTo(1f,tween(230))
            accent=null
        }
    }
    val color=accent
    if(color!=null) Canvas(modifier.fillMaxSize()) {
        val p=progress.value
        val opacity=(1f-p)*.88f
        val center=Offset(size.width/2,size.height/2)
        // Brief peripheral radial slashes preserve the playable center and HUD.
        for(i in 0 until 12){
            val a=(2*PI*i/12+.09*if(i%2==0)1 else -1).toFloat()
            val dx=cos(a)*size.width/2; val dy=sin(a)*size.height/2
            val outer=Offset(center.x+dx*.98f,center.y+dy*.98f)
            val inner=Offset(center.x+dx*(.78f+p*.13f),center.y+dy*(.78f+p*.13f))
            drawLine(Color(0xFF201C31).copy(alpha=opacity*.7f),outer,inner,strokeWidth=9f)
            drawLine(color.copy(alpha=opacity),outer,inner,strokeWidth=4f)
        }
    }
}
