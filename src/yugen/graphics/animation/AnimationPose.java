//--- STUFF ---
//reset scalar properties and precise rotation channels
//sample clips and compose parent-child spatial affine transforms
//expose legacy projected accessors and spatial matrix elements

package yugen.graphics.animation;

public final class AnimationPose{
    public final AnimationAssembly assembly;
    private final float[] local;
    private final double[] angles;
    private final float[] matrix,alpha;
    private final float[] scratch=new float[12];
    private static final AnimationProperty[] properties=AnimationProperty.freeze();
    static final int stride=properties.length;

    public AnimationPose(AnimationAssembly assembly){
        this.assembly=assembly;
        int n=assembly.size();
        local=new float[n*stride];angles=new double[n*3];
        matrix=new float[n*12];alpha=new float[n];
        reset();resolve();
    }
    private static int axis(AnimationProperty p){
        if(p==AnimationProperty.rotationX)return 0;
        if(p==AnimationProperty.rotationY)return 1;
        if(p==AnimationProperty.rotation)return 2;
        throw new IllegalArgumentException("not a rotation channel");
    }
    public void reset(){
        for(int i=0;i<assembly.size();i++){
            var p=assembly.part(i);
            for(AnimationProperty property:properties)set(i,property,p.rest(property));
        }
    }
    public void sample(AnimationClip clip,float frame){
        if(!clip.assemblyId.equals(assembly.id)||!Float.isFinite(frame))throw new IllegalArgumentException("invalid pose sample");
        reset();
        float time=Math.max(0,Math.min(clip.durationFrames,frame));
        for(int i=0;i<clip.trackCount();i++){
            var t=clip.track(i);
            if(t.part>=assembly.size()||!assembly.part(t.part).supports(t.property))throw new IllegalArgumentException("invalid track target");
            if(t.property.angular())setRotation(t.part,t.property,t.samplePrecise(time));
            else set(t.part,t.property,t.sample(time));
        }
        resolve();
    }
    void resolve(){
        for(int o=0;o<assembly.size();o++){
            int i=assembly.transformIndex(o),n=i*12;
            var part=assembly.part(i);
            double rx=Math.toRadians(rotation(i,AnimationProperty.rotationX)%360),
                ry=Math.toRadians(rotation(i,AnimationProperty.rotationY)%360),
                rz=Math.toRadians(rotation(i)%360);
            float cx=(float)Math.cos(rx),sx=(float)Math.sin(rx),cy=(float)Math.cos(ry),sy=(float)Math.sin(ry),
                cz=(float)Math.cos(rz),sz=(float)Math.sin(rz);
            float a=get(i,AnimationProperty.scaleX)*(part.mirrorX?-1:1),b=get(i,AnimationProperty.scaleY),c=get(i,AnimationProperty.scaleZ);
            float[] m=scratch;
            m[0]=cz*cy*a;m[1]=(cz*sy*sx-sz*cx)*b;m[2]=(cz*sy*cx+sz*sx)*c;
            m[4]=sz*cy*a;m[5]=(sz*sy*sx+cz*cx)*b;m[6]=(sz*sy*cx-cz*sx)*c;
            m[8]=-sy*a;m[9]=cy*sx*b;m[10]=cy*cx*c;
            m[3]=get(i,AnimationProperty.x);m[7]=get(i,AnimationProperty.y);m[11]=get(i,AnimationProperty.z);
            if(part.prism!=null){
                //prism pivot is restored before applying the parent transform
                float x=part.pivotX,y=part.pivotY,z=part.pivotZ;
                m[3]+=x-(m[0]*x+m[1]*y+m[2]*z);
                m[7]+=y-(m[4]*x+m[5]*y+m[6]*z);
                m[11]+=z-(m[8]*x+m[9]*y+m[10]*z);
            }
            int parent=part.parent;
            float opacity=get(i,AnimationProperty.opacity)*(get(i,AnimationProperty.visibility)>=.5f?1:0);
            if(parent<0){System.arraycopy(m,0,matrix,n,12);alpha[i]=opacity;}
            else{
                int k=parent*12;
                for(int row=0;row<3;row++){
                    int q=row*4;
                    for(int col=0;col<4;col++){
                        matrix[n+q+col]=matrix[k+q]*m[col]+matrix[k+q+1]*m[4+col]+matrix[k+q+2]*m[8+col]
                            +(col==3?matrix[k+q+3]:0);
                    }
                }
                alpha[i]=alpha[parent]*opacity;
            }
        }
    }
    void set(int part,AnimationProperty p,float value){
        local[part*stride+p.ordinal()]=p.bounded(value);
        if(p.angular())angles[part*3+axis(p)]=value;
    }
    private void setRotation(int part,AnimationProperty p,double value){
        if(!Double.isFinite(value))throw new IllegalArgumentException("nonfinite rotation");
        angles[part*3+axis(p)]=value;
        local[part*stride+p.ordinal()]=(float)Math.max(-Float.MAX_VALUE,Math.min(Float.MAX_VALUE,value));
    }
    void blendRotation(int part,double value,float weight,boolean additive,double rest){
        blendRotation(part,AnimationProperty.rotation,value,weight,additive,rest);
    }
    void blendRotation(int part,AnimationProperty p,double value,float weight,boolean additive,double rest){
        if(weight<=0)return;
        double old=rotation(part,p);
        setRotation(part,p,additive?old+(value-rest)*weight:(1d-weight)*old+value*weight);
    }
    public double rotation(int part){return rotation(part,AnimationProperty.rotation);}
    public double rotation(int part,AnimationProperty p){return angles[part*3+axis(p)];}
    public float get(int part,AnimationProperty p){return local[part*stride+p.ordinal()];}
    public float matrix(int part,int row,int column){return matrix[part*12+row*4+column];}
    public float a(int i){return matrix(i,0,0);}
    public float b(int i){return matrix(i,0,1);}
    public float c(int i){return matrix(i,1,0);}
    public float d(int i){return matrix(i,1,1);}
    public float x(int i){return matrix(i,0,3);}
    public float y(int i){return matrix(i,1,3);}
    public float z(int i){return matrix(i,2,3);}
    public float opacity(int i){return alpha[i];}
    public void transformPoint(int i,float x,float y,float[] out){
        out[0]=x(i)+a(i)*x+b(i)*y;out[1]=y(i)+c(i)*x+d(i)*y;
    }
    public void transformPoint(int i,float x,float y,float z,float[] out){
        for(int row=0;row<3;row++)out[row]=matrix(i,row,3)+matrix(i,row,0)*x+matrix(i,row,1)*y+matrix(i,row,2)*z;
    }
}
