//--- STUFF ---
//define the native drill and its exact mechanical input
//(class CrankBuild) snapshot independent readiness and plan bounded mining
//retain native item dumping without native mining advancement
//persist ore identity alongside native progress

package yugen.world.blocks.mechanical;

import arc.graphics.Color;
import yugen.graphics.IndustrialVisuals;
import yugen.systems.industrial.IndustrialTelemetry;
import arc.util.Eachable;
import mindustry.entities.units.BuildPlan;

import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.type.Item;
import mindustry.ui.Bar;
import mindustry.world.blocks.production.Drill;
import java.util.List;
import yugen.systems.mechanical.*;
import yugen.systems.mechanical.MechanicalTopology.*;

public class CrudeCrankDrill extends Drill{
    public double baseTorque=8,ratedTorque=20,ratedRPM=120,minRPM=20,minTorque=8;
    private List<Definition> channels;
    public CrudeCrankDrill(String name){
        super(name);size=3;rotate=true;hasLiquids=false;canOverdrive=false;canPickup=false;updateInUnits=false;
        drawMineItem=false;drawRim=false;generateIcons=true;buildType=CrankBuild::new;
    }
    @Override public void init(){
        if(!Double.isFinite(ratedRPM)||ratedRPM<=0||ratedTorque<baseTorque)throw new IllegalArgumentException("drill demand");
        new Demand(true,baseTorque,(ratedTorque-baseTorque)/ratedRPM,minRPM,minTorque);
        channels=List.of(new Definition(0,Role.consumer,List.of(new Port(-1,0,2,Direction.input)),1,0,100,600,100,0));
        MechanicalTopology.validateDefinitions(size,channels);super.init();
    }
    @Override public void load(){super.load();IndustrialVisuals.load(this);}
    @Override public void createIcons(mindustry.graphics.MultiPacker packer){super.createIcons(packer);IndustrialVisuals.compose(this,packer,true);}
    @Override public void loadIcon(){super.loadIcon();IndustrialVisuals.icon(this);}
    @Override public TextureRegion[] icons(){return IndustrialVisuals.icons(this,true);}
    @Override public void drawPlanRegion(BuildPlan plan,Eachable<BuildPlan> list){
        IndustrialVisuals.draw(this,plan.drawx(),plan.drawy(),plan.rotation,true);
        drawPlanConfig(plan,list);
    }
    @Override public void setBars(){
        super.setBars();
        addBar("mechanical-rpm",(CrankBuild b)->new Bar(()->"RPM: "+IndustrialVisuals.number(IndustrialTelemetry.value(b,0,b.result().rpm())),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.value(b,0,b.result().rpm()),ratedRPM)));
        addBar("mechanical-torque",(CrankBuild b)->new Bar(()->"Torque: "+IndustrialVisuals.number(IndustrialTelemetry.value(b,1,b.result().torque())),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.value(b,1,b.result().torque()),ratedTorque)));
    }
    public class CrankBuild extends DrillBuild implements MechanicalProvider{
        private String progressOre="";
        public Result result(){return MechanicalManager.instance.result(this,0);}
        @Override public List<Definition> mechanicalChannels(){return channels;}
        @Override public int mechanicalRotation(){return rotation;}
        public boolean ready(){return enabled&&dominantItem!=null&&dominantItems>0&&items.total()<itemCapacity&&isValid();}
        @Override public Demand mechanicalDemand(int channel){
            return ready()?new Demand(true,baseTorque,(ratedTorque-baseTorque)/ratedRPM,minRPM,minTorque):new Demand(false,0,0,0,0);
        }
        @Override public void created(){super.created();MechanicalManager.instance.changed(this);}
        @Override public void onProximityUpdate(){
            super.onProximityUpdate();
            String ore=dominantItem==null?"":dominantItem.name;
            if(!ore.equals(progressOre)){progress=0;progressOre=ore;}
            MechanicalManager.instance.changed(this);
        }
        @Override public void onRemoved(){MechanicalManager.instance.removed(this);super.onRemoved();}
        @Override public void updateTile(){
            if(timer(timerDump,dumpTime/timeScale))dump(dominantItem!=null&&items.has(dominantItem)?dominantItem:null);
            Result r=result();warmup=r.productive()?(float)Math.min(1,r.rpm()/ratedRPM):0;
            lastDrillSpeed=dominantItem==null?0:warmup*dominantItems/getDrillTime(dominantItem);
        }
        @Override public boolean shouldAmbientSound(){return result().productive();}
        @Override public void draw(){IndustrialVisuals.draw(this,true);}
        @Override public void drawSelect(){super.drawSelect();IndustrialVisuals.ports(this);}
        @Override public Plan planConsumer(int channel,Result result,double seconds){
            if(!ready()||!result.productive())return null;
            Item ore=dominantItem;int count=dominantItems,stored=items.total();float previous=progress;
            double delay=getDrillTime(ore);
            if(!Double.isFinite(delay)||delay<=0||!Float.isFinite(previous)||previous<0)return null;
            DrillProgress planned=DrillProgress.plan(previous,delay,seconds,count,result.rpm(),ratedRPM,itemCapacity-stored);
            int produced=planned.items();
            float next=planned.progress();
            return new Plan(){
                public boolean valid(){return ready()&&dominantItem==ore&&dominantItems==count&&items.total()==stored&&progress==previous;}
                public void commit(){
                    progress=next;progressOre=ore.name;
                    if(produced>0)items.add(ore,produced);
                }
                public void afterCommit(){if(produced>0)produced(ore,produced);}
            };
        }
        @Override public byte version(){return 2;}
        @Override public void write(Writes out){super.write(out);out.str(progressOre);}
        @Override public void read(Reads in,byte revision){
            super.read(in,revision);progressOre=revision>=2?in.str():"";
            if(!Float.isFinite(progress)||progress<0||revision<2)progress=0;
        }
    }
}
