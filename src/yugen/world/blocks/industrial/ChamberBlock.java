//--- STUFF ---
//define shared native isolation and chamber storage
//(class ChamberBuild) register lifecycle and serialize stable fluid names

package yugen.world.blocks.industrial;

import arc.graphics.Color;
import yugen.graphics.IndustrialVisuals;
import yugen.systems.industrial.IndustrialTelemetry;
import arc.graphics.g2d.TextureRegion;
import arc.util.Eachable;
import mindustry.entities.units.BuildPlan;

import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Block;
import java.util.*;
import yugen.systems.pressure.*;
import yugen.systems.pressure.PressureChamber.Fluid;

public abstract class ChamberBlock extends Block{
    protected List<PressureChamber.Definition> definitions=List.of();
    public ChamberBlock(String name){
        super(name);update=true;solid=true;rotate=true;canPickup=false;updateInUnits=false;canOverdrive=false;
        hasLiquids=false;outputsLiquid=false;generateIcons=true;
    }
    @Override public void load(){super.load();IndustrialVisuals.load(this);}
    @Override public void createIcons(mindustry.graphics.MultiPacker packer){super.createIcons(packer);IndustrialVisuals.compose(this,packer,true);}
    @Override public void loadIcon(){super.loadIcon();IndustrialVisuals.icon(this);}
    @Override public TextureRegion[] icons(){return IndustrialVisuals.icons(this,false);}
    @Override public void drawPlanRegion(BuildPlan plan,Eachable<BuildPlan> list){
        IndustrialVisuals.draw(this,plan.drawx(),plan.drawy(),plan.rotation,true);
        drawPlanConfig(plan,list);
    }
    @Override public void setStats(){
        super.setStats();
        double total=0;for(var d:definitions)total+=d.capacity();
        stats.add(mindustry.world.meta.Stat.liquidCapacity,(float)total,mindustry.world.meta.StatUnit.liquidUnits);
    }
    protected static Fluid fluid(Liquid liquid){return new Fluid(liquid.name,liquid.gas);}
    protected static String number(double v){return IndustrialVisuals.number(v);}
    protected void chamberBars(int index,String name){
        addBar(name+"-quantity",(ChamberBuild b)->new Bar(()->name+": "+number(IndustrialTelemetry.quantity(b,index,b.chambers.get(index))),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.quantity(b,index,b.chambers.get(index)),definitions.get(index).capacity())));
        addBar(name+"-pressure",(ChamberBuild b)->new Bar(()->name+" pressure: "+number(IndustrialTelemetry.pressure(b,index,b.chambers.get(index))),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.pressure(b,index,b.chambers.get(index)),definitions.get(index).rupture())));
    }
    public abstract class ChamberBuild extends Building implements PressureProvider{
        @Override public void draw(){IndustrialVisuals.draw(this,true);}
        @Override public void drawSelect(){super.drawSelect();IndustrialVisuals.ports(this);}
        public final List<PressureChamber> chambers=definitions.stream().map(PressureChamber::new).toList();
        @Override public List<PressureChamber> pressureChambers(){return chambers;}
        @Override public int pressureRotation(){return rotation;}
        @Override public void created(){super.created();PressureManager.instance.changed(this);}
        @Override public void onProximityUpdate(){super.onProximityUpdate();PressureManager.instance.changed(this);}
        @Override public void onRemoved(){PressureManager.instance.removed(this);super.onRemoved();}
        @Override public boolean acceptLiquid(Building source,Liquid liquid){return false;}
        @Override public void handleLiquid(Building source,Liquid liquid,float amount){}
        @Override public void transferLiquid(Building next,float amount,Liquid liquid){}
        @Override public void dumpLiquid(Liquid liquid,float scaling,int outputDir){}
        @Override public float moveLiquidForward(boolean leaks,Liquid liquid){return 0;}
        @Override public float moveLiquid(Building next,Liquid liquid){return 0;}
        protected boolean authoritative(){return !Vars.net.client()&&enabled&&isValid()&&chambers.stream().noneMatch(PressureChamber::ruptured);}
        @Override public byte version(){return 1;}
        @Override public void write(Writes out){
            super.write(out);
            for(var c:chambers){out.str(c.fluid()==null?"":c.fluid().name());out.d(c.quantity());}
        }
        @Override public void read(Reads in,byte revision){
            super.read(in,revision);if(revision<1)return;
            for(var c:chambers){
                String name=in.str();double q=in.d();
                try{c.restore(c.definition.fluid(name),q);}
                catch(IllegalArgumentException e){c.restore(null,0);arc.util.Log.warn("ESCHATON invalid chamber at @",pos());}
            }
        }
    }
}
