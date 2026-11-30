package yugen;

import arc.Events;
import arc.util.Log;
import mindustry.game.EventType.ResetEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.EventType.WorldLoadBeginEvent;
import mindustry.mod.Mod;
import yugen.content.YugenContent;
import yugen.systems.electricity.ElectricalNetworkManager;

public class Yugen extends Mod{
    public Yugen(){
        Events.on(ResetEvent.class, event -> ElectricalNetworkManager.reset());
        Events.on(WorldLoadBeginEvent.class, event -> ElectricalNetworkManager.reset());

        //solve the shared network before buildings advance crafting progress
        Events.run(Trigger.beforeGameUpdate, ElectricalNetworkManager::update);
    }

    @Override
    public void loadContent(){
        Log.info("[Yugen] Registering mod content.");
        YugenContent.load();
    }
}
