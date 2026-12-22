//--- STUFF ---
//validate sprite regions after the mindustry atlas is ready
//draw sprite planes and shared prism definitions from resolved spatial poses
//restore arc draw color mix color and z after rendering

package yugen.graphics.animation;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;

public final class SpriteAnimationRenderer{
    private final AnimationAssembly assembly;
    private final TextureRegion[] regions,targets;
    private final yugen.graphics.parts3d.Part3DRenderer[] prisms;
    private final arc.graphics.g2d.TextureAtlas atlas;
    private final float[] affine=new float[12];

    public SpriteAnimationRenderer(AnimationAssembly assembly){
        this.assembly = assembly;
        atlas=Core.atlas;
        prisms=new yugen.graphics.parts3d.Part3DRenderer[assembly.size()];
        var shared=new java.util.IdentityHashMap<yugen.graphics.parts3d.Part3DDefinition,yugen.graphics.parts3d.Part3DRenderer>();
        regions = new TextureRegion[assembly.size()];
        targets=new TextureRegion[assembly.size()];
        for(int i = 0; i < assembly.size(); i++){
            AnimationAssembly.Part part = assembly.part(i);
            if(part.prism!=null){
                prisms[i]=shared.computeIfAbsent(part.prism,d->{
                    var renderer=new yugen.graphics.parts3d.Part3DRenderer(d);
                    renderer.prepare();return renderer;
                });
                continue;
            }
            TextureRegion region = Core.atlas.find(part.sprite);
            if(region == null || !region.found()){
                throw new IllegalArgumentException("assembly " + assembly.id + ", part " + part.id
                    + ": missing sprite region " + part.sprite);
            }
            regions[i] = region;
            if(part.textureTarget!=null){
                targets[i]=Core.atlas.find(part.textureTarget);
                if(targets[i]==null||!targets[i].found())throw new IllegalArgumentException(assembly.id+": missing texture target "+part.textureTarget);
            }
        }
    }

    public boolean ready(){return atlas!=null&&atlas==Core.atlas;}
    public void draw(AnimationPose pose, float worldX, float worldY){draw(pose,worldX,worldY,0,Draw.z());}
    public void draw(AnimationPose pose,float worldX,float worldY,float rootDegrees,float baseLayer){
        draw(pose,worldX,worldY,rootDegrees,baseLayer,false);
    }
    public void drawPrisms(AnimationPose pose,float worldX,float worldY,float rootDegrees,float baseLayer){draw(pose,worldX,worldY,rootDegrees,baseLayer,true);}
    private void draw(AnimationPose pose,float worldX,float worldY,float rootDegrees,float baseLayer,boolean prismsOnly){
        if(pose.assembly != assembly){
            throw new IllegalArgumentException("pose belongs to a different animation assembly");
        }

        if(!ready())return;
        double theta=Math.toRadians(rootDegrees%360);
        float co=(float)Math.cos(theta),si=(float)Math.sin(theta);
        float oldColor = Draw.getColorPacked();
        float oldMix = Draw.getMixColorPacked();
        float oldZ = Draw.z();

        try{
            Draw.mixcol();
            for(int order = 0; order < assembly.size(); order++){
                int i = assembly.renderIndex(order);
                float opacity = pose.opacity(i);
                if(opacity <= 0f) continue;

                AnimationAssembly.Part part = assembly.part(i);
                float layer=baseLayer+pose.get(i,AnimationProperty.layerOffset);
                Draw.z(layer);
                float rootCos=assembly.inheritsRootRotation(i)?co:1,rootSin=assembly.inheritsRootRotation(i)?si:0;
                for(int col=0;col<4;col++){
                    float a=pose.matrix(i,0,col),b=pose.matrix(i,1,col);
                    affine[col]=rootCos*a-rootSin*b;
                    affine[4+col]=rootSin*a+rootCos*b;
                    affine[8+col]=pose.matrix(i,2,col);
                }
                affine[3]+=worldX;affine[7]+=worldY;
                if(prisms[i]!=null){
                    Draw.color(pose.get(i,AnimationProperty.tintR),pose.get(i,AnimationProperty.tintG),pose.get(i,AnimationProperty.tintB),1);
                    prisms[i].drawAffine(affine,layer,opacity);
                    continue;
                }
                if(prismsOnly)continue;
                float left = -part.width * 0.5f - part.pivotX;
                float right = part.width * 0.5f - part.pivotX;
                float bottom = -part.height * 0.5f - part.pivotY;
                float top = part.height * 0.5f - part.pivotY;

                float a=affine[0],b=affine[1],c=affine[4],d=affine[5];
                float x=affine[3],y=affine[7];

                float mix=targets[i]==null?0f:pose.get(i,AnimationProperty.textureBlend);
                //two ordinary textured quads provide a lightweight same uv texture crossfade
                float targetAlpha=opacity*mix;
                float baseAlpha=targetAlpha>=1f?0f:opacity*(1f-mix)/(1f-targetAlpha);
                if(baseAlpha>0f)quad(regions[i],pose,i,baseAlpha,x,y,a,b,c,d,left,right,bottom,top);
                if(targetAlpha>0f)quad(targets[i],pose,i,targetAlpha,x,y,a,b,c,d,left,right,bottom,top);
            }
        }finally{
            Draw.color(oldColor);
            Draw.mixcol(oldMix);
            Draw.z(oldZ);
        }
    }
    private void quad(TextureRegion region,AnimationPose pose,int i,float opacity,float x,float y,
                      float a,float b,float c,float d,float left,float right,float bottom,float top){
        Draw.color(pose.get(i,AnimationProperty.tintR),pose.get(i,AnimationProperty.tintG),pose.get(i,AnimationProperty.tintB),opacity);
        Fill.quad(region,
            x+a*left+b*top,y+c*left+d*top,
            x+a*left+b*bottom,y+c*left+d*bottom,
            x+a*right+b*bottom,y+c*right+d*bottom,
            x+a*right+b*top,y+c*right+d*top);
    }
}
