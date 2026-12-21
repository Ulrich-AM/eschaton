//--- STUFF ---
//register world lifecycle and authoritative update hooks
//queue owner changes and invalidate stale results
//(function update) reconcile owners and rebuild dirty topology
//(function step) preserve independent transaction plans across destruction callbacks
//(function result) expose read only solved state

package yugen.systems.mechanical;

import arc.Events;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType.*;
import mindustry.gen.Building;
import java.util.*;
import yugen.systems.mechanical.MechanicalTopology.*;
import yugen.systems.mechanical.MechanicalProvider.Plan;

public final class MechanicalManager{
    public static final MechanicalManager instance=new MechanicalManager();
    private final Map<Integer,Owner> owners=new HashMap<>();
    private final Set<Building> pending=Collections.newSetFromMap(new IdentityHashMap<>());
    private final MechanicalTopology topology=new MechanicalTopology();
    private final DirectTransmission direct=new DirectTransmission();
    private final Set<Building> connectionChanges=Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean loading;
    private boolean installed,dirty=true;
    private long transaction;
    private double workBudget,committedWork,productiveWork;
    public double workBudget(){return workBudget;}
    public double committedWork(){return committedWork;}
    public double productiveWork(){return productiveWork;}
    public double dissipatedWork(){return Math.max(0,committedWork-productiveWork);}
    private final Set<Building> removed=Collections.newSetFromMap(new IdentityHashMap<>());
    private long epoch,incarnation,rebuilds;
    private double simulationSeconds;
    private final Set<Node> legacyNodes=Collections.newSetFromMap(new IdentityHashMap<>());
    public long worldEpoch(){return epoch;}
    public long ownerIdentity(Building b){var o=owners.get(b.pos());return o!=null&&o.building==b?o.incarnation:-1;}
    public double simulationSeconds(){return simulationSeconds;}
    private record Owner(Building building,long incarnation,int team,int rotation,List<Node> nodes){}
    public void install(){
        if(installed)return;installed=true;
        Events.on(WorldLoadBeginEvent.class,e->reset());
        Events.on(ResetEvent.class,e->reset());
        Events.on(WorldLoadEvent.class,e->{
            reset();loading=true;
            for(var tile:Vars.world.tiles)if(tile.build instanceof MechanicalProvider && tile.build.tile==tile)changed(tile.build);
        });
        Events.on(BuildRotateEvent.class,e->changed(e.build));
        Events.on(BuildTeamChangeEvent.class,e->changed(e.build));

    }
    public void reset(){owners.clear();pending.clear();removed.clear();topology.rebuild(List.of());direct.reset();legacyNodes.clear();simulationSeconds=0;connectionChanges.clear();loading=false;epoch++;dirty=true;rebuilds=0;workBudget=committedWork=productiveWork=0;}
    private void invalidate(){
        //dirty publication is guarded separately from the current transaction predictions
        dirty=true;
    }
    public void changed(Building b){
        if(b instanceof MechanicalProvider){
            Owner o=b.tile==null?null:owners.get(b.pos());
            if(o==null||o.building!=b||o.team!=b.team.id||o.rotation!=rotation(b)){pending.add(b);if(!loading)connectionChanges.add(b);invalidate();}
        }
    }
    public void removed(Building b){
        pending.remove(b);connectionChanges.remove(b);if(!Vars.net.client())removed.add(b);invalidate();
    }
    private int rotation(Building b){return b instanceof DirectMechanicalProvider p?p.mechanicalRotation():b.rotation;}
    private boolean live(Building b){return b.tile!=null&&b.isValid()&&Vars.world.build(b.pos())==b;}
    public void update(){
        if(Vars.net.client()||!Vars.state.isGame()||Vars.state.isPaused()||Vars.state.isEditor()||Vars.world.isGenerating()||!Float.isFinite(Time.delta)||Time.delta<=0)return;
        int steps=Math.max(1,Math.min(16,(int)Math.ceil(Time.delta)));
        double seconds=Time.delta/60d/steps;
        for(int i=0;i<steps;i++)step(seconds);
    }
    public void step(double seconds){
        if(Vars.net.client()||!Double.isFinite(seconds)||seconds<=0)return;
        workBudget=committedWork=productiveWork=0;simulationSeconds+=seconds;
        reconcile();
        //resolve conflicts before advancing either direct or legacy values
        for(int round=0;round<4&&!direct.conflicts().isEmpty();round++){
            destroyDirect(direct.conflicts());reconcile();
        }
        var directFailures=direct.advance(seconds);
        solveLegacy(seconds);
        destroyDirect(directFailures);
        if(!directFailures.isEmpty())reconcile();
    }
    private void destroyDirect(List<Building> failures){
        Set<Building> unique=Collections.newSetFromMap(new IdentityHashMap<>());
        for(Building b:failures)if(b instanceof DirectMechanicalProvider p&&!p.directSource()&&live(b)&&owners.get(b.pos())!=null&&owners.get(b.pos()).building==b)unique.add(b);
        for(Building b:unique)if(live(b))b.kill();
    }
    private void reconcile(){
        for(Building b:removed){
            Owner o=owners.get(b.pos());
            if(o!=null&&o.building==b)owners.remove(b.pos());
        }
        removed.clear();
        for(Iterator<Owner> it=owners.values().iterator();it.hasNext();){
            Owner o=it.next();Building b=o.building;
            if(!live(b)){it.remove();invalidate();}
            else if(o.team!=b.team.id||o.rotation!=rotation(b)){pending.add(b);if(!loading)connectionChanges.add(b);invalidate();}
        }
        for(Building b:pending){
            if(!live(b))continue;
            Owner old=owners.get(b.pos());
            if(old!=null&&old.building==b&&old.team==b.team.id&&old.rotation==rotation(b))continue;
            MechanicalProvider p=(MechanicalProvider)b;List<Node> nodes=new ArrayList<>();long id=++incarnation;
            MechanicalTopology.validateDefinitions(b.block.size,p.mechanicalChannels());
            for(Definition d:p.mechanicalChannels())nodes.add(new Node(new Key(epoch,b.tileX(),b.tileY(),d.index()),id,b.block.size,p.mechanicalRotation(),b.team.id,d));
            owners.put(b.pos(),new Owner(b,id,b.team.id,rotation(b),nodes));dirty=true;
        }
        pending.clear();
        if(dirty){
            List<Node> all=new ArrayList<>();Map<Node,Building> directNodes=new IdentityHashMap<>();
            for(Owner o:owners.values())for(Node n:o.nodes){if(o.building instanceof DirectMechanicalProvider)directNodes.put(n,o.building);else all.add(n);}
            if(legacyNodes.size()!=all.size()||!legacyNodes.containsAll(all)){topology.rebuild(all);legacyNodes.clear();legacyNodes.addAll(all);}
            direct.rebuild(directNodes,connectionChanges);connectionChanges.clear();loading=false;dirty=false;rebuilds++;
        }
    }
    public List<Building> directBuildings(){
        List<Building> list=new ArrayList<>();
        if(Vars.net.client()){for(Building b:pending)if(b instanceof DirectMechanicalProvider&&live(b))list.add(b);}
        else for(Owner o:owners.values())if(o.building instanceof DirectMechanicalProvider&&live(o.building))list.add(o.building);
        return list;
    }
    private void solveLegacy(double seconds){
        for(Owner o:owners.values())if(!(o.building instanceof DirectMechanicalProvider))((MechanicalProvider)o.building).beginMechanicalStep();
        for(Owner o:owners.values())if(!(o.building instanceof DirectMechanicalProvider))for(Node n:o.nodes){
            MechanicalProvider provider=(MechanicalProvider)o.building;
            n.capability=n.definition.role()==Role.source?provider.mechanicalCapability(n.definition.index(),seconds):new Capability(0,0,0,false);
            n.demand=n.definition.role()==Role.consumer?provider.mechanicalDemand(n.definition.index()):new Demand(false,0,0,0,0);
            n.torqueWeight=provider.torqueStressWeight();n.rpmWeight=provider.rpmStressWeight();
        }
        long id=++transaction;
        var failures=MechanicalSolver.solve(topology,seconds,id);
        for(Component c:topology.components())if(c.status()==Status.preview&&c.forward().size()>1)workBudget+=c.forward().get(0).capability.power()*seconds;
        //resolve physical failure identities before native callbacks can change the registry
        List<Building> deaths=new ArrayList<>();
        for(var key:failures){Owner o=owners.get(arc.math.geom.Point2.pack(key.x(),key.y()));if(o!=null&&o.incarnation==key.incarnation()&&live(o.building))deaths.add(o.building);}
        for(Building b:deaths)if(live(b))b.kill();
        //unexpected changes can introduce new connections so conservatively cancel this step
        if(!pending.isEmpty()||removed.stream().anyMatch(b->!deaths.contains(b))){
            for(Component c:topology.components())MechanicalSolver.cancel(c,id);
            return;
        }
        for(Component c:topology.components()){
            Node root=c.forward().get(0);
            if(!root.result().valid()||root.result().rpm()<=0)continue;
            List<Plan> plans=new ArrayList<>();boolean valid=true;
            for(Node n:c.forward()){
                Owner o=owners.get(arc.math.geom.Point2.pack(n.key.x(),n.key.y()));
                if(o==null||o.incarnation!=n.incarnation||removed.contains(o.building)||!live(o.building)||o.team!=o.building.team.id||o.rotation!=o.building.rotation){valid=false;break;}
                MechanicalProvider p=(MechanicalProvider)o.building;
                if(n==root&&!n.capability.equals(p.mechanicalCapability(n.definition.index(),seconds))||
                    n.definition.role()==Role.consumer&&!n.demand.equals(p.mechanicalDemand(n.definition.index()))){valid=false;break;}
                Plan plan=n==root?p.planSource(n.definition.index(),n.capability,n.result().work(),seconds):
                    n.result().productive()?p.planConsumer(n.definition.index(),n.result(),seconds):MechanicalProvider.NONE;
                if(plan==null||!plan.valid()){valid=false;break;}plans.add(plan);
            }
            if(valid)for(Plan plan:plans)if(!plan.valid()){valid=false;break;}
            if(!valid){MechanicalSolver.cancel(c,id);continue;}
            double work=root.result().work();
            //source commits first and validated internal consumer changes follow without neighbor callbacks
            try{
                plans.get(0).commit();committedWork+=work;
                for(int i=1;i<plans.size();i++){
                    plans.get(i).commit();
                    if(c.forward().get(i).result().productive())productiveWork+=c.forward().get(i).result().work();
                }
            }catch(RuntimeException e){
                arc.util.Log.err("ESCHATON industrial commitment failed",e);MechanicalSolver.cancel(c,id);continue;
            }
            for(Plan plan:plans)try{plan.afterCommit();}catch(RuntimeException e){arc.util.Log.err("ESCHATON post commitment notification failed",e);}
        }
    }
    public Result result(Building b,int channel){
        if(Vars.net.client()||dirty||!live(b))return new Result(Status.pending,0,0,0);
        Owner o=owners.get(b.pos());
        if(o!=null&&o.building==b&&o.team==b.team.id&&o.rotation==rotation(b))
            for(Node n:o.nodes)if(n.definition.index()==channel)return n.result();
        return new Result(Status.stale,0,0,0);
    }
    public long rebuildCount(){return rebuilds;}
}
