//--- STUFF ---
//register world lifecycle and authoritative update hooks
//queue owner changes and invalidate stale results
//(function update) reconcile owners and rebuild dirty topology
//(function result) expose read only preview state

package yugen.systems.mechanical;

import arc.Events;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType.*;
import mindustry.gen.Building;
import java.util.*;
import yugen.systems.mechanical.MechanicalTopology.*;

public final class MechanicalManager{
    public static final MechanicalManager instance=new MechanicalManager();
    private final Map<Integer,Owner> owners=new HashMap<>();
    private final Set<Building> pending=Collections.newSetFromMap(new IdentityHashMap<>());
    private final MechanicalTopology topology=new MechanicalTopology();
    private boolean installed,dirty=true;
    private long epoch,incarnation,rebuilds;
    private record Owner(Building building,long incarnation,int team,int rotation,List<Node> nodes){}
    public void install(){
        if(installed)return;installed=true;
        Events.on(WorldLoadBeginEvent.class,e->reset());
        Events.on(ResetEvent.class,e->reset());
        Events.on(WorldLoadEvent.class,e->{
            reset();
            for(var tile:Vars.world.tiles)if(tile.build instanceof MechanicalProvider && tile.build.tile==tile)changed(tile.build);
        });
        Events.on(BuildRotateEvent.class,e->changed(e.build));
        Events.on(BuildTeamChangeEvent.class,e->changed(e.build));
        Events.run(Trigger.afterGameUpdate,this::update);
    }
    public void reset(){owners.clear();pending.clear();topology.rebuild(List.of());epoch++;dirty=true;rebuilds=0;}
    private void invalidate(){
        if(!dirty)for(Owner o:owners.values())for(Node n:o.nodes)n.invalidate();
        dirty=true;
    }
    public void changed(Building b){
        if(b instanceof MechanicalProvider){
            Owner o=b.tile==null?null:owners.get(b.pos());
            if(o==null||o.building!=b||o.team!=b.team.id||o.rotation!=b.rotation){pending.add(b);invalidate();}
        }
    }
    public void removed(Building b){
        pending.remove(b);Owner o=owners.get(b.pos());
        if(o!=null&&o.building==b){owners.remove(b.pos());invalidate();}
    }
    private boolean live(Building b){return b.tile!=null&&b.isValid()&&Vars.world.build(b.pos())==b;}
    public void update(){
        if(Vars.net.client()||!Vars.state.isGame()||Vars.state.isPaused()||Vars.state.isEditor()||Vars.world.isGenerating()||!Float.isFinite(Time.delta)||Time.delta<=0)return;
        for(Iterator<Owner> it=owners.values().iterator();it.hasNext();){
            Owner o=it.next();Building b=o.building;
            if(!live(b)){it.remove();invalidate();}
            else if(o.team!=b.team.id||o.rotation!=b.rotation){pending.add(b);invalidate();}
        }
        for(Building b:pending){
            if(!live(b))continue;
            Owner old=owners.get(b.pos());
            if(old!=null&&old.building==b&&old.team==b.team.id&&old.rotation==b.rotation)continue;
            MechanicalProvider p=(MechanicalProvider)b;List<Node> nodes=new ArrayList<>();long id=++incarnation;
            for(Definition d:p.mechanicalChannels())nodes.add(new Node(new Key(epoch,b.tileX(),b.tileY(),d.index()),id,b.block.size,p.mechanicalRotation(),b.team.id,d));
            owners.put(b.pos(),new Owner(b,id,b.team.id,b.rotation,nodes));dirty=true;
        }
        pending.clear();
        for(Owner o:owners.values())for(Node n:o.nodes)if(n.definition.role()==Role.source)
            n.capability=((MechanicalProvider)o.building).mechanicalCapability(n.definition.index());
        if(dirty){
            List<Node> all=new ArrayList<>();for(Owner o:owners.values())all.addAll(o.nodes);
            topology.rebuild(all);dirty=false;rebuilds++;
        }else topology.preview();
    }
    public Result result(Building b,int channel){
        if(Vars.net.client()||dirty||!live(b))return new Result(Status.pending,0,0,0);
        Owner o=owners.get(b.pos());
        if(o!=null&&o.building==b&&o.team==b.team.id&&o.rotation==b.rotation)
            for(Node n:o.nodes)if(n.definition.index()==channel)return n.result();
        return new Result(Status.stale,0,0,0);
    }
    public long rebuildCount(){return rebuilds;}
}
