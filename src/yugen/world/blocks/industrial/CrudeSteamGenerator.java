//--- STUFF ---
//define separate water and steam chambers and native coal inventory
//(class GeneratorBuild) plan and commit a bounded fuel credit recipe
//persist unused fuel credit

package yugen.world.blocks.industrial;

import arc.graphics.Color;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.type.Item;
import mindustry.ui.Bar;
import java.util.*;
import yugen.content.YugenLiquids;
import yugen.systems.industrial.SteamRecipe;
import yugen.systems.industrial.IndustrialTelemetry;
import yugen.systems.mechanical.MechanicalTopology.Port;
import yugen.systems.mechanical.MechanicalTopology.Direction;
import yugen.systems.pressure.*;

public class CrudeSteamGenerator extends ChamberBlock{
    public double volume=10,capacity=40,safe=1.8,rupture=3,resistance=.1,rate=20,batch=100,waterRatio=.25;
    public Port inlet=new Port(0,0,2,Direction.input),outlet=new Port(1,0,0,Direction.output);
    public CrudeSteamGenerator(String name){
        super(name);size=2;hasItems=true;itemCapacity=20;buildType=GeneratorBuild::new;
    }
    @Override public void init(){
        SteamRecipe.plan(0,0,batch,waterRatio,rate,0,0);
        definitions=List.of(
            new PressureChamber.Definition(0,volume,capacity,safe,rupture,resistance,1,.5,8,Set.of(fluid(Liquids.water)),List.of(inlet)),
            new PressureChamber.Definition(1,volume,capacity,safe,rupture,resistance,1,.5,8,Set.of(fluid(YugenLiquids.steam)),List.of(outlet)));
        super.init();
    }
    @Override public void setBars(){
        super.setBars();chamberBars(0,"Water");chamberBars(1,"Steam");
        addBar("fuel",(GeneratorBuild b)->new Bar(()->"Fuel: "+number(IndustrialTelemetry.value(b,9,b.credit)/batch)+" coal",()->Color.orange,()->IndustrialTelemetry.fraction(IndustrialTelemetry.value(b,9,b.credit),batch)));
        addBar("production",(GeneratorBuild b)->new Bar(()->"Steam/s: "+number(IndustrialTelemetry.value(b,10,b.actualRate)),()->Color.sky,()->IndustrialTelemetry.fraction(IndustrialTelemetry.value(b,10,b.actualRate),rate)));
    }
    public class GeneratorBuild extends ChamberBuild{
        private double credit,actualRate;
        public double credit(){return credit;}
        public double actualRate(){return actualRate;}
        @Override public boolean acceptItem(Building source,Item item){return item==Items.coal&&items.total()<itemCapacity&&(source==null||source.team==team);}
        @Override public void handleItem(Building source,Item item){if(acceptItem(source,item))items.add(item,1);}
        @Override public int acceptStack(Item item,int amount,Teamc source){
            return item==Items.coal&&(source==null||source.team()==team)?Math.max(0,Math.min(amount,itemCapacity-items.total())):0;
        }
        @Override public void handleStack(Item item,int amount,Teamc source){
            if(item==Items.coal&&amount>0&&(source==null||source.team()==team))items.add(item,acceptStack(item,amount,source));
        }
        @Override public int productionOrder(){return 1;}
        @Override public void pressureProduction(double h,PressureManager.Ledger ledger){
            actualRate=0;if(!authoritative()||h<=0)return;
            var w=chambers.get(0);var s=chambers.get(1);var steam=fluid(YugenLiquids.steam);
            int coal=items.get(Items.coal);
            double head=Math.max(0,Math.min(capacity,s.definition.law(steam).quantity(safe))-s.quantity());
            var recipe=SteamRecipe.plan(credit,coal,batch,waterRatio,rate*h,w.quantity(),head);
            if(recipe.steam()<=0)return;
            var add=ChamberChange.injection(s,steam,recipe.steam(),safe);
            double intendedWater=add.difference()*waterRatio;
            if(intendedWater<=0||intendedWater>w.quantity())return;
            double nextWater=w.quantity()-intendedWater;
            if(w.quantity()-nextWater<intendedWater)nextWater=Math.nextDown(nextWater);
            if(nextWater<0)return;
            var take=ChamberChange.plan(w,w.fluid(),nextWater);
            double x=add.difference(),water=-take.difference();
            //reject unrepresentable production rather than inventing resources
            if(x<=0||water<=0||water<intendedWater||x>recipe.steam()||
                Math.abs(x*waterRatio-water)>Math.ulp(w.quantity())*4+Math.ulp(x*waterRatio)*4)return;
            double next=credit+recipe.coal()*batch-x;
            if(next<0||next>batch||next==credit&&recipe.coal()==0||!take.valid()||!add.valid()||items.get(Items.coal)!=coal)return;
            var waterFluid=w.fluid();
            take.commit();add.commit();items.remove(Items.coal,recipe.coal());credit=next;
            ledger.drain(waterFluid,water,PressureManager.Reason.recipeWater);ledger.inject(steam,x,PressureManager.Reason.recipeSteam);actualRate=x/h;
        }
        @Override public void write(Writes out){super.write(out);out.d(credit);}
        @Override public void read(Reads in,byte revision){
            super.read(in,revision);if(revision>=1){double v=in.d();credit=Double.isFinite(v)&&v>=0&&v<=batch?v:0;}
        }
    }
}
