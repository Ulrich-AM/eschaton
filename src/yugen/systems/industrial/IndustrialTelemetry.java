//--- STUFF ---
//request one visible own team industrial building at a bounded rate
//sample authoritative state without changing resource ownership
//accept only matching live request identities and expire stale samples

package yugen.systems.industrial;

import arc.Core;
import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import yugen.systems.mechanical.*;
import yugen.systems.pressure.*;
import yugen.world.blocks.industrial.CrudeSteamGenerator.GeneratorBuild;
import java.util.*;

public final class IndustrialTelemetry{
    private static final String request="eschaton-industrial-read",reply="eschaton-industrial-sample";
    private static final Map<Player,Long> lastRequest=new IdentityHashMap<>();
    private static final Map<Player,Long> lastSequence=new IdentityHashMap<>();
    private static long world,sequence,lastSend,received;
    private static Building target;
    private static TelemetryFrame frame;
    private static boolean installed;
    private IndustrialTelemetry(){}
    public static void install(){
        if(installed)return;installed=true;
        Vars.netServer.addPacketHandler(request,IndustrialTelemetry::request);
        if(!Vars.headless)Vars.netClient.addPacketHandler(reply,IndustrialTelemetry::receive);
        Events.on(WorldLoadBeginEvent.class,e->reset());Events.on(ResetEvent.class,e->reset());
        Events.on(PlayerLeave.class,e->{lastRequest.remove(e.player);lastSequence.remove(e.player);});
        Events.run(Trigger.update,IndustrialTelemetry::update);
    }
    private static void reset(){world++;target=null;frame=null;lastRequest.clear();lastSequence.clear();lastSend=received=0;}
    private static boolean industrial(Building b){return b instanceof PressureProvider||b instanceof MechanicalProvider;}
    private static boolean live(Building b){return b!=null&&b.isValid()&&Vars.world.build(b.pos())==b;}
    private static void update(){
        if(Vars.headless||!Vars.net.client()||!Vars.state.isGame()||Vars.world.isGenerating()||Vars.player==null||Vars.control==null){target=null;frame=null;return;}
        Building b=Vars.control.input.config.getSelected();
        if(!industrial(b))b=Vars.world.buildWorld(Core.input.mouseWorldX(),Core.input.mouseWorldY());
        if(!industrial(b)||!live(b)||b.team!=Vars.player.team()||b.inFogTo(Vars.player.team())){target=null;frame=null;return;}
        long now=System.nanoTime();
        if(target!=b){target=b;frame=null;lastSend=0;}
        if(now-lastSend<250000000L)return;
        lastSend=now;
        Call.serverPacketReliable(request,world+","+ (++sequence)+","+b.pos()+","+b.block.id+","+b.team.id+","+b.rotation);
    }
    private static void request(Player p,String s){
        if(!Vars.net.server()||!Vars.state.isGame()||p==null||p.con==null||s==null||s.length()>128)return;
        long now=System.nanoTime();
        if(now-lastRequest.getOrDefault(p,0L)<200000000L)return;
        lastRequest.put(p,now);
        try{
            String[] a=s.split(",",-1);if(a.length!=6)return;
            long w=Long.parseLong(a[0]),seq=Long.parseLong(a[1]);int pos=Integer.parseInt(a[2]),block=Integer.parseInt(a[3]),team=Integer.parseInt(a[4]),rotation=Integer.parseInt(a[5]);
            Building b=Vars.world.build(pos);
            if(w<0||seq<=lastSequence.getOrDefault(p,0L)||!industrial(b)||!live(b)||b.block.id!=block||b.team.id!=team||b.rotation!=rotation||b.team!=p.team()||b.inFogTo(p.team()))return;
            lastSequence.put(p,seq);
            List<Double> v=new ArrayList<>(Collections.nCopies(TelemetryFrame.fields,0d));
            if(b instanceof MechanicalProvider){
                var r=MechanicalManager.instance.result(b,0);
                if(r.status()==MechanicalTopology.Status.pending||r.status()==MechanicalTopology.Status.stale)return;
                v.set(0,r.rpm());v.set(1,r.torque());v.set(2,r.stress());
            }
            if(b instanceof PressureProvider provider){
                var chambers=provider.pressureChambers();
                for(int i=0;i<Math.min(2,chambers.size());i++){
                    var c=chambers.get(i);int offset=3+i*3;
                    v.set(offset,c.quantity());v.set(offset+1,c.pressure());
                    var liquid=c.fluid()==null?null:Vars.content.liquids().find(l->l.name.equals(c.fluid().name()));
                    v.set(offset+2,liquid==null?0d:(double)liquid.id+1);
                }
            }
            if(b instanceof GeneratorBuild generator){v.set(9,generator.credit());v.set(10,generator.actualRate());}
            Call.clientPacketReliable(p.con,reply,new TelemetryFrame(w,seq,pos,block,team,rotation,world,b.id,v).encode());
        }catch(IllegalArgumentException ignored){}
    }
    private static void receive(String s){
        if(!Vars.net.client()||!live(target)||Vars.player==null||target.team!=Vars.player.team())return;
        try{
            TelemetryFrame f=TelemetryFrame.decode(s);
            if(!f.matches(world,sequence,target.pos(),target.block.id,target.team.id,target.rotation))return;
            if(frame!=null&&(f.sequence()<=frame.sequence()||f.serverWorld()<frame.serverWorld()))return;
            if(frame!=null&&(f.serverWorld()!=frame.serverWorld()||f.owner()!=frame.owner())){frame=null;received=0;return;}
            frame=f;received=System.nanoTime();
        }catch(IllegalArgumentException ignored){}
    }
    private static boolean fresh(Building b){
        return b==target&&live(b)&&Vars.player!=null&&b.team==Vars.player.team()&&!b.inFogTo(Vars.player.team())&&frame!=null&&
            frame.matches(world,frame.sequence(),b.pos(),b.block.id,b.team.id,b.rotation)&&System.nanoTime()-received<1500000000L;
    }
    public static double value(Building b,int field,double local){
        if(!Vars.net.client())return local;
        return fresh(b)?frame.values().get(field):Double.NaN;
    }
    public static double quantity(Building b,int index,PressureChamber c){return value(b,3+index*3,c.quantity());}
    public static double pressure(Building b,int index,PressureChamber c){return value(b,4+index*3,c.pressure());}
    public static PressureChamber.Fluid fluid(Building b,int index,PressureChamber c){
        if(!Vars.net.client())return c.fluid();
        double id=value(b,5+index*3,0);
        if(!Double.isFinite(id)||id<1||id>Vars.content.liquids().size)return null;
        var l=Vars.content.liquid((int)id-1);
        return l==null?null:c.definition.fluid(l.name);
    }
    public static float fraction(double v,double maximum){return Double.isFinite(v)?(float)Math.max(0,Math.min(1,v/maximum)):0;}
}
