package yugen.content;

//load content in dependency order
public final class YugenContent{
    private YugenContent(){}

    public static void load(){
        YugenItems.load();
        YugenLiquids.load();
        YugenStatusEffects.load();
        YugenUnitTypes.load();
        YugenBlocks.load(true);
        YugenTechTree.load();
    }
}
