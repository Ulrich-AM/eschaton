//--- STUFF ---
//prepare atlas references once for each shared definition
//draw projected exterior outline and visible textured faces
//restore modified native draw state

package yugen.graphics.parts3d;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureAtlas;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import mindustry.Vars;
import static yugen.graphics.parts3d.Part3DDefinition.*;

public final class Part3DRenderer{
    private final Part3DDefinition definition;
    private final Part3DMath math=new Part3DMath();
    private final Texture[] textures=new Texture[6];
    private final float[][] uv=new float[6][8];
    private TextureAtlas atlas;
    private boolean ready;

    public Part3DRenderer(Part3DDefinition definition){this.definition=definition;}

    //call only after the final atlas is installed on the render thread
    public void prepare(){
        if(Vars.headless)return;
        ready=false;
        if(Core.atlas==null)throw new IllegalStateException(definition.id+": atlas not ready");
        atlas=Core.atlas;
        for(Side side:sides){
            int i=side.ordinal();Face face=definition.face(side);
            arc.graphics.g2d.TextureRegion region=atlas.find(face.texture());
            if(region==null||!region.found()||region.texture==null)throw new IllegalArgumentException(definition.id+" "+side+": missing texture "+face.texture());
            if(!(region instanceof AtlasRegion a)||a.rotate||a.offsetX!=0||a.offsetY!=0||
                a.originalWidth!=a.width||a.originalHeight!=a.height||a.u>a.u2||a.v>a.v2)
                throw new IllegalArgumentException(definition.id+" "+side+": unsupported trimmed rotated or flipped atlas region");
            textures[i]=a.texture;
            for(int j=0;j<4;j++){
                UV p=face.uv().get(j);
                try{
                    uv[i][j*2]=Part3DMath.atlasCoordinate(p.u(),a.originalWidth,a.u,a.u2);
                    uv[i][j*2+1]=Part3DMath.atlasCoordinate(p.v(),a.originalHeight,a.v,a.v2);
                }catch(IllegalArgumentException ex){throw new IllegalArgumentException(definition.id+" "+side+": "+ex.getMessage(),ex);}
            }
        }
        ready=true;
    }

    public boolean ready(){return ready&&atlas==Core.atlas;}
    //serial non-reentrant renderer scratch is consumed synchronously by the native batch
    public void draw(Part3DInstance part,float x,float y,float parentDegrees,float baseLayer){
        if(part.definition!=definition)throw new IllegalArgumentException("mismatched part definition");
        if(Vars.headless||!ready()||!part.visible()||part.opacity()==0)return;
        math.transform(part,x,y,parentDegrees);
        submit(baseLayer+(float)part.layerOffset(),(float)part.opacity(),part.outline(),part.shading());
    }
    //pose already contains the prism rest transform and pixel-to-world conversion of its offsets
    public void drawAffine(float[] matrix,float layer,float opacity){
        if(Vars.headless||!ready()||opacity<=0||!math.transformAffine(definition,matrix))return;
        submit(layer,opacity,definition.outline,definition.shading);
    }
    private void submit(float layer,float opacity,Outline outline,Shading shading){
        float oldColor=Draw.getColorPacked(),oldMix=Draw.getMixColorPacked(),oldZ=Draw.z();
        float alpha=opacity*Draw.getColorAlpha();
        try{
            Draw.z(layer);
            if(outline.enabled()&&outline.thickness()>0){
                Draw.mixcol();
                outline(outline,alpha);
                Draw.mixcol(oldMix);
            }
            for(Side side:sides)if(math.visible(side)){
                float b=(float)Part3DMath.brightness(math.facing(side),shading);
                //preserve inherited rgb tint and mix while applying brightness only to rgb
                int bits=Float.floatToRawIntBits(oldColor);
                float color=Color.toFloatBits(b*(bits&255)/255f,b*((bits>>>8)&255)/255f,b*((bits>>>16)&255)/255f,alpha);
                face(side,color);
            }
        }finally{Draw.color(oldColor);Draw.mixcol(oldMix);Draw.z(oldZ);}
    }
    private float x(int v){return (float)math.x(v);}
    private float y(int v){return (float)math.y(v);}
    private void face(Side side,float color){
        int i=side.ordinal(),a=side.vertex(0),b=side.vertex(1),c=side.vertex(2),d=side.vertex(3);
        float[] t=uv[i];
        //reverse winding to match native sprite quads without changing uv correspondence
        if(math.reflected()){
            Fill.quad(textures[i],x(a),y(a),color,t[0],t[1],x(b),y(b),color,t[2],t[3],
                x(c),y(c),color,t[4],t[5],x(d),y(d),color,t[6],t[7]);
        }else{
            Fill.quad(textures[i],x(a),y(a),color,t[0],t[1],x(d),y(d),color,t[6],t[7],
                x(c),y(c),color,t[4],t[5],x(b),y(b),color,t[2],t[3]);
        }
    }
    private void outline(Outline style,float alpha){
        int n=math.buildHull(),rgba=style.rgba();
        float thickness=(float)(style.thickness()/definition.pixelsPerWorldUnit);
        Draw.color(((rgba>>>24)&255)/255f,((rgba>>>16)&255)/255f,((rgba>>>8)&255)/255f,(rgba&255)/255f*alpha);
        for(int i=0;i<n;i++){
            int j=(i+1)%n,a=math.hullVertex(i),b=math.hullVertex(j);
            float dx=(float)math.edgeNormalX(i)*thickness,dy=(float)math.edgeNormalY(i)*thickness;
            float ex=(float)math.edgeNormalX(j)*thickness,ey=(float)math.edgeNormalY(j)*thickness;
            Fill.quad(x(a),y(a),x(b),y(b),x(b)+dx,y(b)+dy,x(a)+dx,y(a)+dy);
            Fill.tri(x(b),y(b),x(b)+dx,y(b)+dy,x(b)+ex,y(b)+ey);
        }
    }
}
