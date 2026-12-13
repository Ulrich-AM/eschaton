package yugen.content;

import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import yugen.world.blocks.animation.AnimatedHatchBlock;

public final class YugenBlocks{
    public static Block animatedHatch;

    private YugenBlocks(){}

    public static void load(){
        animatedHatch = new AnimatedHatchBlock("animated-hatch"){{
            requirements(Category.effect, BuildVisibility.sandboxOnly, ItemStack.with());
            alwaysUnlocked = true;
            size = 3;
            fullOverride = "silicon-crucible";
            generateIcons = false;
        }};
    }
}
