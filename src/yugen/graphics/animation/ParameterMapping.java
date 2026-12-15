package yugen.graphics.animation;

public final class ParameterMapping{
    public final int parameter;
    private final float inMin,inMax,outMin,outMax,multiplier,offset;
    private final boolean clamp,invert;
    private final AnimationCurve curve;

    public ParameterMapping(int parameter,float inMin,float inMax,float outMin,float outMax,
                            boolean clamp,boolean invert,float multiplier,float offset,AnimationCurve curve){
        if(parameter<0 || inMin>=inMax || curve==null) throw new IllegalArgumentException("invalid parameter mapping");
        for(float n:new float[]{inMin,inMax,outMin,outMax,multiplier,offset}){
            if(!Float.isFinite(n)) throw new IllegalArgumentException("nonfinite mapping");
        }
        if(!clamp && curve.mode!=AnimationClip.Interpolation.linear) throw new IllegalArgumentException("unclamped mapping requires linear curve");
        this.parameter=parameter; this.inMin=inMin;this.inMax=inMax;this.outMin=outMin;this.outMax=outMax;
        this.clamp=clamp;this.invert=invert;this.multiplier=multiplier;this.offset=offset;this.curve=curve;
    }

    public float map(AnimationParameters parameters){
        float t=(parameters.get(parameter)-inMin)/(inMax-inMin);
        if(clamp)t=Math.max(0f,Math.min(1f,t));
        if(invert)t=1f-t;
        if(clamp)t=curve.evaluate(t);
        return (outMin+(outMax-outMin)*t)*multiplier+offset;
    }
}
