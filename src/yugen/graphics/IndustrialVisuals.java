//--- STUFF ---
//resolve shared atlas regions after native loading
//draw footprint and orientation without mutating gameplay
//provide native icon fallback and formatted diagnostics

package yugen.graphics;

import arc.Core;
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
    public static String number(double n){return Double.isFinite(n)?format.get().format(n==0?0:n):"?";}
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
    public static void draw(Block b,float x,float y,int rotation,boolean directional){
        Draw.rect(b.region,x,y);
        if(directional)Draw.rect(arrow(),x,y,rotation*90f);
    }
    public static void draw(Building b,boolean directional){draw(b.block,b.x,b.y,b.rotation,directional);}
}
