//--- STUFF ---
//define independent chamber and directional test ports
//(class PressureBuild) expose configuration and custom inventory
//block native liquid transfers and persist chamber identity

package yugen.world.blocks.fluid;

import arc.graphics.Color;
import yugen.graphics.IndustrialVisuals;
import yugen.systems.industrial.IndustrialTelemetry;
import arc.graphics.g2d.TextureRegion;
import arc.util.Eachable;
import mindustry.entities.units.BuildPlan;

import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Liquids;
import mindustry.gen.Building;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.blocks.ItemSelection;
import java.util.*;
import yugen.systems.pressure.*;
import yugen.systems.pressure.PressureChamber.*;
import yugen.systems.mechanical.MechanicalTopology.Port;
import yugen.systems.mechanical.MechanicalTopology.Direction;

public class PressureBlock extends Block{
    public enum Kind{pipe,source,sink}
    public final Kind kind;
    public double volume=10,capacity=30,safePressure=1,rupturePressure=2,resistance=1,gasK=0,liquidK=0,stiffness=0;
    public double outletResistance=1;
    public int defaultRate=10,defaultTarget=50,maximumRate=10000;
    private Definition chamberDefinition;
    public PressureBlock(String name,Kind kind){
        super(name);this.kind=kind;
        size=1;solid=true;update=true;rotate=true;conveyorPlacement=kind==Kind.pipe;hasLiquids=false;outputsLiquid=false;
        canPickup=false;updateInUnits=false;canOverdrive=false;generateIcons=true;
        configurable=kind!=Kind.pipe;saveConfig=configurable;
        buildType=PressureBuild::new;
        if(configurable)config(String.class,(PressureBuild b,String s)->b.apply(s));
    }
    @Override public void init(){
        if(!Double.isFinite(outletResistance)||outletResistance<=0||!Double.isFinite(1/outletResistance))throw new IllegalArgumentException("outlet resistance");
        Set<Fluid> fluids=new HashSet<>();
        for(Liquid l:Vars.content.liquids())fluids.add(new Fluid(l.name,l.gas));
        List<Port> ports=new ArrayList<>();
        if(kind==Kind.pipe)for(int i=0;i<4;i++)ports.add(new Port(0,0,i,i==0?Direction.output:Direction.input));
        else ports.add(new Port(0,0,kind==Kind.source?0:2,kind==Kind.source?Direction.output:Direction.input));
        chamberDefinition=new Definition(0,volume,capacity,safePressure,rupturePressure,resistance,gasK,liquidK,stiffness,fluids,ports);
        super.init();
    }
    @Override public void load(){super.load();IndustrialVisuals.load(this);}
    @Override public void loadIcon(){super.loadIcon();IndustrialVisuals.icon(this);}
    @Override public TextureRegion[] icons(){return IndustrialVisuals.icons(this,true);}
    @Override public void drawPlanRegion(BuildPlan plan,Eachable<BuildPlan> list){
        IndustrialVisuals.draw(this,plan.drawx(),plan.drawy(),plan.rotation,true);
        drawPlanConfig(plan,list);
    }
    @Override public void setStats(){
        super.setStats();stats.add(mindustry.world.meta.Stat.liquidCapacity,(float)capacity,mindustry.world.meta.StatUnit.liquidUnits);
    }
    @Override public void setBars(){
        super.setBars();
        addBar("pressure",(PressureBuild b)->new Bar(()->"Pressure: "+format(IndustrialTelemetry.pressure(b,0,b.chamber)),()->IndustrialTelemetry.pressure(b,0,b.chamber)>=safePressure?Color.orange:Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.pressure(b,0,b.chamber),rupturePressure)));
        addBar("quantity",(PressureBuild b)->new Bar(()->(Double.isFinite(IndustrialTelemetry.quantity(b,0,b.chamber))?IndustrialVisuals.name(IndustrialTelemetry.fluid(b,0,b.chamber)):"Fluid")+": "+format(IndustrialTelemetry.quantity(b,0,b.chamber)),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.quantity(b,0,b.chamber),capacity)));
    }
    private static String format(double v){return IndustrialVisuals.number(v);}
    public class PressureBuild extends Building implements PressureProvider{
        @Override public void draw(){IndustrialVisuals.draw(this,true);}
        @Override public void drawSelect(){super.drawSelect();IndustrialVisuals.ports(this);}
        public final PressureChamber chamber=new PressureChamber(chamberDefinition);
        private final List<PressureChamber> chambers=List.of(chamber);
        private String selected=Liquids.water.name;
        private int rate=defaultRate,target=defaultTarget;
        private Liquid selectedLiquid(){return Vars.content.liquids().find(l->l.name.equals(selected));}
        @Override public List<PressureChamber> pressureChambers(){return chambers;}
        @Override public double outletConductance(int chamberIndex){return kind==Kind.pipe&&chamberIndex==0?1/outletResistance:0;}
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
        @Override public void pressureProduction(double seconds,PressureManager.Ledger ledger){
            if(Vars.net.client()||!enabled||!isValid()||chamber.ruptured())return;
            if(kind==Kind.source){
                Fluid f=chamberDefinition.fluid(selected);
                if(f!=null){var plan=ChamberChange.injection(chamber,f,rate*seconds,target/100d);if(plan.valid()){plan.commit();ledger.inject(f,plan.difference());}}
            }else if(kind==Kind.sink){
                Fluid f=chamber.fluid();var plan=ChamberChange.extraction(chamber,rate*seconds);if(plan.valid()){plan.commit();ledger.drain(f,-plan.difference());}
            }
        }
        private void apply(String s){
            if(s==null||s.length()>256)return;
            String[] p=s.split(",",-1);if(p.length!=3)return;
            try{
                int r=Integer.parseInt(p[1]),t=Integer.parseInt(p[2]);
                if(chamberDefinition.fluid(p[0])!=null&&r>=0&&r<=maximumRate&&t>=0&&t<=Math.round(safePressure*100)){
                    selected=p[0];rate=r;target=t;
                }
            }catch(NumberFormatException ignored){}
        }
        @Override public Object config(){return kind==Kind.pipe?null:selected+","+rate+","+target;}
        @Override public void buildConfiguration(Table table){
            if(kind==Kind.pipe)return;
            if(kind==Kind.source){
                ItemSelection.buildTable(PressureBlock.this,table,Vars.content.liquids(),this::selectedLiquid,l->{
                    if(l!=null)configure(l.name+","+rate+","+PressureProperties.defaultTarget(chamberDefinition.fluid(l.name),safePressure));
                },false);
                table.row();table.label(()->selectedLiquid()==null?selected:selectedLiquid().localizedName);table.row();
                table.label(()->"Target pressure: "+format(target/100d));table.row();
                var pressure=table.slider(0,(int)Math.round(safePressure*100),1,target,v->configure(selected+","+rate+","+Math.round(v))).width(170).get();
                pressure.update(()->{if(!pressure.isDragging())pressure.setValue(target,false);});
                table.row();
            }
            table.add("Rate / second");var r=table.field(""+rate,v->{}).width(100).get();table.row();
            table.button("Apply rate",()->configure(selected+","+r.getText()+","+target)).colspan(2);
        }
        @Override public byte version(){return 1;}
        @Override public void write(Writes out){
            super.write(out);out.str(chamber.fluid()==null?"":chamber.fluid().name());out.d(chamber.quantity());
            out.str(selected+","+rate+","+target);
        }
        @Override public void read(Reads in,byte revision){
            super.read(in,revision);if(revision<1)return;
            String name=in.str();double q=in.d();String config=in.str();
            try{chamber.restore(chamberDefinition.fluid(name),q);}
            catch(IllegalArgumentException e){chamber.restore(null,0);arc.util.Log.warn("ESCHATON invalid pressure chamber contents at @",pos());}
            apply(config);
        }
    }
}
