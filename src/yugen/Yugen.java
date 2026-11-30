package yugen;

import arc.util.Log;
import mindustry.mod.Mod;
import yugen.content.YugenContent;

//main entry point for yugen
public class Yugen extends Mod{
    @Override
    public void loadContent(){
        Log.info("[Yugen] Registering mod content.");
        YugenContent.load();
    }
}
