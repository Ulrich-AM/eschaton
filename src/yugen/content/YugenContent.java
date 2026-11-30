package yugen.content;

/** Explicit registration order for mod content. */
public final class YugenContent{
    private YugenContent(){}

    public static void load(){
        YugenItems.load();
        YugenLiquids.load();
        YugenStatusEffects.load();
        YugenUnitTypes.load();
        YugenBlocks.load();
        YugenTechTree.load();
    }
}
