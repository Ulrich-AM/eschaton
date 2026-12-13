package yugen.content;

import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import yugen.world.blocks.animation.TestHatchBlock;

public final class YugenBlocks{
    public static Block testHatch;

    private YugenBlocks(){}

    public static void load(){
        testHatch = new TestHatchBlock("test-hatch"){{
            requirements(Category.effect, BuildVisibility.sandboxOnly, ItemStack.with());
            alwaysUnlocked = true;
            fullOverride = "yugen-test-hatch-base";
            generateIcons = false;
        }};
    }
}
