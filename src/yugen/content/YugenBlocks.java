package yugen.content;

import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.gen.Sounds;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import mindustry.type.Category;
import yugen.world.blocks.electricity.YugenPowerNode;
import yugen.world.blocks.electricity.YugenPowerSource;
import yugen.world.blocks.electricity.YugenSiliconSmelter;

public final class YugenBlocks{
    public static Block powerSource, powerNode, siliconSmelter;

    private YugenBlocks(){}

    public static void load(){
        powerSource = new YugenPowerSource("power-source"){{
            requirements(Category.power, BuildVisibility.sandboxOnly, ItemStack.with());
            alwaysUnlocked = true;
            size = 1;
            fullOverride = "power-source";
            generateIcons = false;
        }};

        powerNode = new YugenPowerNode("power-node"){{
            requirements(Category.power, BuildVisibility.sandboxOnly, ItemStack.with());
            alwaysUnlocked = true;
            size = 1;
            maxNodes = 10;
            laserRange = 6f;
            fullOverride = "power-node";
            generateIcons = false;
        }};

        siliconSmelter = new YugenSiliconSmelter("silicon-smelter"){{
            requirements(Category.crafting, BuildVisibility.sandboxOnly, ItemStack.with());
            alwaysUnlocked = true;
            size = 2;
            craftTime = 40f;
            outputItem = new ItemStack(Items.silicon, 1);
            craftEffect = Fx.smeltsmoke;
            ambientSound = Sounds.loopSmelter;
            ambientSoundVolume = 0.07f;
            consumeItems(ItemStack.with(Items.coal, 1, Items.sand, 2));

            //intentionally no vanilla consumePower call
            hasPower = false;
            canOverdrive = false;
            requiredPowerPerSecond = 30;
            minimumVoltage = 5;
            maximumVoltage = 20;
            fullOverride = "silicon-smelter";
            generateIcons = false;
        }};
    }
}
