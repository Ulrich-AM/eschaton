//--- STUFF ---
//define configurable transmission content and native bars
//(function init) construct immutable channel layouts
//(class MechanicalBuild) bridge native lifecycle to shared registry

package yugen.world.blocks.mechanical;

import arc.graphics.Color;
import yugen.graphics.IndustrialVisuals;
import yugen.systems.industrial.IndustrialTelemetry;
import arc.graphics.g2d.TextureRegion;
import arc.util.Eachable;
import mindustry.entities.units.BuildPlan;

import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.gen.Building;
import mindustry.ui.Bar;
import mindustry.world.Block;
import java.util.List;
import yugen.systems.mechanical.*;
import yugen.systems.mechanical.MechanicalTopology.*;

public class MechanicalBlock extends Block{
    public enum Kind{shaft,splitter,junction,source,consumer}
    public final Kind kind;
    public double maxTorque=100,maxRPM=600,maxStress=100,stressCoefficient=1;
    public double torqueWeight=.7,rpmWeight=.3;
    public int defaultBase=8,defaultRated=20,defaultRatedRPM=120,defaultMinRPM=20,defaultMinTorque=8;
    public int defaultRPM=120,defaultTorque=100,defaultPower=1000;
    public int capabilityLimit=100000;
    private List<Definition> channels;
    public MechanicalBlock(String name,Kind kind){
        super(name);this.kind=kind;
        size=1;conveyorPlacement=kind==Kind.shaft||kind==Kind.splitter;update=true;solid=true;rotate=kind!=Kind.junction;canPickup=false;updateInUnits=false;canOverdrive=false;
        buildType=MechanicalBuild::new;
        configurable=kind==Kind.source||kind==Kind.consumer;saveConfig=configurable;
        if(configurable)config(String.class,(MechanicalBuild b,String s)->b.apply(s));
    }
    private Port port(int face,Direction d){return new Port(0,0,face,d);}
    private Definition definition(int i,Role role,int in,int out,Port... ports){
        return new Definition(i,role,List.of(ports),in,out,maxTorque,maxRPM,maxStress,stressCoefficient);
    }
    @Override public void init(){
        channels=switch(kind){
            case shaft->List.of(definition(0,Role.transmission,1,1,port(2,Direction.input),port(1,Direction.input),port(3,Direction.input),port(0,Direction.output)));
            case splitter->List.of(definition(0,Role.transmission,1,3,port(2,Direction.input),port(0,Direction.output),port(1,Direction.output),port(3,Direction.output)));
            case junction->List.of(definition(0,Role.transmission,1,1,port(0,Direction.both),port(2,Direction.both)),
                definition(1,Role.transmission,1,1,port(1,Direction.both),port(3,Direction.both)));
            case source->List.of(definition(0,Role.source,0,1,port(0,Direction.output)));
            case consumer->List.of(definition(0,Role.consumer,1,0,port(2,Direction.input)));
        };MechanicalTopology.validateDefinitions(size,channels);super.init();
    }
    @Override public void load(){super.load();IndustrialVisuals.load(this);}
    @Override public void loadIcon(){super.loadIcon();IndustrialVisuals.icon(this);}
    @Override public TextureRegion[] icons(){return IndustrialVisuals.icons(this,kind!=Kind.junction);}
    @Override public void drawPlanRegion(BuildPlan plan,Eachable<BuildPlan> list){
        IndustrialVisuals.draw(this,plan.drawx(),plan.drawy(),plan.rotation,kind!=Kind.junction);
        drawPlanConfig(plan,list);
    }
    @Override public void setBars(){
        super.setBars();
        if(kind==Kind.junction)return;
        addBar("mechanical-torque",(MechanicalBuild b)->new Bar(()->"Torque: "+IndustrialVisuals.number(IndustrialTelemetry.value(b,1,b.result(0).torque())),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.value(b,1,b.result(0).torque()),maxTorque)));
        addBar("mechanical-rpm",(MechanicalBuild b)->new Bar(()->"RPM: "+IndustrialVisuals.number(IndustrialTelemetry.value(b,0,b.result(0).rpm())),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.value(b,0,b.result(0).rpm()),maxRPM)));
        addBar("mechanical-stress",(MechanicalBuild b)->new Bar(()->"Stress: "+IndustrialVisuals.number(IndustrialTelemetry.value(b,2,b.result(0).stress())),()->Color.orange,()->IndustrialTelemetry.fraction(IndustrialTelemetry.value(b,2,b.result(0).stress()),maxStress)));
        if(kind==Kind.source||kind==Kind.consumer){
            addBar("requested",(MechanicalBuild b)->new Bar(()->"Requested torque: "+b.result(0).requestedTorque(),()->Color.sky,()->0f));
            addBar("delivered",(MechanicalBuild b)->new Bar(()->"Delivered power: "+b.result(0).power(),()->Color.sky,()->0f));
        }
        if(kind==Kind.source){
            addBar("cap-torque",(MechanicalBuild b)->new Bar(()->"Available torque limit: "+b.torque,()->Color.sky,()->(float)b.torque/capabilityLimit));
            addBar("cap-power",(MechanicalBuild b)->new Bar(()->"Available power: "+b.power,()->Color.sky,()->(float)b.power/capabilityLimit));
            addBar("cap-rpm",(MechanicalBuild b)->new Bar(()->"Target RPM: "+b.rpm,()->Color.sky,()->(float)b.rpm/capabilityLimit));
        }
    }
    public class MechanicalBuild extends Building implements MechanicalProvider{
        @Override public void draw(){IndustrialVisuals.draw(this,kind!=Kind.junction);}
        @Override public void drawSelect(){super.drawSelect();IndustrialVisuals.ports(this);}
        public int rpm=defaultRPM,torque=defaultTorque,power=defaultPower;
        public int base=defaultBase,rated=defaultRated,ratedRPM=defaultRatedRPM,minRPM=defaultMinRPM,minTorque=defaultMinTorque;
        @Override public double torqueStressWeight(){return torqueWeight;}
        @Override public double rpmStressWeight(){return rpmWeight;}
        @Override public Demand mechanicalDemand(int ch){return enabled?new Demand(true,base,(rated-base)/(double)ratedRPM,minRPM,minTorque):new Demand(false,0,0,0,0);}
        @Override public List<Definition> mechanicalChannels(){return channels;}
        @Override public int mechanicalRotation(){return kind==Kind.junction?0:rotation;}
        @Override public Capability mechanicalCapability(int channel){return new Capability(rpm,torque,power,enabled);}
        public Result result(int channel){return MechanicalManager.instance.result(this,channel);}
        @Override public void created(){super.created();MechanicalManager.instance.changed(this);}
        @Override public void onProximityUpdate(){super.onProximityUpdate();MechanicalManager.instance.changed(this);}
        @Override public void onRemoved(){MechanicalManager.instance.removed(this);super.onRemoved();}
        private boolean valid(int v){return v>=0&&v<=capabilityLimit;}
        private void apply(String value){
            if(value==null||value.length()>80)return;
            String[] parts=value.split(",",-1);
            if(kind==Kind.consumer){
                if(parts.length!=5)return;
                try{
                    int[] v=new int[5];for(int i=0;i<5;i++){v[i]=Integer.parseInt(parts[i]);if(!valid(v[i]))return;}
                    if(v[1]<v[0]||v[2]==0||v[0]+(v[1]-v[0])/(double)v[2]*v[3]<v[4])return;
                    base=v[0];rated=v[1];ratedRPM=v[2];minRPM=v[3];minTorque=v[4];
                }catch(NumberFormatException ignored){}
                return;
            }
            if(parts.length!=3)return;
            try{
                int n=Integer.parseInt(parts[0]),t=Integer.parseInt(parts[1]),p=Integer.parseInt(parts[2]);
                if(valid(n)&&valid(t)&&valid(p)){rpm=n;torque=t;power=p;}
            }catch(NumberFormatException ignored){}
        }
        @Override public Object config(){return kind==Kind.source?rpm+","+torque+","+power:kind==Kind.consumer?base+","+rated+","+ratedRPM+","+minRPM+","+minTorque:null;}
        @Override public void buildConfiguration(Table table){
            if(kind==Kind.consumer){
                String[] labels={"Base torque","Rated torque","Rated RPM","Minimum RPM","Minimum torque"};
                String[] values=((String)config()).split(",");
                arc.scene.ui.TextField[] fields=new arc.scene.ui.TextField[5];
                for(int i=0;i<5;i++){table.add(labels[i]);fields[i]=table.field(values[i],s->{}).width(100).get();table.row();}
                table.button("Apply",()->configure(String.join(",",java.util.Arrays.stream(fields).map(f->f.getText()).toArray(String[]::new)))).colspan(2);
                return;
            }
            if(kind!=Kind.source)return;
            table.table(t->{
                t.add("Target RPM");var n=t.field(""+rpm,s->{}).width(100).get();t.row();
                t.add("Torque limit");var q=t.field(""+torque,s->{}).width(100).get();t.row();
                t.add("Available power");var p=t.field(""+power,s->{}).width(100).get();t.row();
                t.button("Apply",()->configure(n.getText()+","+q.getText()+","+p.getText())).colspan(2);
            });
        }
        @Override public byte version(){return 2;}
        @Override public void write(Writes w){super.write(w);if(kind==Kind.source){w.i(rpm);w.i(torque);w.i(power);}else if(kind==Kind.consumer){w.str((String)config());}}
        @Override public void read(Reads r,byte revision){
            super.read(r,revision);
            if(kind==Kind.source&&revision>=1){int n=r.i(),t=r.i(),p=r.i();if(valid(n)&&valid(t)&&valid(p)){rpm=n;torque=t;power=p;}}
            else if(kind==Kind.consumer&&revision>=2)apply(r.str());
        }
    }
}
