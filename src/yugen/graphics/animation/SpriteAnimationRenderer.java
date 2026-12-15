//--- STUFF ---
//validate sprite regions after the mindustry atlas is ready
//draw parented and mirrored 2d sprites using affine quad corners
//restore arc draw color mix color and z after rendering

package yugen.graphics.animation;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;

public final class SpriteAnimationRenderer{
    private final AnimationAssembly assembly;
    private final TextureRegion[] regions,targets;

    public SpriteAnimationRenderer(AnimationAssembly assembly){
        this.assembly = assembly;
        regions = new TextureRegion[assembly.size()];
        targets=new TextureRegion[assembly.size()];
        for(int i = 0; i < assembly.size(); i++){
            AnimationAssembly.Part part = assembly.part(i);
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

    public void draw(AnimationPose pose, float worldX, float worldY){
        if(pose.assembly != assembly){
            throw new IllegalArgumentException("pose belongs to a different animation assembly");
        }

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
                float left = -part.width * 0.5f - part.pivotX;
                float right = part.width * 0.5f - part.pivotX;
                float bottom = -part.height * 0.5f - part.pivotY;
                float top = part.height * 0.5f - part.pivotY;

                float a = pose.a(i), b = pose.b(i), c = pose.c(i), d = pose.d(i);
                float x = worldX + pose.x(i), y = worldY + pose.y(i);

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
            x+a*left+b*bottom,y+c*left+d*bottom,
            x+a*left+b*top,y+c*left+d*top,
            x+a*right+b*top,y+c*right+d*top,
            x+a*right+b*bottom,y+c*right+d*bottom);
    }
}
