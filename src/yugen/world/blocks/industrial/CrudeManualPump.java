//--- STUFF ---
//detect water within the native footprint
//(class PumpBuild) expose a sustained interaction control
//commit regulated extraction only with a valid operator

package yugen.world.blocks.industrial;

import arc.graphics.Color;
import arc.input.KeyCode;
import arc.scene.event.*;
import arc.scene.ui.layout.Table;
import mindustry.content.Liquids;
import mindustry.game.Team;
import mindustry.ui.Bar;
import mindustry.world.Tile;
import java.util.*;
import yugen.systems.industrial.PumpInteraction;
import yugen.systems.mechanical.MechanicalTopology.Port;
import yugen.systems.mechanical.MechanicalTopology.Direction;
import yugen.systems.pressure.*;

public class CrudeManualPump extends ChamberBlock{
    public double volume=10,capacity=30,safe=1.8,rupture=2,resistance=.1,rate=6,interactionRange=6,leaseTimeout=.5;
    public Port outlet=new Port(1,0,0,Direction.output);
    public CrudeManualPump(String name){
        super(name);size=3;configurable=true;buildType=PumpBuild::new;
    }
    @Override public void init(){
        if(!Double.isFinite(rate)||rate<0||!Double.isFinite(interactionRange)||interactionRange<=0||!Double.isFinite(leaseTimeout)||leaseTimeout<=0)
            throw new IllegalArgumentException("pump settings");
        definitions=List.of(new PressureChamber.Definition(0,volume,capacity,safe,rupture,resistance,1,.5,8,Set.of(fluid(Liquids.water)),List.of(outlet)));
        super.init();
    }
    public double floorMultiplier(Tile anchor){
        if(anchor==null)return 0;
        double sum=0;int lo=-(size-1)/2,hi=size/2;
        for(int x=lo;x<=hi;x++)for(int y=lo;y<=hi;y++){
            Tile t=anchor.nearby(x,y);if(t==null)return 0;
            var f=t.floor();
            if(f.liquidDrop!=null&&f.liquidDrop!=Liquids.water)return 0;
            if(f.liquidDrop==Liquids.water)sum+=Math.max(0,f.liquidMultiplier);
        }
        return sum;
    }
    @Override public boolean canPlaceOn(Tile tile,Team team,int rotation){return super.canPlaceOn(tile,team,rotation)&&floorMultiplier(tile)>0;}
    @Override public void setBars(){
        super.setBars();chamberBars(0,"Water");
        addBar("extraction",(PumpBuild b)->new Bar(()->"Water/s: "+number(b.actualRate),()->Color.sky,()->b.actualRate>0?1f:0f));
        addBar("operator",(PumpBuild b)->new Bar(()->PumpInteraction.active(b)?"Manual operation":"Hold to pump",()->Color.gray,()->PumpInteraction.active(b)?1f:0f));
    }
    public class PumpBuild extends ChamberBuild{
        private double actualRate;
        public double range(){return interactionRange;}
        public double timeout(){return leaseTimeout;}
        public double actualRate(){return actualRate;}
        @Override public void buildConfiguration(Table table){
            var button=table.button("Hold to pump",()->{}).size(170,60).get();
            button.addListener(new InputListener(){
                private int active=-1;
                @Override public boolean touchDown(InputEvent e,float x,float y,int pointer,KeyCode key){
                    if(active!=-1)return false;active=pointer;PumpInteraction.hold(PumpBuild.this,pointer);return true;
                }
                @Override public void touchUp(InputEvent e,float x,float y,int pointer,KeyCode key){
                    if(pointer==active){active=-1;PumpInteraction.release(PumpBuild.this);}
                }
            });
        }
        @Override public void onConfigureClosed(){PumpInteraction.release(this);super.onConfigureClosed();}
        @Override public void onRemoved(){PumpInteraction.removed(this);super.onRemoved();}
        @Override public void pressureProduction(double h,PressureManager.Ledger ledger){
            actualRate=0;
            if(!authoritative()||!PumpInteraction.active(this)||h<=0)return;
            var c=chambers.get(0);var water=fluid(Liquids.water);
            double limit=Math.min(capacity,c.definition.law(water).quantity(safe));
            double q=Math.max(c.quantity(),Math.min(limit,c.quantity()+rate*floorMultiplier(tile)*h));
            var change=ChamberChange.plan(c,water,q);
            if(change.valid()&&change.difference()>0){change.commit();ledger.inject(water,change.difference());actualRate=change.difference()/h;}
        }
    }
}
