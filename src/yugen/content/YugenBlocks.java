package yugen.content;

import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.content.Items;
import mindustry.world.Block;
import yugen.world.blocks.industrial.*;
import yugen.world.blocks.fluid.PressureBlock;
import mindustry.world.meta.BuildVisibility;
import yugen.world.blocks.mechanical.MechanicalBlock;
import yugen.world.blocks.mechanical.DirectMechanicalBlock;
import yugen.world.blocks.mechanical.CrudeCrankDrill;
import yugen.world.blocks.mechanical.MechanicalBlock.Kind;

public final class YugenBlocks{
    public static Block crudeDriveshaft,crudeSplitter,crudeJunction,mechanicalTestSource,mechanicalTestConsumer,crudeCrankDrill,crudePipe,pressureTestSource,pressureTestSink,crudeSteamGenerator,crudeManualPump,crudeGearbox,crudeConveyor;
    private YugenBlocks(){}
    public static void load(){load(false);}
    public static void load(boolean initial){
        crudeConveyor=new CrudeConveyor("crude-conveyor"){{
            health=50;alwaysUnlocked=true;requirements(Category.distribution,ItemStack.with(Items.copper,1));
        }};
        crudeManualPump=new CrudeManualPump("crude-manual-pump"){{
            health=300;alwaysUnlocked=true;requirements(Category.liquid,ItemStack.with(Items.copper,10));
        }};
        crudeGearbox=new CrudeGearbox("crude-gearbox"){{
            health=250;alwaysUnlocked=true;requirements(Category.production,ItemStack.with(Items.copper,10));
        }};
        crudeSteamGenerator=new CrudeSteamGenerator("crude-steam-generator"){{
            health=250;alwaysUnlocked=true;requirements(Category.production,ItemStack.with(Items.copper,10));
        }};
        crudePipe=pressure("crude-pipe",PressureBlock.Kind.pipe,false);
        pressureTestSource=pressure("pressure-test-source",PressureBlock.Kind.source,true);
        pressureTestSink=pressure("pressure-test-sink",PressureBlock.Kind.sink,true);
        crudeDriveshaft=initial?new DirectMechanicalBlock("crude-driveshaft",false):create("crude-driveshaft",Kind.shaft,false);
        crudeSplitter=create("crude-splitter",Kind.splitter,false);
        crudeJunction=create("crude-junction",Kind.junction,false);
        mechanicalTestSource=initial?new DirectMechanicalBlock("mechanical-test-source",true):create("mechanical-test-source",Kind.source,true);
        mechanicalTestConsumer=create("mechanical-test-consumer",Kind.consumer,true);
        crudeCrankDrill=new CrudeCrankDrill("crude-crank-drill"){{
            health=300;tier=2;drillTime=300;itemCapacity=20;alwaysUnlocked=true;
            requirements(Category.production,ItemStack.with(Items.copper,10));
        }};
        if(initial){
            for(Block b:new Block[]{crudeConveyor,crudeSplitter,crudeJunction,mechanicalTestConsumer,crudeCrankDrill,crudePipe,
                pressureTestSource,pressureTestSink,crudeSteamGenerator,crudeManualPump,crudeGearbox})b.buildVisibility=BuildVisibility.hidden;
        }
    }
    private static Block pressure(String name,PressureBlock.Kind kind,boolean test){
        PressureBlock b=new PressureBlock(name,kind);
        b.health=100;b.alwaysUnlocked=true;
        if(kind==PressureBlock.Kind.pipe)b.resistance=.1;
        if(kind==PressureBlock.Kind.source){b.capacity=80;b.safePressure=4;b.rupturePressure=5;}
        b.requirements(Category.liquid,test?BuildVisibility.sandboxOnly:BuildVisibility.shown,test?ItemStack.with():ItemStack.with(Items.copper,1));
        return b;
    }
    private static Block create(String name,Kind kind,boolean test){
        MechanicalBlock b=new MechanicalBlock(name,kind);
        b.health=100;b.alwaysUnlocked=true;b.generateIcons=true;
        if(kind==Kind.shaft||kind==Kind.splitter||kind==Kind.junction)b.stressCoefficient=20;
        b.requirements(Category.distribution,test?BuildVisibility.sandboxOnly:BuildVisibility.shown,test?ItemStack.with():ItemStack.with(Items.copper,1));
        return b;
    }
}
