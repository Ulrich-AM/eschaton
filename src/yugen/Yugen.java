package yugen;

import arc.util.Log;
import mindustry.mod.Mod;
import yugen.content.YugenContent;
import yugen.systems.IndustrialSimulation;

public class Yugen extends Mod{
    @Override public void loadContent(){
        Log.info("[Yugen] Registering mod content.");
        YugenContent.load();
    }
    @Override public void init(){IndustrialSimulation.install();}
}
