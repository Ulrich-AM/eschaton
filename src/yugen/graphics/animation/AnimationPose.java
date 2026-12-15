//--- STUFF ---
//reset a mutable pose to the immutable assembly rest transforms
//sample clip property tracks into instance-owned arrays
//resolve complete parent-child 2d affine transforms and opacity
//expose readonly world matrices to renderer adapters

package yugen.graphics.animation;

public final class AnimationPose{
    public final AnimationAssembly assembly;
    private final float[] local;
    private final double[] rotation;
    private final float[] a, b, c, d, tx, ty, alpha;
    private static final AnimationProperty[] properties=AnimationProperty.freeze();
    static final int stride=properties.length;

    public AnimationPose(AnimationAssembly assembly){
        this.assembly = assembly;
        int n = assembly.size();
        local = new float[n * stride];
        rotation=new double[n];
        a = new float[n];
        b = new float[n];
        c = new float[n];
        d = new float[n];
        tx = new float[n];
        ty = new float[n];
        alpha = new float[n];
        reset();
        resolve();
    }

    public void reset(){
        for(int i = 0; i < assembly.size(); i++){
            AnimationAssembly.Part p = assembly.part(i);
            int n = i * stride;
            local[n] = p.x;
            local[n + 1] = p.y;
            local[n + 2] = p.rotation;
            rotation[i]=p.rotation;
            local[n + 3] = p.scaleX;
            local[n + 4] = p.scaleY;
            local[n + 5] = p.opacity;
            for(int j=6;j<stride;j++) local[n+j]=p.rest(properties[j]);
        }
    }

    public void sample(AnimationClip clip, float frame){
        if(!clip.assemblyId.equals(assembly.id)){
            throw new IllegalArgumentException("clip " + clip.id + " does not target " + assembly.id);
        }
        if(!Float.isFinite(frame))throw new IllegalArgumentException("nonfinite pose sample");
        reset();
        float time = Math.max(0f, Math.min(clip.durationFrames, frame));
        for(int i = 0; i < clip.trackCount(); i++){
            AnimationClip.Track track = clip.track(i);
            if(track.part>=assembly.size())throw new IllegalArgumentException("track part outside assembly");
            set(track.part,track.property,track.sample(time));
        }
        resolve();
    }

    void resolve(){
        for(int o = 0; o < assembly.size(); o++){
            int i = assembly.transformIndex(o);
            AnimationAssembly.Part part = assembly.part(i);
            int n = i * stride;
            double theta=Math.toRadians(rotation[i]%360d);
            float co = (float)Math.cos(theta), si = (float)Math.sin(theta);
            float sx = local[n + 3] * (part.mirrorX ? -1f : 1f);
            float sy = local[n + 4];

            float la = co * sx, lb = -si * sy, lc = si * sx, ld = co * sy;
            int parent = part.parent;
            if(parent < 0){
                a[i] = la; b[i] = lb; c[i] = lc; d[i] = ld;
                tx[i] = local[n]; ty[i] = local[n + 1];
                alpha[i] = local[n + 5] * (local[n+6]>=0.5f ? 1f : 0f);
            }else{
                //a parent's mirror also transforms the child's translation and rotation
                a[i] = a[parent] * la + b[parent] * lc;
                b[i] = a[parent] * lb + b[parent] * ld;
                c[i] = c[parent] * la + d[parent] * lc;
                d[i] = c[parent] * lb + d[parent] * ld;
                tx[i] = tx[parent] + a[parent] * local[n] + b[parent] * local[n + 1];
                ty[i] = ty[parent] + c[parent] * local[n] + d[parent] * local[n + 1];
                alpha[i] = alpha[parent] * local[n + 5] * (local[n+6]>=0.5f ? 1f : 0f);
            }
        }
    }

    void set(int part,AnimationProperty property,float value){
        local[part*stride+property.ordinal()]=property.bounded(value);
        if(property==AnimationProperty.rotation)rotation[part]=value;
    }

    //keep unwrapped angles in double precision through weighting and composition
    //reduce only when resolving the final trigonometric transform
    void blendRotation(int part,double value,float weight,boolean additive,double rest){
        if(weight<=0f)return;
        double old=rotation[part];
        double next=additive?old+(value-rest)*weight:(1d-weight)*old+value*weight;
        if(!Double.isFinite(next))throw new IllegalArgumentException("nonfinite composed rotation");
        rotation[part]=next;
        local[part*stride+AnimationProperty.rotation.ordinal()]=(float)next;
    }

    public double rotation(int part){return rotation[part];}

    public float get(int part, AnimationProperty property){
        return local[part * stride + property.ordinal()];
    }

    public float a(int i){return a[i];}
    public float b(int i){return b[i];}
    public float c(int i){return c[i];}
    public float d(int i){return d[i];}
    public float x(int i){return tx[i];}
    public float y(int i){return ty[i];}
    public float opacity(int i){return alpha[i];}

    public void transformPoint(int i, float x, float y, float[] out){
        out[0] = tx[i] + a[i] * x + b[i] * y;
        out[1] = ty[i] + c[i] * x + d[i] * y;
    }
}
