//--- STUFF ---
//resolve shared atlas regions after native loading
//draw footprint and orientation without mutating gameplay
//provide native icon fallback and formatted diagnostics

package yugen.graphics;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Lines;
import mindustry.graphics.MultiPacker;
import mindustry.graphics.MultiPacker.PageType;
import yugen.systems.mechanical.MechanicalProvider;
import yugen.systems.mechanical.MechanicalTopology;
import yugen.systems.mechanical.MechanicalTopology.Port;
import yugen.systems.pressure.PressureProvider;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.world.Block;
import yugen.systems.pressure.PressureChamber.Fluid;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class IndustrialVisuals{
    private IndustrialVisuals(){}
    private static final ThreadLocal<DecimalFormat> format=ThreadLocal.withInitial(()->new DecimalFormat("0.#",DecimalFormatSymbols.getInstance(Locale.ROOT)));
    public static String number(double n){return Double.isFinite(n)?format.get().format(Math.abs(n)<0.05?0:n):"?";}
    public static String name(Fluid f){
        if(f==null)return Core.bundle.get("eschaton.empty","Empty");
        var liquid=Vars.content.liquids().find(l->l.name.equals(f.name()));
        return liquid==null?f.name():liquid.localizedName;
    }
    public static TextureRegion base(Block b){return Core.atlas.find("yugen-placeholder-"+b.size+"x"+b.size);}
    public static TextureRegion arrow(){return Core.atlas.find("yugen-placeholder-directional");}
    public static void load(Block b){b.region=base(b);}
    public static void icon(Block b){
        if(!b.fullIcon.found())b.fullIcon=base(b);
        if(!b.uiIcon.found())b.uiIcon=b.fullIcon;
    }
    public static TextureRegion[] icons(Block b,boolean directional){
        return directional&&b.size==1?new TextureRegion[]{b.region,arrow()}:new TextureRegion[]{b.region};
    }
    public static void compose(Block b,MultiPacker packer,boolean directional){
        if(!directional||b.size==1)return;
        var base=packer.get(b.region).crop();
        var mark=packer.get(arrow()).crop();
        try{
            base.draw(mark,(base.width-mark.width)/2,(base.height-mark.height)/2,true);
            packer.add(PageType.main,"block-"+b.name+"-full",base);
        }finally{mark.dispose();base.dispose();}
    }
    public static void ports(Building b){
        float old=Lines.getStroke();
        var color=Draw.getColor().cpy();
        try{
            Lines.stroke(1.4f);
            if(b instanceof MechanicalProvider m){
                Draw.color(Color.orange);
                for(var c:m.mechanicalChannels())for(Port p:c.ports())port(b,m.mechanicalRotation(),p);
            }
            if(b instanceof PressureProvider p){
                Draw.color(Color.sky);
                for(var c:p.pressureChambers())for(Port port:c.definition.ports())port(b,p.pressureRotation(),port);
            }
        }finally{Lines.stroke(old);Draw.color(color);}
    }
    private static void port(Building b,int rotation,Port p){
        var c=MechanicalTopology.contact(b.tileX(),b.tileY(),b.block.size,rotation,p);
        int dx=arc.math.geom.Geometry.d4x(c.face()),dy=arc.math.geom.Geometry.d4y(c.face());
        float x=c.x()*Vars.tilesize+dx*Vars.tilesize*.5f,y=c.y()*Vars.tilesize+dy*Vars.tilesize*.5f;
        float s=p.direction()==MechanicalTopology.Direction.input?-1:1;
        Lines.line(x-dx*3,y-dy*3,x+dx*3,y+dy*3);
        Lines.line(x+dx*s*3,y+dy*s*3,x-dy*2,y+dx*2);
        Lines.line(x+dx*s*3,y+dy*s*3,x+dy*2,y-dx*2);
    }
    public static void verifyAtlas(Block... blocks){
        for(Block b:blocks){
            if(!b.region.found()||!b.fullIcon.found()||!b.uiIcon.found()||b.region!=base(b))
                throw new IllegalStateException("missing industrial atlas region "+b.name);
        }
        if(!arrow().found())throw new IllegalStateException("missing industrial direction overlay");
        arc.util.Log.info("ESCHATON INDUSTRIAL ATLAS PASSED @ blocks",blocks.length);
    }
    public static void draw(Block b,float x,float y,int rotation,boolean directional){
        Draw.rect(b.region,x,y);
        if(directional)Draw.rect(arrow(),x,y,rotation*90f);
    }
    public static void draw(Building b,boolean directional){draw(b.block,b.x,b.y,b.rotation,directional);}
}
