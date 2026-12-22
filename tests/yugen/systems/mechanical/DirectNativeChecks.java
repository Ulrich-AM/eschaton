package yugen.systems.mechanical;

import arc.Core;
import arc.util.io.*;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.core.GameState;
import mindustry.game.Team;
import mindustry.io.SaveIO;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.meta.BuildVisibility;
import yugen.graphics.IndustrialVisuals;
import yugen.world.blocks.mechanical.DirectMechanicalBlock;
import yugen.world.blocks.mechanical.DirectMechanicalBlock.DirectBuild;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

public final class DirectNativeChecks{
    private static final double eps=1e-7;
    private static DirectMechanicalBlock shaft,source;
    public static void register(){
        shaft=new DirectMechanicalBlock("direct-fixture-shaft",false);
        source=new DirectMechanicalBlock("direct-fixture-source",true);
    }
    private static void world(int w,int h){
        Vars.world.beginMapLoad();Vars.world.resize(w,h).fill();
        for(var tile:Vars.world.tiles)tile.setFloor((Floor)Blocks.stone);
        Vars.world.endMapLoad();Vars.state.set(GameState.State.playing);
        Vars.state.rules.waves=false;Vars.state.rules.infiniteResources=true;Vars.state.rules.damageExplosions=false;
    }
    private static DirectBuild place(int x,int y,DirectMechanicalBlock block,int rot){return place(x,y,block,rot,Team.sharded);}
    private static DirectBuild place(int x,int y,DirectMechanicalBlock block,int rot,Team team){
        Vars.world.tile(x,y).setBlock(block,team,rot);return (DirectBuild)Vars.world.tile(x,y).build;
    }
    private static void step(double seconds){MechanicalManager.instance.step(seconds);}
    private static void near(double a,double b){assertEquals(a,b,eps);}
    private static void same(DirectBuild a,DirectBuild b){assertSame(a.directState(),b.directState());}
    private static void alive(DirectBuild b){assertSame(b,Vars.world.build(b.pos()));}
    private static void dead(DirectBuild b){assertNotSame(b,Vars.world.build(b.pos()));}
    private static void clear(int x,int y){Vars.world.tile(x,y).setBlock(Blocks.air);}
    public static void run() throws Exception{
        statsAndConfig();connectivityAndBuildup();corners();stressAndOverload();conflicts();persistence();performance();
    }
    private static void statsAndConfig(){
        world(32,32);
        assertEquals(70,shaft.health);assertEquals(1,shaft.size);assertEquals(1,shaft.requirements[0].amount);
        assertEquals(2.4f,shaft.buildTime,1e-6f);assertTrue(shaft.rotate);assertFalse(shaft.configurable);
        assertEquals(40,source.health);assertFalse(source.rotate);assertSame(BuildVisibility.sandboxOnly,source.buildVisibility);
        assertEquals(0,DirectMechanicalBlock.visualRotation(0),0);assertEquals(0,DirectMechanicalBlock.visualRotation(2),0);
        assertEquals(-90,DirectMechanicalBlock.visualRotation(1),0);assertEquals(-90,DirectMechanicalBlock.visualRotation(3),0);
        for(int rot=0;rot<4;rot++){
            var plan=new mindustry.entities.units.BuildPlan(3+rot,8,rot,shaft);shaft.onNewPlan(plan);
            assertEquals((rot&1)==0?0:3,plan.rotation);
            mindustry.world.Build.beginPlace(null,shaft,Team.sharded,3+rot,8,rot,null);
            var c=Vars.world.tile(3+rot,8).build;
            assertTrue(c instanceof mindustry.world.blocks.ConstructBlock.ConstructBuild);
            assertEquals((rot&1)==0?0:3,c.rotation);
        }
        var isolated=place(5,5,shaft,0);var s=place(10,10,source,0);step(1);
        assertEquals(0,isolated.directStress());near(0,isolated.displayRPM());near(0,isolated.displayPhase());near(0,isolated.displayTorque());
        s.configured(null,"-25.3,40.5");near(-25.3,s.directRPM());near(40.5,s.directTorque());
        for(String bad:new String[]{"NaN,0","0,-1","0,Infinity","100001,0","0,100001","a,b","1,2,3","",null}){
            assertFalse(s.apply(bad));near(-25.3,s.directRPM());near(40.5,s.directTorque());
        }
        assertTrue(s.apply("120,95"));near(120,s.directRPM());
        assertEquals("0",IndustrialVisuals.number(-.01));assertEquals("-25.3",IndustrialVisuals.number(-25.3));assertEquals("40",IndustrialVisuals.number(40));
    }
    private static void connectivityAndBuildup(){
        world(64,64);
        var s=place(20,20,source,0);
        var east=place(21,20,shaft,2);var east2=place(22,20,shaft,0);
        var west=place(19,20,shaft,0);var north=place(20,21,shaft,3);var south=place(20,19,shaft,1);
        var perpendicular=place(23,20,shaft,1);var enemy=place(20,22,shaft,1,Team.crux);
        s.apply("70,50");step(1);
        for(var b:new DirectBuild[]{east,east2,west,north,south}){near(35,b.displayRPM());near(25,b.displayTorque());}
        assertEquals(1,east.directStress());assertEquals(2,east2.directStress());same(east,east2);
        assertNotSame(east.directState(),west.directState());assertNotSame(north.directState(),south.directState());
        assertEquals(0,perpendicular.directStress());assertEquals(0,enemy.directStress());
        long rebuild=MechanicalManager.instance.rebuildCount();
        east.rotation=0;MechanicalManager.instance.changed(east);step(1);
        assertEquals(rebuild,MechanicalManager.instance.rebuildCount());near(70,east.displayRPM());near(50,east.displayTorque());
        assertEquals(0,MechanicalManager.instance.committedWork(),0);
        s.apply("-50.5,20.5");step(1);near(9.75,east.displayRPM());near(35.25,east.displayTorque());
        step(1);near(-50.5,east.displayRPM());near(20.5,east.displayTorque());assertEquals(rebuild,MechanicalManager.instance.rebuildCount());
        //joining a disconnected segment adopts the source clock rather than averaging phases
        clear(23,20);var disconnected=place(24,20,shaft,0);disconnected.directBind(DirectChainState.residual(0,65),0,false);
        var bridge=place(23,20,shaft,0);double prior=east.displayPhase();
        step(.01);same(east,bridge);same(bridge,disconnected);
        near(DirectChainState.normalize(prior-50.5*6*.01),bridge.displayPhase());near(bridge.displayPhase(),disconnected.displayPhase());
        clear(23,20);step(.01);assertFalse(disconnected.directSupplied());near(0,disconnected.displayTorque());near(0,disconnected.displayStress());
        assertTrue(disconnected.displayRPM()<0);step(2);near(0,disconnected.displayRPM());
        double stopped=disconnected.displayPhase();step(2);near(stopped,disconnected.displayPhase());
        s.apply("0,25.5");step(2);near(0,east.displayRPM());near(0,east.displayTorque());
        s.apply("35.5,0");step(2);near(35.5,east.displayRPM());near(0,east.displayTorque());
        s.apply("0,0");step(2);near(0,east.displayRPM());near(0,east.displayTorque());
        //explicit phase adoption examples
        world(32,32);s=place(5,5,source,0);s.directChannel(0).attach(45);
        var first=place(6,5,shaft,0);step(.01);near(45,first.displayPhase());
        var second=place(7,5,shaft,2);step(.01);near(45,second.displayPhase());same(first,second);
        world(32,32);s=place(5,5,source,0);s.directChannel(0).attach(23);
        first=place(6,5,shaft,0);disconnected=place(8,5,shaft,0);
        disconnected.directBind(DirectChainState.residual(0,65),0,false);step(.01);
        bridge=place(7,5,shaft,0);step(.01);near(23,bridge.displayPhase());near(23,disconnected.displayPhase());same(first,disconnected);
    }
    private static void corners(){
        world(32,32);
        var s=place(5,5,source,0);var a=place(6,5,shaft,0);
        var turn=place(7,5,shaft,0);var b=place(7,6,shaft,1);var c=place(7,7,shaft,1);
        s.apply("30,20");step(2);same(a,turn);same(turn,b);same(b,c);
        assertEquals(4,c.directStress());near(30,c.displayRPM());near(20,c.displayTorque());
        clear(7,6);step(.1);assertFalse(c.directSupplied());
    }
    private static void stressAndOverload(){
        world(80,24);var s=place(1,5,source,0);
        DirectBuild[] b=new DirectBuild[68];for(int i=0;i<65;i++)b[i]=place(i+2,5,shaft,0);
        step(.1);for(int i=0;i<65;i++){alive(b[i]);assertEquals(i+1,b[i].directStress());}
        for(int i=65;i<68;i++)b[i]=place(i+2,5,shaft,0);
        step(.1);dead(b[65]);alive(b[66]);alive(b[67]);near(0,b[66].displayStress());alive(s);
        s.apply("100,80");step(2);alive(b[0]);near(70,b[0].displayRPM());near(50,b[0].displayTorque());
        s.apply("-70,50");step(2);alive(b[0]);near(-70,b[0].displayRPM());
        var independent=place(5,10,source,0);var independentShaft=place(6,10,shaft,0);
        independent.apply("30,20");s.apply("-120,50");step(.1);
        dead(b[0]);alive(b[1]);alive(s);near(0,b[1].displayTorque());near(0,b[1].displayStress());alive(independentShaft);
        step(2);near(0,b[1].displayRPM());near(30,independentShaft.displayRPM());
        world(32,32);s=place(5,5,source,0);var a=place(6,5,shaft,0);var next=place(7,5,shaft,0);
        s.apply("120,0");step(1);alive(a);near(60,a.displayRPM());step(1);dead(a);alive(next);alive(s);
        world(32,32);s=place(5,5,source,0);a=place(6,5,shaft,0);next=place(7,5,shaft,0);
        s.apply("30,51");step(1);alive(a);step(1);dead(a);alive(next);alive(s);
    }
    private static void conflicts(){
        world(32,32);var a=place(5,5,source,0);var b=place(9,5,source,0);
        var d1=place(6,5,shaft,0);var d2=place(8,5,shaft,0);step(.1);
        var d3=place(7,5,shaft,0);step(.1);dead(d1);dead(d2);alive(d3);alive(a);alive(b);assertEquals(0,d3.directStress());
        world(32,32);a=place(5,5,source,0);b=place(7,5,source,0);d1=place(6,5,shaft,0);step(.1);dead(d1);alive(a);alive(b);
        world(32,32);a=place(5,5,source,0);d1=place(6,5,shaft,0);d2=place(7,5,shaft,0);step(.1);
        b=place(8,5,source,0);step(.1);alive(d1);dead(d2);alive(a);alive(b);
        world(32,32);a=place(5,5,source,0);d1=place(6,5,shaft,0);b=place(8,5,source,0);step(.1);
        d2=place(7,5,shaft,0);step(.1);dead(d1);dead(d2);alive(a);alive(b);
        world(32,32);a=place(5,5,source,0);b=place(9,5,source,0);d1=place(6,5,shaft,0);d2=place(8,5,shaft,0);
        d3=place(7,5,shaft,1);step(.1);d3.rotation=0;MechanicalManager.instance.changed(d3);step(.1);
        dead(d1);dead(d2);alive(d3);
        world(32,32);a=place(5,5,source,0);b=place(9,5,source,0);d1=place(6,5,shaft,0);d2=place(8,5,shaft,0);d3=place(7,5,shaft,0);
        step(.1);dead(d1);dead(d2);alive(d3);alive(a);alive(b);
    }
    private static void persistence() throws Exception{
        world(32,32);var s=place(5,5,source,0);var a=place(6,5,shaft,0);var b=place(7,5,shaft,0);
        s.apply("-45.5,63.5");step(.7);
        double rpm=a.displayRPM(),torque=a.displayTorque(),phase=a.displayPhase();
        var state=a.directState().copy();var save=Core.settings.getDataDirectory().child("direct-native.msav");
        SaveIO.save(save);SaveIO.load(save);Vars.state.set(GameState.State.playing);
        s=(DirectBuild)Vars.world.tile(5,5).build;a=(DirectBuild)Vars.world.tile(6,5).build;b=(DirectBuild)Vars.world.tile(7,5).build;
        near(-45.5,s.directRPM());near(63.5,s.directTorque());near(rpm,s.directChannel(0).rpm());near(torque,s.directChannel(0).torque());near(phase,s.directChannel(0).phase());
        step(.01);state.advance(.01);same(a,b);near(state.rpm(),a.displayRPM());near(state.phase(),a.displayPhase());
        s.apply("0,0");step(2);double stopped=a.displayPhase();SaveIO.save(save);SaveIO.load(save);Vars.state.set(GameState.State.playing);
        a=(DirectBuild)Vars.world.tile(6,5).build;step(.01);near(stopped,a.displayPhase());near(0,a.displayRPM());
        //old integer configuration payload is consumed without reinterpreting it as doubles
        s=(DirectBuild)Vars.world.tile(5,5).build;
        var bytes=new ByteArrayOutputStream();var out=new Writes(new DataOutputStream(bytes));out.i(31);out.i(22);out.i(1000);
        s.read(new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))),(byte)2);
        near(31,s.directRPM());near(22,s.directTorque());
    }
    private static void performance(){
        for(int count:new int[]{100,500,1000,5000}){
            int chains=(count+39)/40;world(45,chains+4);
            for(int row=0,i=0;row<chains;row++){
                var s=place(1,row+2,source,0);s.apply("50,20");
                for(int x=2;x<42&&i<count;x++,i++)place(x,row+2,shaft,0);
            }
            long start=System.nanoTime();step(1d/60);long rebuild=System.nanoTime()-start;
            for(int i=0;i<5;i++)step(1d/60);
            start=System.nanoTime();for(int i=0;i<30;i++)step(1d/60);long update=System.nanoTime()-start;
            System.out.printf(java.util.Locale.ROOT,"DIRECT CPU %d shafts: initial topology %.3f ms, step %.3f ms%n",count,rebuild/1e6,update/30e6);
        }
    }
}
