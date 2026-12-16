//--- STUFF ---
//define independent steam and mechanical port layouts
//map canonical gear index to nominal torque and rpm
//(class GearBuild) calculate finite steam capability and commit actual work
//persist the canonical gear index and chamber state

package yugen.world.blocks.industrial;

import arc.graphics.Color;
import arc.scene.ui.layout.Table;
import arc.util.io.*;
import mindustry.ui.Bar;
import java.util.*;
import yugen.content.YugenLiquids;
import yugen.systems.industrial.SteamEnergyModel;
import yugen.systems.mechanical.*;
import yugen.systems.mechanical.MechanicalTopology.*;
import yugen.systems.pressure.*;

public class CrudeGearbox extends ChamberBlock{
    public double volume=10,capacity=30,safe=1.8,rupture=2,resistance=.1;
    public double minPressure=.1,intake=12,efficiency=.8,coefficient=1500,referencePressure=.5;
    public double referenceRPM=120,referenceTorque=40,minGear=.5,maxGear=2,maxTorque=100;
    public int gearSteps=100,defaultGear=33;
    public Port inlet=new Port(0,0,2,Direction.input),outlet=new Port(1,0,0,Direction.output);
    private List<Definition> channels;
    public CrudeGearbox(String name){
        super(name);size=2;configurable=true;saveConfig=true;buildType=GearBuild::new;
        config(Integer.class,(GearBuild b,Integer g)->{if(g>=0&&g<=gearSteps)b.gear=g;});
    }
    @Override public void init(){
        new SteamEnergyModel(0,1,efficiency,coefficient,minPressure,intake,1);
        for(double v:new double[]{referencePressure,referenceRPM,referenceTorque,minGear,maxGear,maxTorque})
            if(!Double.isFinite(v)||v<=0)throw new IllegalArgumentException("gearing");
        if(maxGear<=minGear||gearSteps<=0||defaultGear<0||defaultGear>gearSteps)throw new IllegalArgumentException("gearing");
        definitions=List.of(new PressureChamber.Definition(0,volume,capacity,safe,rupture,resistance,1,.5,8,Set.of(fluid(YugenLiquids.steam)),List.of(inlet)));
        channels=List.of(new Definition(0,Role.source,List.of(outlet),0,1,maxTorque,600,100,0));
        MechanicalTopology.validateDefinitions(size,channels);super.init();
    }
    public double ratio(int index){return minGear+(maxGear-minGear)*index/gearSteps;}
    @Override public void setBars(){
        super.setBars();chamberBars(0,"Steam");
        addBar("gear",(GearBuild b)->new Bar(()->"Gear: "+number(ratio(b.gear))+" | target RPM "+number(b.target()),()->Color.sky,()->(float)b.gear/gearSteps));
        addBar("capacity",(GearBuild b)->new Bar(()->"Available torque: "+number(b.mechanicalCapability(0,1d/60).maxTorque()),()->Color.sky,()->(float)(b.mechanicalCapability(0,1d/60).maxTorque()/maxTorque)));
        addBar("rpm",(GearBuild b)->new Bar(()->"RPM: "+number(b.result().rpm()),()->Color.sky,()->(float)Math.min(1,b.result().rpm()/referenceRPM)));
        addBar("torque",(GearBuild b)->new Bar(()->"Torque: "+number(b.result().torque()),()->Color.sky,()->(float)Math.min(1,b.result().torque()/maxTorque)));
        addBar("power",(GearBuild b)->new Bar(()->"Delivered power: "+number(b.result().power()),()->Color.sky,()->b.result().power()>0?1f:0f));
        addBar("available-power",(GearBuild b)->new Bar(()->"Available power: "+number(b.mechanicalCapability(0,1d/60).power()),()->Color.sky,()->1f));
        addBar("status",(GearBuild b)->new Bar(()->b.result().status().name(),()->Color.gray,()->b.result().rpm()>0?1f:0f));
        addBar("steam-use",(GearBuild b)->new Bar(()->"Steam/s: "+number(b.actualRate),()->Color.sky,()->(float)Math.min(1,b.actualRate/intake)));
    }
    public class GearBuild extends ChamberBuild implements MechanicalProvider{
        public int gear=defaultGear;
        private double actualRate;
        public double actualRate(){return actualRate;}
        @Override public void beginMechanicalStep(){actualRate=0;}
        public double target(){return referenceRPM/ratio(gear);}
        public Result result(){return MechanicalManager.instance.result(this,0);}
        @Override public List<Definition> mechanicalChannels(){return channels;}
        @Override public int mechanicalRotation(){return rotation;}
        @Override public void created(){super.created();MechanicalManager.instance.changed(this);}
        @Override public void onProximityUpdate(){super.onProximityUpdate();MechanicalManager.instance.changed(this);}
        @Override public void onRemoved(){MechanicalManager.instance.removed(this);super.onRemoved();}
        private SteamEnergyModel model(double h){
            var c=chambers.get(0);return new SteamEnergyModel(c.quantity(),c.definition.law(fluid(YugenLiquids.steam)).slope(),efficiency,coefficient,minPressure,intake,h);
        }
        @Override public Capability mechanicalCapability(int channel,double h){
            var c=chambers.get(0);
            if(!authoritative()||c.fluid()==null||h<=0)return new Capability(target(),0,0,false);
            double torque=Math.min(maxTorque,referenceTorque*ratio(gear)*Math.min(1,c.pressure()/referencePressure));
            double power=model(h).power();return new Capability(target(),torque,power,power>0&&torque>0);
        }
        @Override public Plan planSource(int channel,Capability snapshot,double work,double h){
            if(!snapshot.equals(mechanicalCapability(channel,h)))return null;
            if(work==0)return NONE;
            try{
                var c=chambers.get(0);var m=model(h);double amount=m.expenditure(work);
                var change=ChamberChange.plan(c,c.fluid(),c.quantity()-amount);int setting=gear;
                if(-change.difference()<=0||m.work(-change.difference())<work)return null;
                return new Plan(){
                    public boolean valid(){return gear==setting&&authoritative()&&change.valid();}
                    public void commit(){
                        var f=c.fluid();change.commit();PressureManager.instance.ledger().drain(f,-change.difference());
                        actualRate=-change.difference()/h;
                    }
                };
            }catch(IllegalArgumentException e){return null;}
        }
        @Override public Object config(){return gear;}
        @Override public void buildConfiguration(Table table){
            table.add("Target RPM").row();
            var rpm=table.slider(0,gearSteps,1,gearSteps-gear,v->configure(gearSteps-Math.round(v))).width(170).get();
            table.row();table.add("Nominal torque").row();
            var torque=table.slider(0,gearSteps,1,gear,v->configure(Math.round(v))).width(170).get();
            table.row();table.label(()->"RPM "+number(target())+" | torque "+number(referenceTorque*ratio(gear)));
            //suppress change events when reflecting the authoritative canonical setting
            rpm.update(()->{if(!rpm.isDragging()){rpm.setProgrammaticChangeEvents(false);rpm.setValue(gearSteps-gear);}});
            torque.update(()->{if(!torque.isDragging()){torque.setProgrammaticChangeEvents(false);torque.setValue(gear);}});
        }
        @Override public void write(Writes out){super.write(out);out.i(gear);}
        @Override public void read(Reads in,byte revision){super.read(in,revision);if(revision>=1){int g=in.i();if(g>=0&&g<=gearSteps)gear=g;}}
    }
}
