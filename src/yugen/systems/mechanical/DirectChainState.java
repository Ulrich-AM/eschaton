//--- STUFF ---
//store one source channel transition and phase
//integrate smoothstep analytically and preserve phase during retargeting
//serialize bounded state independently of temporary topology

package yugen.systems.mechanical;

import arc.util.io.Reads;
import arc.util.io.Writes;

public final class DirectChainState{
    public static final double duration=2,limit=100000;
    private double initialRPM,initialTorque,targetRPM,targetTorque,elapsed=duration,phase;
    private boolean connected,used;
    public static boolean valid(double rpm,double torque){
        return Double.isFinite(rpm)&&Math.abs(rpm)<=limit&&Double.isFinite(torque)&&torque>=0&&torque<=limit;
    }
    public double rpm(){return interpolate(initialRPM,targetRPM);}
    public double torque(){return rpm()==0?0:interpolate(initialTorque,targetTorque);}
    public double phase(){return phase;}
    public boolean connected(){return connected;}
    public boolean used(){return used;}
    public double targetRPM(){return targetRPM;}
    public double targetTorque(){return targetTorque;}
    public double elapsed(){return elapsed;}
    private double interpolate(double a,double b){
        if(elapsed>=duration)return b;
        double u=elapsed/duration,s=u*u*(3-2*u);
        return Math.max(Math.min(a,b),Math.min(Math.max(a,b),a+(b-a)*s));
    }
    private static double integral(double u){return u*u*u*(1-u*.5);}
    public void retarget(double rpm,double torque){
        if(!valid(rpm,torque))throw new IllegalArgumentException("invalid direct transmission target");
        if(rpm==0)torque=0;
        if(rpm==targetRPM&&torque==targetTorque)return;
        initialRPM=rpm();initialTorque=torque();targetRPM=rpm;targetTorque=torque;elapsed=0;
    }
    public void attach(double fallbackPhase){
        if(connected)return;
        if(!used)phase=normalize(fallbackPhase);
        connected=true;used=true;
    }
    public void detach(){
        connected=false;
        initialRPM=initialTorque=targetRPM=targetTorque=0;elapsed=duration;
    }
    public void advance(double seconds){
        if(!Double.isFinite(seconds)||seconds<=0)return;
        double dt=Math.min(seconds,duration-elapsed),a=elapsed/duration,b=(elapsed+dt)/duration;
        double angle=6*duration*(initialRPM*(b-a)+(targetRPM-initialRPM)*(integral(b)-integral(a)));
        elapsed=Math.min(duration,elapsed+dt);
        phase=normalize(phase+angle+6*targetRPM*(seconds-dt));
    }
    public static double normalize(double degrees){return Double.isFinite(degrees)?((degrees%360)+360)%360:0;}
    public static DirectChainState residual(double rpm,double phase){
        var s=new DirectChainState();
        s.initialRPM=rpm;s.elapsed=0;s.phase=normalize(phase);s.used=true;
        return s;
    }
    public DirectChainState copy(){
        var s=new DirectChainState();s.initialRPM=initialRPM;s.initialTorque=initialTorque;s.targetRPM=targetRPM;
        s.targetTorque=targetTorque;s.elapsed=elapsed;s.phase=phase;s.connected=connected;s.used=used;return s;
    }
    public void write(Writes w){
        w.d(initialRPM);w.d(initialTorque);w.d(targetRPM);w.d(targetTorque);w.d(elapsed);w.d(phase);w.bool(connected);w.bool(used);
    }
    public static DirectChainState read(Reads r){return read(r,false);}
    public static DirectChainState readStrict(Reads r){return read(r,true);}
    private static DirectChainState read(Reads r,boolean strict){
        double a=r.d(),b=r.d(),c=r.d(),d=r.d(),e=r.d(),f=r.d();boolean connected=r.bool(),used=r.bool();
        var s=new DirectChainState();
        if(valid(a,b)&&valid(c,d)&&Double.isFinite(e)&&e>=0&&e<=duration&&Double.isFinite(f)){
            s.initialRPM=a;s.initialTorque=b;s.targetRPM=c;s.targetTorque=d;s.elapsed=e;s.phase=normalize(f);s.connected=connected;s.used=used;
        }else if(strict)throw new IllegalArgumentException("invalid chain snapshot");
        return s;
    }
}
