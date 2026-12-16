//--- STUFF ---
//define the native drill and its exact mechanical input
//(class CrankBuild) snapshot independent readiness and plan bounded mining
//retain native item dumping without native mining advancement
//persist ore identity alongside native progress

package yugen.world.blocks.mechanical;

import arc.graphics.Color;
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
        drawMineItem=false;drawRim=false;generateIcons=false;buildType=CrankBuild::new;
    }
    @Override public void init(){
        if(!Double.isFinite(ratedRPM)||ratedRPM<=0||ratedTorque<baseTorque)throw new IllegalArgumentException("drill demand");
        new Demand(true,baseTorque,(ratedTorque-baseTorque)/ratedRPM,minRPM,minTorque);
        channels=List.of(new Definition(0,Role.consumer,List.of(new Port(-1,0,2,Direction.input)),1,0,100,600,100,0));
        MechanicalTopology.validateDefinitions(size,channels);super.init();
    }
    @Override public TextureRegion[] icons(){return new TextureRegion[]{region};}
    @Override public void setBars(){
        super.setBars();
        addBar("mechanical-rpm",(CrankBuild b)->new Bar(()->"RPM: "+b.result().rpm(),()->Color.sky,()->(float)Math.min(1,b.result().rpm()/ratedRPM)));
        addBar("mechanical-torque",(CrankBuild b)->new Bar(()->"Torque: "+b.result().torque(),()->Color.sky,()->(float)Math.min(1,b.result().torque()/ratedTorque)));
        addBar("mechanical-status",(CrankBuild b)->new Bar(()->b.ready()?b.result().status().name():"Idle / output full",()->Color.gray,()->b.result().productive()?1f:0f));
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
        @Override public void draw(){Draw.rect(region,x,y);}
        @Override public Plan planConsumer(int channel,Result result,double seconds){
            if(!ready()||!result.productive())return null;
            Item ore=dominantItem;int count=dominantItems,stored=items.total();float previous=progress;
            double delay=getDrillTime(ore);
            if(!Double.isFinite(delay)||delay<=0||!Float.isFinite(previous)||previous<0)return null;
            double total=previous+seconds*60*count*Math.min(1,result.rpm()/ratedRPM);
            int free=itemCapacity-stored;
            int produced=(int)Math.min(free,Math.floor(total/delay));
            float next=produced==free?0:(float)Math.min(Math.nextDown((float)delay),Math.max(0,total-produced*delay));
            return new Plan(){
                public boolean valid(){return ready()&&dominantItem==ore&&dominantItems==count&&items.total()==stored&&progress==previous;}
                public void commit(){
                    progress=next;progressOre=ore.name;
                    if(produced>0){items.add(ore,produced);produced(ore,produced);}
                }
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
