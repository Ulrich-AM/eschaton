package yugen.demo;

import arc.Events;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.mod.Mod;
import yugen.world.blocks.demo.VisualTransportBlock;
import yugen.world.blocks.demo.TransportVisuals.Kind;

public class MechanicalTransportationDemo extends Mod{
    private VisualTransportBlock shaft,splitter,junction;
    @Override public void loadContent(){
        shaft=new VisualTransportBlock("crude-driveshaft",Kind.shaft);
        splitter=new VisualTransportBlock("crude-splitter",Kind.splitter);
        junction=new VisualTransportBlock("crude-junction",Kind.junction);
    }
    @Override public void init(){
        int count=0;
        for(var block:Vars.content.blocks())if(block.name.startsWith("yugen-"))count++;
        if(count!=3||junction.rotate||!shaft.rotate||!splitter.rotate)
            throw new IllegalStateException("invalid mechanical demo content count or rotation "+count);
        Log.info("ESCHATON MECHANICAL DEMO CONTENT PASSED");
        if(!Vars.headless)Events.on(ClientLoadEvent.class,e->{
            shaft.verifyAtlas();
            splitter.verifyAtlas();
            junction.verifyAtlas();
            Log.info("ESCHATON MECHANICAL DEMO ATLAS PASSED");
        });
    }
}
