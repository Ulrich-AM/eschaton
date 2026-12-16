package yugen;

import arc.util.Log;
import mindustry.mod.Mod;
import yugen.content.YugenContent;
import yugen.systems.mechanical.MechanicalManager;

public class Yugen extends Mod{
    @Override public void loadContent(){
        Log.info("[Yugen] Registering mod content.");
        YugenContent.load();
    }
    @Override public void init(){MechanicalManager.instance.install();}
}
