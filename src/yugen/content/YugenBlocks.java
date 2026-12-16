package yugen.content;

import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.content.Items;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import yugen.world.blocks.mechanical.MechanicalBlock;
import yugen.world.blocks.mechanical.MechanicalBlock.Kind;

public final class YugenBlocks{
    public static Block crudeDriveshaft,crudeSplitter,crudeJunction,mechanicalTestSource,mechanicalTestConsumer;
    private YugenBlocks(){}
    public static void load(){
        crudeDriveshaft=create("crude-driveshaft",Kind.shaft,false);
        crudeSplitter=create("crude-splitter",Kind.splitter,false);
        crudeJunction=create("crude-junction",Kind.junction,false);
        mechanicalTestSource=create("mechanical-test-source",Kind.source,true);
        mechanicalTestConsumer=create("mechanical-test-consumer",Kind.consumer,true);
    }
    private static Block create(String name,Kind kind,boolean test){
        MechanicalBlock b=new MechanicalBlock(name,kind);
        b.health=100;b.alwaysUnlocked=true;b.generateIcons=false;
        b.requirements(Category.distribution,test?BuildVisibility.sandboxOnly:BuildVisibility.shown,test?ItemStack.with():ItemStack.with(Items.copper,1));
        return b;
    }
}
