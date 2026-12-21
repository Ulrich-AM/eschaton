//--- STUFF ---
//(class Definition) describe a reusable parameter binding or procedural source
//(function advance) integrate rotor speed oscillation or smoothed parameters
//restore only mutable source state rather than shared definitions

package yugen.graphics.animation;

public final class ProceduralMotion{
    public enum Kind{binding,rotation,sine,repeat}

    public static final class Definition{
        public final int part;
        public final AnimationProperty property;
        public final Kind kind;
        public final ParameterMapping mapping;
        public final float amplitude,frequency,phase,offset,speed,acceleration,deceleration,smoothing,weight;
        public Definition(int part,AnimationProperty property,Kind kind,ParameterMapping mapping,
                          float amplitude,float frequency,float phase,float offset,float speed,
                          float acceleration,float deceleration,float smoothing,float weight){
            if(part<0 || property==null || kind==null || (kind==Kind.binding && mapping==null)) throw new IllegalArgumentException("invalid procedural target");
            for(float f:new float[]{amplitude,frequency,phase,offset,speed,acceleration,deceleration,smoothing,weight}){
                if(!Float.isFinite(f)) throw new IllegalArgumentException("nonfinite procedural setting");
            }
            if(frequency<0 || acceleration<0 || deceleration<0 || smoothing<0 || weight<0 || weight>1) throw new IllegalArgumentException("invalid procedural range");
            this.part=part;this.property=property;this.kind=kind;this.mapping=mapping;
            this.amplitude=amplitude;this.frequency=frequency;this.phase=phase;this.offset=offset;
            this.speed=speed;this.acceleration=acceleration;this.deceleration=deceleration;this.smoothing=smoothing;this.weight=weight;
        }
    }

    public final Definition definition;
    private double phase;
    private double angle;
    private float velocity,value;
    private boolean initialized,external;

    public ProceduralMotion(Definition definition){
        this.definition=definition;
        phase=definition.phase;
    }

    public float advance(AnimationParameters parameters,float ticks){
        Definition d=definition;
        double seconds=Math.max(0d,ticks/60d);
        float input=d.mapping==null?1f:d.mapping.map(parameters);
        switch(d.kind){
            case rotation:
                if(external){value=(float)Math.max(-Float.MAX_VALUE,Math.min(Float.MAX_VALUE,angle+d.offset));break;}
                float target=d.speed*input;
                //integrate the ramp and any remaining constant speed interval exactly
                float rate=Math.abs(target)>Math.abs(velocity)?d.acceleration:d.deceleration;
                if(rate==0f){
                    velocity=target;
                    angle+=velocity*seconds;
                }else{
                    double ramp=Math.min(seconds,Math.abs(target-velocity)/rate);
                    float next=(float)(velocity+Math.signum(target-velocity)*rate*ramp);
                    angle+=(velocity+next)*0.5d*ramp+target*(seconds-ramp);
                    velocity=next;
                }
                value=(float)Math.max(-Float.MAX_VALUE,Math.min(Float.MAX_VALUE,angle+d.offset));
                break;
            case sine:
            case repeat:
                phase=(phase+seconds*d.frequency)%1d;
                value=d.offset+d.amplitude*(d.kind==Kind.sine?(float)Math.sin(phase*Math.PI*2d):(float)phase)*input;
                break;
            default:
                float desired=input+d.offset;
                if(!initialized || d.smoothing==0f) value=desired;
                else value+=(desired-value)*(float)(-Math.expm1(-d.smoothing*seconds));
        }
        initialized=true;
        return value;
    }

    public boolean external(){return external;}
    public boolean setExternalPhase(double degrees){
        if(definition.kind!=Kind.rotation||!definition.property.angular())throw new IllegalStateException("not an angular rotation source");
        if(!Double.isFinite(degrees))return false;
        angle=degrees-definition.offset;external=true;velocity=0;value=(float)Math.max(-Float.MAX_VALUE,Math.min(Float.MAX_VALUE,degrees));return true;
    }
    public void resumeIntegrated(){external=false;}
    void restoreExternal(boolean value){external=value;}
    public double angle(){return angle;}
    public double phase(){return phase;}
    public float velocity(){return velocity;}
    public float value(){return value;}
    public boolean initialized(){return initialized;}
    public void restore(double angle,double phase,float velocity,float value,boolean initialized){
        if(!Double.isFinite(angle)||!Double.isFinite(phase)||!Float.isFinite(velocity)||!Float.isFinite(value)) throw new IllegalArgumentException("invalid procedural state");
        this.angle=angle;this.phase=phase;this.velocity=velocity;this.value=value;this.initialized=initialized;
    }
}
