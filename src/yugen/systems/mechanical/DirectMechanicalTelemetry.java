//--- STUFF ---
//request bounded authoritative snapshots for own team visible shafts
//serialize shared chain state once per group and compact membership records
//reassemble ordered snapshots against live client building identities
//advance one cosmetic clock per replicated group

package yugen.systems.mechanical;

import arc.Events;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import java.io.*;
import java.util.*;

public final class DirectMechanicalTelemetry{
    private static final String request="eschaton-direct-request",reply="eschaton-direct-frame";
    private static final int limit=8192,chunkSize=12000,maxChunks=128;
    private static final long interval=200_000_000L,expiry=1_500_000_000L;
    private static final Map<Player,Request> requests=new IdentityHashMap<>();
    private record Request(long world,long seq,long time){}
    private record Member(DirectChainState state,int stress,int team,int axis,long owner){}
    private static final Map<Building,Member> samples=new IdentityHashMap<>();
    private static final Map<Integer,Building> expected=new HashMap<>();
    private static final Map<Building,Long> owners=new IdentityHashMap<>();
    private static final List<DirectChainState> clocks=new ArrayList<>();
    private static long world,sequence,lastRequest,lastSample,serverEpoch=-1;
    private static String[] chunks;
    private static double lastTimestamp;
    private static boolean waiting,installed;
    private DirectMechanicalTelemetry(){}
    public static void install(){
        if(installed)return;installed=true;
        Vars.netServer.addPacketHandler(request,DirectMechanicalTelemetry::request);
        if(!Vars.headless)Vars.netClient.addPacketHandler(reply,DirectMechanicalTelemetry::receive);
        Events.on(WorldLoadBeginEvent.class,e->reset());
        Events.on(ResetEvent.class,e->reset());
        Events.on(PlayerLeave.class,e->requests.remove(e.player));
        Events.run(Trigger.update,DirectMechanicalTelemetry::update);
    }
    private static void reset(){
        world++;lastRequest=lastSample=0;serverEpoch=-1;waiting=false;chunks=null;
        requests.clear();samples.clear();clocks.clear();expected.clear();owners.clear();lastTimestamp=0;
    }
    public static void removed(Building b){samples.remove(b);owners.remove(b);expected.remove(b.pos(),b);}
    private static boolean live(Building b){return b!=null&&b.isValid()&&Vars.world.build(b.pos())==b;}
    private static boolean shaft(Building b){return b instanceof DirectMechanicalProvider p&&!p.directSource();}
    private static void update(){
        if(Vars.headless||!Vars.net.client()||!Vars.state.isGame()||Vars.world.isGenerating()||Vars.player==null)return;
        long now=System.nanoTime();
        if(now-lastSample>expiry){samples.clear();clocks.clear();}
        if(!Vars.state.isPaused()&&Float.isFinite(Time.delta)&&Time.delta>0)
            for(var s:clocks)s.advance(Math.min(Time.delta,60)/60d);
        if(now-lastRequest<interval||(waiting&&now-lastRequest<1_000_000_000L))return;
        expected.clear();
        for(Building b:MechanicalManager.instance.directBuildings())
            if(shaft(b)&&b.team==Vars.player.team()&&expected.size()<limit)expected.put(b.pos(),b);
        waiting=true;chunks=null;lastRequest=now;
        Call.serverPacketReliable(request,world+","+ ++sequence);
    }
    private static void request(Player p,String text){
        if(!Vars.net.server()||!Vars.state.isGame()||p==null||p.con==null||text==null||text.length()>64)return;
        try{
            String[] fields=text.split(",",-1);if(fields.length!=2)return;
            long w=Long.parseLong(fields[0]),seq=Long.parseLong(fields[1]),now=System.nanoTime();
            var last=requests.get(p);
            if(w<0||seq<=0||(last!=null&&(now-last.time<interval||w<last.world||(w==last.world&&seq<=last.seq))))return;
            requests.put(p,new Request(w,seq,now));
            var grouped=new IdentityHashMap<DirectChainState,List<Building>>();
            var buildings=MechanicalManager.instance.directBuildings();
            buildings.sort(Comparator.comparingInt(Building::pos));
            int count=0;
            for(Building b:buildings){
                if(!shaft(b)||b.team!=p.team()||b.inFogTo(p.team()))continue;
                var provider=(DirectMechanicalProvider)b;
                grouped.computeIfAbsent(provider.directState(),key->new ArrayList<>()).add(b);
                if(++count>=limit)break;
            }
            var bytes=new ByteArrayOutputStream();var data=new DataOutputStream(bytes);
            data.writeInt(2);data.writeLong(MechanicalManager.instance.worldEpoch());data.writeDouble(MechanicalManager.instance.simulationSeconds());
            data.writeInt(grouped.size());
            for(var entry:grouped.entrySet()){
                entry.getKey().write(new Writes(data));
                data.writeInt(entry.getValue().size());
                for(Building b:entry.getValue()){
                    var provider=(DirectMechanicalProvider)b;
                    data.writeInt(b.pos());data.writeByte(provider.topologyShape());data.writeByte(provider.directStress());data.writeLong(MechanicalManager.instance.ownerIdentity(b));
                }
            }
            String encoded=Base64.getEncoder().encodeToString(bytes.toByteArray());
            int total=(encoded.length()+chunkSize-1)/chunkSize;
            if(total>maxChunks)return;
            for(int i=0;i<total;i++)Call.clientPacketReliable(p.con,reply,w+","+seq+","+i+","+total+","+
                encoded.substring(i*chunkSize,Math.min(encoded.length(),(i+1)*chunkSize)));
        }catch(IOException|IllegalArgumentException ignored){}
    }
    private static void receive(String text){
        if(!Vars.net.client()||!waiting||text==null||text.length()>chunkSize+100||Vars.player==null)return;
        try{
            String[] a=text.split(",",5);
            if(a.length!=5||Long.parseLong(a[0])!=world||Long.parseLong(a[1])!=sequence)return;
            int index=Integer.parseInt(a[2]),total=Integer.parseInt(a[3]);
            if(total<1||total>maxChunks||index<0||index>=total||a[4].length()>chunkSize)return;
            if(chunks==null)chunks=new String[total];
            if(chunks.length!=total||chunks[index]!=null)return;
            chunks[index]=a[4];
            for(String chunk:chunks)if(chunk==null)return;
            var raw=Base64.getDecoder().decode(String.join("",chunks));
            var data=new DataInputStream(new ByteArrayInputStream(raw));
            if(data.readInt()!=2)return;
            long epoch=data.readLong();double timestamp=data.readDouble();
            if(epoch<0||epoch<serverEpoch||!Double.isFinite(timestamp)||timestamp<0||(epoch==serverEpoch&&timestamp<lastTimestamp))return;
            int groups=data.readInt(),count=0;if(groups<0||groups>limit)return;
            var next=new IdentityHashMap<Building,Member>();var nextClocks=new ArrayList<DirectChainState>();
            Set<Integer> positions=new HashSet<>();
            for(int i=0;i<groups;i++){
                var state=DirectChainState.readStrict(new Reads(data));
                int members=data.readInt();if(members<1||members>limit-count)return;
                count+=members;nextClocks.add(state);
                for(int j=0;j<members;j++){
                    int pos=data.readInt(),axis=data.readUnsignedByte(),stress=data.readUnsignedByte();long owner=data.readLong();
                    if(owner<0||!positions.add(pos)||axis>5||stress>65||(state.connected()?stress==0:stress!=0))return;
                    Building b=expected.get(pos);
                    if(live(b)&&shaft(b)&&b.team==Vars.player.team()&&((DirectMechanicalProvider)b).topologyShape()==axis&&!b.inFogTo(Vars.player.team()))
                        if(epoch!=serverEpoch||owner>=owners.getOrDefault(b,-1L))next.put(b,new Member(state,stress,b.team.id,axis,owner));
                }
            }
            if(data.available()!=0)return;
            if(epoch!=serverEpoch)owners.clear();
            for(var entry:next.entrySet())owners.put(entry.getKey(),entry.getValue().owner);
            samples.clear();samples.putAll(next);clocks.clear();clocks.addAll(nextClocks);
            serverEpoch=epoch;lastTimestamp=timestamp;lastSample=System.nanoTime();waiting=false;chunks=null;
        }catch(IOException|RuntimeException ignored){waiting=false;chunks=null;}
    }
    private static Member sample(Building b){
        var m=samples.get(b);
        return m!=null&&Vars.player!=null&&b.team==Vars.player.team()&&b.team.id==m.team&&((DirectMechanicalProvider)b).topologyShape()==m.axis&&
            live(b)&&!b.inFogTo(Vars.player.team())&&System.nanoTime()-lastSample<expiry?m:null;
    }
    public static double rpm(Building b){var m=sample(b);return m==null?Double.NaN:m.state.rpm();}
    public static double torque(Building b){var m=sample(b);return m==null?Double.NaN:m.state.connected()?m.state.torque():0;}
    public static double stress(Building b){var m=sample(b);return m==null?Double.NaN:m.stress;}
    public static double phase(Building b){var m=sample(b);return m==null?Double.NaN:m.state.phase();}
}
