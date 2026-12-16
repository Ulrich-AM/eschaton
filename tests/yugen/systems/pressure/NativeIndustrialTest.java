//--- STUFF ---
//initialize an isolated headless mindustry world
//exercise native placement destruction and chamber serialization

package yugen.systems.pressure;

import arc.*;
import arc.backend.headless.HeadlessApplication;
import arc.files.Fi;
import arc.util.io.*;
import mindustry.*;
import mindustry.content.*;
import mindustry.core.*;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.net.Net;
import mindustry.world.Block;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.file.Files;
import java.util.concurrent.*;
import yugen.content.YugenBlocks;
import yugen.systems.IndustrialSimulation;
import yugen.systems.mechanical.MechanicalManager;
import yugen.world.blocks.fluid.PressureBlock.PressureBuild;
import yugen.world.blocks.mechanical.MechanicalBlock.MechanicalBuild;
import yugen.world.blocks.mechanical.CrudeCrankDrill.CrankBuild;
import static org.junit.jupiter.api.Assertions.*;

public class NativeIndustrialTest{
    @Test void nativeWorld() throws Exception{
        CompletableFuture<Void> completed=new CompletableFuture<>();
        Fi dir=new Fi(Files.createTempDirectory("eschaton-native-test").toFile());
        new HeadlessApplication(new ApplicationCore(){
            @Override public void setup(){
                Core.settings.setDataDirectory(dir);Vars.headless=true;Vars.net=new Net(null);Vars.tree=new FileTree();
                Vars.init();
                Vars.world=new World(){@Override public float getDarkness(int x,int y){return 0;}};
                Vars.content.createBaseContent();yugen.content.YugenLiquids.load();YugenBlocks.load();
                add(Vars.logic=new Logic());add(Vars.netServer=new NetServer());
                Vars.content.init();IndustrialSimulation.install();
            }
            @Override public void init(){
                try{
                    super.init();exercise();completed.complete(null);
                }catch(Throwable t){completed.completeExceptionally(t);}
                finally{Thread.currentThread().interrupt();}
            }
        },completed::completeExceptionally);
        try{completed.get(45,TimeUnit.SECONDS);}
        finally{dir.deleteDirectory();}
    }
    private Building place(int x,int y,Block block){
        Vars.world.tile(x,y).setBlock(block,Team.sharded,0);return Vars.world.tile(x,y).build;
    }
    private void exercise() throws Exception{
        Vars.world.beginMapLoad();Vars.world.resize(32,32).fill();Vars.world.endMapLoad();
        Vars.state.set(GameState.State.playing);Vars.state.rules.damageExplosions=false;
        var source=(MechanicalBuild)place(2,5,YugenBlocks.mechanicalTestSource);
        source.rpm=800;source.torque=1000;source.power=100000;place(3,5,YugenBlocks.crudeDriveshaft);place(4,5,YugenBlocks.mechanicalTestConsumer);
        place(10,15,YugenBlocks.mechanicalTestSource);place(11,15,YugenBlocks.crudeDriveshaft);
        for(int x=12;x<=14;x++)for(int y=14;y<=16;y++)Vars.world.tile(x,y).setOverlay(Blocks.oreCopper);
        var drill=(CrankBuild)place(13,15,YugenBlocks.crudeCrankDrill);drill.onProximityUpdate();
        assertTrue(drill.ready());
        MechanicalManager.instance.step(1d/60);
        assertNotSame(YugenBlocks.crudeDriveshaft,Vars.world.tile(3,5).block());
        assertTrue(drill.progress>0,"independent drill must commit during native destruction");
        var pipe=(PressureBuild)place(10,20,YugenBlocks.crudePipe);
        var neighbor=(PressureBuild)place(11,20,YugenBlocks.crudePipe);
        var water=pipe.chamber.definition.fluid(Liquids.water.name);
        pipe.chamber.restore(water,5);
        assertNull(pipe.liquids);assertFalse(pipe.acceptLiquid(null,Liquids.water));
        pipe.handleLiquid(null,Liquids.water,5);assertEquals(5,pipe.chamber.quantity());
        var vanilla=place(9,20,Blocks.liquidSource);vanilla.liquids.add(Liquids.water,5);
        vanilla.moveLiquid(pipe,Liquids.water);assertEquals(5,pipe.chamber.quantity());
        PressureManager.instance.step(.1);assertTrue(neighbor.chamber.quantity()>0);
        assertEquals(5,pipe.chamber.quantity()+neighbor.chamber.quantity(),1e-9);
        var bytes=new ByteArrayOutputStream();pipe.write(new Writes(new DataOutputStream(bytes)));
        double saved=pipe.chamber.quantity();pipe.chamber.drain(saved);
        pipe.read(new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))),pipe.version());
        assertEquals(saved,pipe.chamber.quantity());assertEquals(water,pipe.chamber.fluid());
        pipe.chamber.restore(water,pipe.chamber.definition.capacity());
        PressureManager.instance.step(.1);
        assertNotSame(YugenBlocks.crudePipe,Vars.world.tile(10,20).block());
        assertEquals(30,PressureManager.instance.ledger().discarded().get(water),1e-9);
    }
}
