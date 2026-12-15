package yugen.content;

import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import yugen.world.blocks.animation.TestHatchBlock;
import yugen.world.blocks.animation.TestTurretBlock;

public final class YugenBlocks{
    public static Block testHatch,testTurret;

    private YugenBlocks(){}

    public static void load(){
        testHatch = new TestHatchBlock("test-hatch"){{
            requirements(Category.effect, BuildVisibility.sandboxOnly, ItemStack.with());
            alwaysUnlocked = true;
            fullOverride = "yugen-test-hatch-base";
            generateIcons = false;
        }};
        testTurret=new TestTurretBlock("test-turret"){{
            requirements(Category.turret,BuildVisibility.sandboxOnly,ItemStack.with());
            alwaysUnlocked=true;
        }};
    }
}
