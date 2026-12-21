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
    @Override public void init(){
        var shaft=(yugen.world.blocks.mechanical.DirectMechanicalBlock)yugen.content.YugenBlocks.crudeDriveshaft;
        shaft.loadAssembly();
        IndustrialSimulation.install();
        yugen.testing.InitialMechanicalSmoke.install();
        if(!mindustry.Vars.headless)arc.Events.on(mindustry.game.EventType.ClientLoadEvent.class,e->{
            shaft.prepareRenderer();
            if(!shaft.region.found()||!shaft.fullIcon.found())throw new IllegalStateException("missing driveshaft artwork");
            var b=yugen.content.YugenBlocks.class;
            try{
                java.util.List<mindustry.world.Block> blocks=new java.util.ArrayList<>();
                for(var f:b.getFields())if(f.getType()==mindustry.world.Block.class&&f.get(null)!=shaft)blocks.add((mindustry.world.Block)f.get(null));
                yugen.graphics.IndustrialVisuals.verifyAtlas(blocks.toArray(mindustry.world.Block[]::new));
            }catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
        });
    }
}
