package yugen;

import arc.util.Log;
import mindustry.mod.Mod;
import yugen.content.YugenContent;

/** Main entry point for the Yugen mod. */
public class Yugen extends Mod{
    @Override
    public void loadContent(){
        Log.info("[Yugen] Registering mod content.");
        YugenContent.load();
    }
}
