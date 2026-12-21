import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.CinematicCombatState;
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.ScoreFadeCurve;

/** Direct JVM contract probe runnable without Android or native Filament. */
public class CinematicPresentationContract {
    static int count;
    static void require(boolean b,String what){
        if(!b)throw new AssertionError(what);count++;
    }
    static void close(float actual,float expected,float tolerance,String what){
        require(Math.abs(actual-expected)<=tolerance,what+": "+actual+" != "+expected);
    }
    public static void main(String[] args){
        var t=new CinematicCombatState.ImpactTracker();
        require(t.sample(0)==null,"unseeded no effect");
        t.observe(100,0,3,1,-2);
        require(t.sample(.1f)==null,"initial health never emits");
        t.observe(100,.2f,4,1,-2);
        require(t.sample(.2f)==null,"no damage no effect");
        t.observe(76,.3f,4,1.3f,-2);
        var p=t.sample(.39f);require(p!=null,"actual damage emits");
        close(p.x,4,0,"true impact x");close(p.y,1.3f,0,"true impact y");
        require(p.scale>1,"heavy burst strength");
        t.observe(0,.45f,5,1.4f,-3);
        require(t.sample(.5f)!=null,"lethal hit visible");
        t.observe(0,1,5,1.4f,-3);
        require(t.sample(1)==null,"dead enemy cannot loop burst");
        t.reset(100);require(t.sample(1)==null,"mode/reset suppresses stale effect");
        t.observe(99,1.1f,0,1,0);require(t.sample(1.15f).scale<1,"light smaller");
        t.observe(100,1.2f,0,1,0);require(t.sample(1.21f)==null,"healing clears");
        var a=new CinematicCombatState.CameraLead();var b=new CinematicCombatState.CameraLead();
        for(int i=0;i<60;i++)a.update(6,6,1f/60);
        for(int i=0;i<10;i++)b.update(6,6,.1f);
        close(a.getX(),b.getX(),.0001f,"60 vs 10 fps x");
        close(a.getZ(),b.getZ(),.0001f,"60 vs 10 fps z");
        require(Math.hypot(a.getX(),a.getZ())<=.6001,"bounded diagonal lead");
        for(int i=0;i<10;i++)a.update(0,0,.1f);
        require(Math.hypot(a.getX(),a.getZ())<.001,"returns to center");
        a.update(Float.NaN,3,.1f);require(Float.isFinite(a.getX()),"invalid vector does not poison");
        a.reset();close(a.getX(),0,0,"mode reset");
        close(ScoreFadeCurve.gain(1,0,-1),1,0,"fade zero");
        close(ScoreFadeCurve.gain(1,0,2),0,0,"fade end");
        close(ScoreFadeCurve.gain(1,0,.5f),.5f,.00001f,"fade midpoint");
        float v=ScoreFadeCurve.gain(1,0,.3f);
        close(ScoreFadeCurve.gain(v,1,0),v,0,"interrupted fade continuous");
        close(ScoreFadeCurve.gain(v,1,1),1,0,"reversed fade reaches one");
        close(ScoreFadeCurve.gain(v,1,Float.NaN),v,0,"nonfinite safe");
        float previous=1;
        for(int i=0;i<=100;i++){
            float now=ScoreFadeCurve.gain(1,0,i/100f);
            require(now<=previous,"monotonic fade at "+i);
            previous=now;
        }
        System.out.println("Cinematic presentation production-helper checks: "+count+" passed");
    }
}
