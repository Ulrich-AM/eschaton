//--- STUFF ---
//register namespaced native packet handlers
//challenge holds against current physical building identity
//validate player permissions and renew bounded leases
//send local hold requests without granting client production

package yugen.systems.industrial;

import arc.Events;
import arc.Core;
import arc.input.InputProcessor;
import arc.input.KeyCode;
import mindustry.input.InputHandler;
import arc.func.Boolp;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.game.EventType.*;
import mindustry.gen.Call;
import mindustry.gen.Player;
import mindustry.net.Administration.ActionType;
import yugen.world.blocks.industrial.CrudeManualPump.PumpBuild;
import java.util.*;

public final class PumpInteraction{
    private static final String request="eschaton-pump-hold",reply="eschaton-pump-challenge";
    private static final PumpLeases<Player,PumpBuild> leases=new PumpLeases<>();
    private static final Map<Player,Long> packetTimes=new IdentityHashMap<>();
    private static final Map<Player,Long> lastRequests=new IdentityHashMap<>();
    private static boolean installed;
    private static PumpBuild held;
    private static long localSequence,requestId,token,lastSend;
    private static int pointer=-1;
    private static final Boolp pumpLock=()->held!=null;
    private static InputHandler lockOwner;
    private PumpInteraction(){}
    public static void install(){
        if(installed)return;installed=true;
        Vars.netServer.addPacketHandler(request,PumpInteraction::receive);
        if(!Vars.headless){
            Vars.netClient.addPacketHandler(reply,PumpInteraction::challenge);
            Core.input.getInputMultiplexer().addProcessor(0,new InputProcessor(){
                @Override public boolean touchDown(int x,int y,int pointer,KeyCode button){
                    if(!playing()||Vars.control==null||Core.scene.hasMouse(x,y)||Vars.control.input.isPlacing()||
                        Vars.control.input.isBreaking()||Vars.control.input.commandMode||Vars.control.input.locked()||
                        !Vars.mobile&&button!=KeyCode.mouseLeft)return false;
                    var pos=Core.input.mouseWorld(x,y);
                    if(Vars.world.buildWorld(pos.x,pos.y) instanceof PumpBuild b&&valid(Vars.player,b)&&held==null){
                        hold(b,pointer);Vars.player.shooting=false;Vars.player.unit().controlWeapons(false,false);return true;
                    }
                    return false;
                }
                @Override public boolean touchUp(int x,int y,int finger,KeyCode button){
                    if(held!=null&&pointer==finger){release(held);return true;}return false;
                }
            });
        }
        Events.on(PlayerLeave.class,e->{leases.remove(e.player);packetTimes.remove(e.player);lastRequests.remove(e.player);});
        Events.on(WorldLoadBeginEvent.class,e->reset());Events.on(ResetEvent.class,e->reset());
        Events.run(Trigger.update,()->{
            if(!playing()){leases.clear();held=null;token=0;return;}
            if(held!=null){
                if(Vars.control!=null&&lockOwner!=Vars.control.input){
                    if(lockOwner!=null)lockOwner.inputLocks.remove(pumpLock,true);
                    lockOwner=Vars.control.input;lockOwner.addLock(pumpLock);
                }
                if(Vars.headless||Vars.control==null||Vars.control.input.isPlacing()||Vars.control.input.isBreaking()||Vars.control.input.commandMode||Vars.control.input.inputLocks.contains(l->l!=pumpLock&&l.get())||Core.scene.hasDialog()||pointer>=0&&!Core.input.isTouched(pointer)||!valid(Vars.player,held)){release(held);return;}
                Vars.player.shooting=false;Vars.player.unit().controlWeapons(false,false);
                long now=System.nanoTime();
                if(token!=0&&now-lastSend>=150000000L){lastSend=now;send("r,"+held.pos()+","+token+","+(++localSequence));}
            }
        });
    }
    private static boolean playing(){return Vars.state.isGame()&&!Vars.state.isPaused()&&!Vars.state.isEditor()&&!Vars.world.isGenerating();}
    public static boolean valid(Player p,PumpBuild b){
        if(p==null||b==null||!playing()||p.dead()||p.unit()==null||!p.unit().isValid()||
            !b.isValid()||Vars.world.build(b.pos())!=b||p.team()!=b.team||!b.enabled)return false;
        return p.unit().within(b.x,b.y,(float)(b.range()*Vars.tilesize));
    }
    public static void advance(double seconds){leases.advance(seconds,PumpInteraction::valid);}
    public static boolean active(PumpBuild b){return leases.active(b);}
    public static void removed(PumpBuild b){leases.removeTarget(b);if(held==b){held=null;token=0;}}
    private static void reset(){leases.clear();packetTimes.clear();lastRequests.clear();held=null;token=0;}
    private static void send(String data){
        if(Vars.net.client())Call.serverPacketReliable(request,data);else receive(Vars.player,data);
    }
    public static void hold(PumpBuild b,int touchPointer){
        if(held!=null)release(held);
        held=b;pointer=touchPointer;
        if(Vars.control!=null&&lockOwner!=Vars.control.input){if(lockOwner!=null)lockOwner.inputLocks.remove(pumpLock,true);lockOwner=Vars.control.input;lockOwner.addLock(pumpLock);}
        token=0;localSequence=0;requestId++;lastSend=System.nanoTime();
        send("s,"+b.pos()+","+requestId);
    }
    public static void release(PumpBuild b){
        if(held!=b)return;
        long previous=token;held=null;token=0;
        if(previous!=0)send("x,"+previous);
    }
    private static void challenge(String data){
        if(data==null||data.length()>100||held==null)return;
        try{
            String[] a=data.split(",",-1);
            if(a.length==3&&Integer.parseInt(a[0])==held.pos()&&Long.parseLong(a[1])==requestId&&valid(Vars.player,held)){
                token=Long.parseLong(a[2]);localSequence=0;lastSend=System.nanoTime();
                send("r,"+held.pos()+","+token+","+(++localSequence));
            }
        }catch(NumberFormatException ignored){}
    }
    private static boolean permitted(Player p,PumpBuild b){
        return !Vars.net.client()&&valid(p,b)&&(!Vars.net.server()||(Units.canInteract(p,b)&&Vars.netServer.admins.allowAction(p,ActionType.configure,b.tile,action->action.config="eschaton-pump")));
    }
    public static long begin(Player p,PumpBuild b){return permitted(p,b)?leases.offer(p,b,Math.max(2,b.timeout())):0;}
    public static boolean renew(Player p,PumpBuild b,long challenge,long sequence){
        return permitted(p,b)&&leases.renew(p,b,challenge,sequence,b.timeout());
    }
    public static void end(Player p,long challenge){leases.release(p,challenge);}
    private static void receive(Player player,String data){
        if(Vars.net.client()||player==null||data==null||data.length()>100)return;
        try{
            String[] a=data.split(",",-1);
            if(a.length==2&&a[0].equals("x")){end(player,Long.parseLong(a[1]));return;}
            if(a.length<3||!playing())return;
            long now=System.nanoTime();Long previous=packetTimes.get(player);
            if(previous!=null&&now-previous<40000000L&&!a[0].equals("r"))return;
            int pos=Integer.parseInt(a[1]);if(!(Vars.world.build(pos) instanceof PumpBuild b)||!valid(player,b))return;
            if(a[0].equals("s")&&a.length==3){
                packetTimes.put(player,now);
                long requestSequence=Long.parseLong(a[2]);
                if(requestSequence<=lastRequests.getOrDefault(player,0L))return;
                long challenge=begin(player,b);if(challenge==0)return;
                lastRequests.put(player,requestSequence);
                String answer=pos+","+Long.parseLong(a[2])+","+challenge;
                if(player==Vars.player&&!Vars.headless)challenge(answer);
                else if(player.con!=null)Call.clientPacketReliable(player.con,reply,answer);
            }else if(a[0].equals("r")&&a.length==4){
                if(previous!=null&&now-previous<40000000L&&player!=Vars.player)return;
                packetTimes.put(player,now);
                renew(player,b,Long.parseLong(a[2]),Long.parseLong(a[3]));
            }
        }catch(NumberFormatException ignored){}
    }
}
