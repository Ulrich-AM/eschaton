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
import mindustry.gen.Player;
import mindustry.world.blocks.environment.Floor;
import yugen.systems.industrial.PumpInteraction;
import yugen.world.blocks.industrial.CrudeManualPump.PumpBuild;
import yugen.world.blocks.industrial.CrudeSteamGenerator.GeneratorBuild;
import yugen.world.blocks.industrial.CrudeGearbox.GearBuild;
import mindustry.net.Net;
import mindustry.world.Block;
import mindustry.world.Build;
import yugen.world.blocks.industrial.CrudeManualPump;
import yugen.world.blocks.industrial.CrudeGearbox;
import yugen.systems.industrial.SteamEnergyModel;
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
                Vars.content.createBaseContent();yugen.content.YugenLiquids.load();YugenBlocks.load();yugen.systems.mechanical.DirectNativeChecks.register();
                add(Vars.logic=new Logic());add(Vars.netServer=new NetServer());
                Vars.content.init();IndustrialSimulation.install();
            }
            @Override public void init(){
                try{
                    super.init();exercise();industrialLoop();industrialFaults();yugen.systems.mechanical.DirectNativeChecks.run();completed.complete(null);
                }catch(Throwable t){completed.completeExceptionally(t);}
                finally{Thread.currentThread().interrupt();}
            }
        },completed::completeExceptionally);
        try{completed.get(90,TimeUnit.SECONDS);}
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
        assertEquals(5,pipe.chamber.quantity()+neighbor.chamber.quantity()+PressureManager.instance.ledger().quantities(PressureManager.Reason.liquidLeak).getOrDefault(water,0d),1e-9);
        var bytes=new ByteArrayOutputStream();pipe.write(new Writes(new DataOutputStream(bytes)));
        double saved=pipe.chamber.quantity();pipe.chamber.drain(saved);
        pipe.read(new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))),pipe.version());
        assertEquals(saved,pipe.chamber.quantity());assertEquals(water,pipe.chamber.fluid());
        pipe.chamber.restore(water,pipe.chamber.definition.capacity());
        PressureManager.instance.step(.1);
        assertNotSame(YugenBlocks.crudePipe,Vars.world.tile(10,20).block());
        assertEquals(30,PressureManager.instance.ledger().discarded().get(water),1e-9);
    }

    private void industrialLoop() throws Exception{
        Vars.world.beginMapLoad();Vars.world.resize(32,32).fill();Vars.world.endMapLoad();
        Vars.state.set(GameState.State.playing);
        for(int x=2;x<=4;x++)for(int y=9;y<=11;y++)Vars.world.tile(x,y).setFloor((Floor)Blocks.water);
        assertTrue(Build.validPlace(YugenBlocks.crudeManualPump,Team.sharded,3,10,0,false,false),"native pump placement on water");
        var pump=(PumpBuild)place(3,10,YugenBlocks.crudeManualPump);
        place(5,10,YugenBlocks.crudePipe);
        var generator=(GeneratorBuild)place(6,10,YugenBlocks.crudeSteamGenerator);
        place(8,10,YugenBlocks.crudePipe);
        var gear=(GearBuild)place(9,10,YugenBlocks.crudeGearbox);
        place(11,10,YugenBlocks.crudeDriveshaft);
        for(int x=12;x<=14;x++)for(int y=9;y<=11;y++)Vars.world.tile(x,y).setOverlay(Blocks.oreCopper);
        var drill=(CrankBuild)place(13,10,YugenBlocks.crudeCrankDrill);drill.onProximityUpdate();
        var storage=place(15,10,Blocks.container);
        generator.items.add(Items.coal,10);
        assertNull(generator.liquids);assertNull(gear.liquids);assertNull(pump.liquids);
        IndustrialSimulation.step(1d/60);assertEquals(0,pump.chambers.get(0).quantity());
        Vars.state.rules.unitCap=100;Vars.state.rules.unitCapVariable=false;
        Player operator=Player.create();operator.team(Team.sharded);
        var unit=UnitTypes.dagger.spawn(Team.sharded,pump.x,pump.y);operator.unit(unit);
        long hold=PumpInteraction.begin(operator,pump);
        assertTrue(hold>0,()->"pump lease: player dead="+operator.dead()+" unit valid="+unit.isValid()+" pump valid="+pump.isValid()+" team="+operator.team()+" pump team="+pump.team+" unit position="+unit.x+","+unit.y+" pump="+pump.x+","+pump.y+" paused="+Vars.state.isPaused()+" client="+Vars.net.client()+" generating="+Vars.world.isGenerating());
        long start=System.nanoTime();double work=0;
        for(int i=0;i<3600;i++){
            if(i%9==0)assertTrue(PumpInteraction.renew(operator,pump,hold,i+1));
            var settings=(CrudeGearbox)gear.block;
            var chamber=gear.chambers.get(0);
            double before=chamber.quantity();
            var budget=new SteamEnergyModel(before,chamber.definition.law(chamber.definition.fluid(yugen.content.YugenLiquids.steam.name)).slope(),
                settings.conversionEfficiency,settings.coefficient,settings.minPressure,settings.intake,1d/60);
            IndustrialSimulation.step(1d/60);
            double committed=MechanicalManager.instance.committedWork();
            assertTrue(committed<=budget.budget()+1e-9);
            assertEquals(committed,budget.work(gear.actualRate()/60),1e-6);
            work+=committed;
            if(drill.items.total()>0)drill.dump(Items.copper);
        }
        assertTrue(storage.items.get(Items.copper)>0,()->"production chain must mine ore: pump="+pump.chambers.get(0).quantity()+" water="+generator.chambers.get(0).quantity()+" steam="+generator.chambers.get(1).quantity()+" gear steam="+gear.chambers.get(0).quantity()+" gear result="+gear.result()+" drill progress="+drill.progress+" coal="+generator.items.get(Items.coal));
        assertTrue(work>0);assertTrue(generator.items.get(Items.coal)<10);
        var ledger=PressureManager.instance.ledger();
        var water=pump.chambers.get(0).definition.fluid(Liquids.water.name);
        var steam=gear.chambers.get(0).definition.fluid(yugen.content.YugenLiquids.steam.name);
        assertTrue(ledger.injected().getOrDefault(water,0d)>0);
        assertTrue(ledger.injected().getOrDefault(steam,0d)>0);
        assertTrue(ledger.drained().getOrDefault(steam,0d)>0);
        assertEquals(ledger.quantities(PressureManager.Reason.recipeSteam).get(steam),ledger.injected().get(steam));
        assertEquals(ledger.quantities(PressureManager.Reason.gearboxSteam).get(steam),ledger.drained().get(steam));
        double waterStored=pump.chambers.get(0).quantity()+generator.chambers.get(0).quantity()+((PressureBuild)Vars.world.build(5,10)).chamber.quantity();
        assertEquals(ledger.injected().get(water)-ledger.drained().get(water),waterStored,1e-7);
        double steamStored=generator.chambers.get(1).quantity()+gear.chambers.get(0).quantity()+((PressureBuild)Vars.world.build(8,10)).chamber.quantity();
        assertEquals(ledger.injected().get(steam)-ledger.drained().get(steam),steamStored,1e-7);
        assertEquals((10-generator.items.get(Items.coal))*100-generator.credit(),ledger.injected().get(steam),1e-7);
        PumpInteraction.end(operator,hold);
        IndustrialSimulation.step(1d/60);assertEquals(0,pump.actualRate());
        assertFalse(PumpInteraction.renew(operator,pump,hold,4000));
        var bytes=new ByteArrayOutputStream();generator.write(new Writes(new DataOutputStream(bytes)));
        double credit=generator.credit(),stored=generator.chambers.get(1).quantity();
        generator.read(new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))),generator.version());
        assertEquals(credit,generator.credit());assertEquals(stored,generator.chambers.get(1).quantity());
        gear.chambers.get(0).restore(steam,gear.chambers.get(0).definition.capacity());
        IndustrialSimulation.step(1d/60);
        assertNotSame(YugenBlocks.crudeGearbox,Vars.world.tile(9,10).block());
        assertEquals(0,MechanicalManager.instance.committedWork());
        unit.remove();
        System.out.println("native industrial loop 3600 steps ms="+(System.nanoTime()-start)/1e6+" work="+work+" ore="+storage.items.get(Items.copper));
    }

    private void industrialFaults() throws Exception{
        Vars.world.beginMapLoad();Vars.world.resize(32,32).fill();Vars.world.endMapLoad();
        Vars.state.set(GameState.State.playing);Vars.state.rules.unitCap=100;Vars.state.rules.unitCapVariable=false;
        var definition=(CrudeManualPump)YugenBlocks.crudeManualPump;
        for(int x=2;x<=4;x++)for(int y=2;y<=4;y++)Vars.world.tile(x,y).setFloor((Floor)Blocks.stone);
        assertEquals(0,definition.floorMultiplier(Vars.world.tile(3,3)));
        Vars.world.tile(2,3).setFloor((Floor)Blocks.water);
        assertEquals(((Floor)Blocks.water).liquidMultiplier,definition.floorMultiplier(Vars.world.tile(3,3)));
        Vars.world.tile(3,2).setFloor((Floor)Blocks.slag);
        assertEquals(0,definition.floorMultiplier(Vars.world.tile(3,3)));
        Vars.world.tile(3,2).setFloor((Floor)Blocks.water);
        var pump=(PumpBuild)place(3,3,YugenBlocks.crudeManualPump);
        var water=pump.chambers.get(0).definition.fluid(Liquids.water.name);
        var pc=pump.chambers.get(0);
        Player p=Player.create();p.team(Team.sharded);
        var u=UnitTypes.dagger.spawn(Team.sharded,pump.x,pump.y);p.unit(u);
        Player second=Player.create();second.team(Team.sharded);
        var u2=UnitTypes.dagger.spawn(Team.sharded,pump.x,pump.y);second.unit(u2);
        long a=PumpInteraction.begin(p,pump);assertTrue(PumpInteraction.renew(p,pump,a,1));
        var ledger=PressureManager.instance.ledger();
        pump.pressureProduction(.1,ledger);double single=pc.quantity();assertTrue(single>0);
        pc.drain(pc.quantity());
        long b=PumpInteraction.begin(second,pump);assertTrue(PumpInteraction.renew(second,pump,b,1));
        pump.pressureProduction(.1,ledger);assertEquals(single,pc.quantity(),1e-12);
        PumpInteraction.end(second,b);u2.remove();
        pump.enabled=false;PumpInteraction.advance(.01);pump.pressureProduction(.1,ledger);assertEquals(0,pump.actualRate());
        pump.enabled=true;assertFalse(PumpInteraction.renew(p,pump,a,2));
        u.set(200,200);assertEquals(0,PumpInteraction.begin(p,pump));
        u.set(pump.x,pump.y);p.team(Team.crux);assertEquals(0,PumpInteraction.begin(p,pump));
        p.team(Team.sharded);a=PumpInteraction.begin(p,pump);assertTrue(PumpInteraction.renew(p,pump,a,1));
        PumpInteraction.advance(.6);assertFalse(PumpInteraction.active(pump));assertFalse(PumpInteraction.renew(p,pump,a,2));
        a=PumpInteraction.begin(p,pump);assertTrue(PumpInteraction.renew(p,pump,a,1));
        pc.restore(water,pc.definition.law(water).quantity(pc.definition.safe()));
        pump.pressureProduction(.1,ledger);assertEquals(0,pump.actualRate());
        PumpInteraction.end(p,a);u.remove();

        var generator=(GeneratorBuild)place(8,4,YugenBlocks.crudeSteamGenerator);
        var w=generator.chambers.get(0);var s=generator.chambers.get(1);
        var steam=s.definition.fluid(yugen.content.YugenLiquids.steam.name);
        assertFalse(generator.acceptItem(null,Items.copper));
        generator.handleStack(Items.coal,100,null);assertEquals(20,generator.items.total());
        w.restore(water,8);s.restore(steam,s.definition.law(steam).quantity(s.definition.safe()));
        generator.pressureProduction(.1,ledger);assertEquals(20,generator.items.total());assertEquals(8,w.quantity());
        s.drain(s.quantity());generator.pressureProduction(.1,ledger);
        assertEquals(19,generator.items.total());assertEquals(2,s.quantity(),1e-10);assertEquals(98,generator.credit(),1e-10);
        generator.enabled=false;generator.pressureProduction(.1,ledger);assertEquals(2,s.quantity(),1e-10);
        var gear=(GearBuild)place(15,4,YugenBlocks.crudeGearbox);
        var c=gear.chambers.get(0);c.restore(steam,10);
        double previous=c.quantity();int setting=gear.gear;
        var capability=gear.mechanicalCapability(0,.1);
        assertEquals(capability,gear.mechanicalCapability(0,.1));assertEquals(previous,c.quantity());
        var reservation=gear.planSource(0,capability,1,.1);assertNotNull(reservation);assertTrue(reservation.valid());
        c.restore(steam,9);assertFalse(reservation.valid());assertEquals(setting,gear.gear);
        double stored=c.quantity();IndustrialSimulation.step(1d/60);assertEquals(stored,c.quantity());
        assertEquals(0,MechanicalManager.instance.committedWork());
        var bytes=new ByteArrayOutputStream();gear.write(new Writes(new DataOutputStream(bytes)));
        gear.gear=0;c.drain(c.quantity());
        gear.read(new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))),gear.version());
        assertEquals(setting,gear.gear);assertEquals(stored,c.quantity());
    }
}
