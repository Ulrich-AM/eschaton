//--- STUFF ---
//define bounded easing curves for timeline segments and transitions
//(function evaluate) invert cubic bezier time before sampling its output

package yugen.graphics.animation;

public final class AnimationCurve{
    public final AnimationClip.Interpolation mode;
    private final float x1,y1,x2,y2;

    public AnimationCurve(AnimationClip.Interpolation mode){
        this(mode,0f,0f,1f,1f);
    }

    public AnimationCurve(AnimationClip.Interpolation mode,float x1,float y1,float x2,float y2){
        if(mode == null) throw new IllegalArgumentException("missing interpolation");
        for(float v : new float[]{x1,y1,x2,y2}){
            if(!Float.isFinite(v) || v < 0f || v > 1f) throw new IllegalArgumentException("curve points must be within 0..1");
        }
        if(x1 > x2) throw new IllegalArgumentException("curve time points must be ordered");
        this.mode=mode;
        this.x1=x1; this.y1=y1; this.x2=x2; this.y2=y2;
    }

    void write(arc.util.io.Writes out){
        out.str(mode.name());out.f(x1);out.f(y1);out.f(x2);out.f(y2);
    }

    static AnimationCurve read(arc.util.io.Reads in){
        return new AnimationCurve(AnimationClip.Interpolation.valueOf(in.str()),in.f(),in.f(),in.f(),in.f());
    }

    private static float cubic(float t,float a,float b){
        float u=1f-t;
        return 3f*u*u*t*a+3f*u*t*t*b+t*t*t;
    }

    public float evaluate(float t){
        t=Math.max(0f,Math.min(1f,t));
        switch(mode){
            case step: return t == 1f ? 1f : 0f;
            case smooth: return t*t*(3f-2f*t);
            case easeIn: return t*t;
            case easeOut: return t*(2f-t);
            case easeInOut: return t < 0.5f ? 2f*t*t : 1f-2f*(1f-t)*(1f-t);
            case bezier:
                if(t==0f || t==1f) return t;
                float lo=0f,hi=1f;
                for(int i=0;i<22;i++){
                    float mid=(lo+hi)*0.5f;
                    if(cubic(mid,x1,x2)<t) lo=mid; else hi=mid;
                }
                return cubic((lo+hi)*0.5f,y1,y2);
            default: return t;
        }
    }
}
