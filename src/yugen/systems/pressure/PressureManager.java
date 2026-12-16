//--- STUFF ---
//register world scoped chamber owners and queue topology changes
//(function step) reconcile topology and perform authoritative fluid transactions
//account external inputs outputs and discarded chamber contents

package yugen.systems.pressure;

import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType.*;
import mindustry.gen.Building;
import mindustry.world.Tile;
import mindustry.content.Blocks;
import mindustry.entities.Puddles;
import yugen.systems.mechanical.MechanicalTopology;
import java.util.*;
import yugen.systems.mechanical.MechanicalTopology.Key;
import yugen.systems.pressure.PressureChamber.Fluid;

public final class PressureManager{
    public static final PressureManager instance=new PressureManager();
    public enum Reason{testSource,testSink,manualWater,recipeWater,recipeSteam,gearboxSteam,liquidLeak,gasVent,removal,rupture}
    public static final class Ledger{
        private final Map<Fluid,Double> injected=new HashMap<>(),drained=new HashMap<>(),discarded=new HashMap<>();
        private final Map<Reason,Map<Fluid,Double>> byReason=new EnumMap<>(Reason.class);
        private double roundoff;
        public void inject(Fluid f,double amount){inject(f,amount,Reason.testSource);}
        public void inject(Fluid f,double amount,Reason reason){record(injected,f,amount);detail(reason,f,amount);}
        public void drain(Fluid f,double amount){drain(f,amount,Reason.testSink);}
        public void drain(Fluid f,double amount,Reason reason){record(drained,f,amount);detail(reason,f,amount);}
        private void discard(Fluid f,double amount,Reason reason){record(discarded,f,amount);detail(reason,f,amount);}
        private void detail(Reason reason,Fluid f,double amount){if(amount>0&&f!=null)record(byReason.computeIfAbsent(reason,r->new HashMap<>()),f,amount);}
        public Map<Fluid,Double> quantities(Reason reason){return Map.copyOf(byReason.getOrDefault(reason,Map.of()));}
        private void record(Map<Fluid,Double> map,Fluid f,double amount){
            if(amount>0&&f!=null)map.merge(f,amount,Double::sum);
        }
        public Map<Fluid,Double> injected(){return Map.copyOf(injected);}
        public Map<Fluid,Double> drained(){return Map.copyOf(drained);}
        public Map<Fluid,Double> discarded(){return Map.copyOf(discarded);}
        public double roundoff(){return roundoff;}
    }
    private record Owner(Building building,long incarnation,int team,int rotation,List<PressureNetwork.Node> nodes){}
    private final Map<Integer,Owner> owners=new TreeMap<>();
    private final Set<Building> pending=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Building> removed=Collections.newSetFromMap(new IdentityHashMap<>());
    private final PressureNetwork network=new PressureNetwork();
    private Ledger ledger=new Ledger();
    private long epoch,incarnation,rebuilds;
    private boolean installed,dirty=true,limited;
    public void install(){
        if(installed)return;installed=true;
        Events.on(WorldLoadBeginEvent.class,e->reset());
        Events.on(ResetEvent.class,e->reset());
        Events.on(WorldLoadEvent.class,e->{
            reset();
            for(var tile:Vars.world.tiles)if(tile.build instanceof PressureProvider&&tile.build.tile==tile)changed(tile.build);
        });
        Events.on(BuildRotateEvent.class,e->changed(e.build));
        Events.on(BuildTeamChangeEvent.class,e->changed(e.build));
    }
    public void reset(){
        owners.clear();pending.clear();removed.clear();network.rebuild(List.of());
        ledger=new Ledger();epoch++;rebuilds=0;dirty=true;limited=false;
    }
    public Ledger ledger(){return ledger;}
    public long rebuildCount(){return rebuilds;}
    public boolean limited(){return limited;}
    public boolean pending(){return dirty;}
    public void changed(Building b){
        if(!(b instanceof PressureProvider))return;
        Owner o=b.tile==null?null:owners.get(b.pos());
        if(o==null||o.building()!=b||o.team()!=b.team.id||o.rotation()!=b.rotation){pending.add(b);dirty=true;}
    }
    public void removed(Building b){remove(b,Reason.removal);}
    private void remove(Building b,Reason reason){
        if(!Vars.net.client()&&b instanceof PressureProvider provider){
            for(PressureChamber c:provider.pressureChambers()){
                ledger.discard(c.fluid(),c.quantity(),reason);c.drain(c.quantity());
            }
        }
        pending.remove(b);removed.add(b);dirty=true;
    }
    private boolean live(Building b){return b.tile!=null&&b.isValid()&&Vars.world.build(b.pos())==b&&!removed.contains(b);}
    private void reconcile(){
        for(Building b:removed){
            Owner o=owners.get(b.pos());if(o!=null&&o.building()==b)owners.remove(b.pos());
        }
        removed.clear();
        for(var it=owners.values().iterator();it.hasNext();){
            Owner o=it.next();Building b=o.building();
            if(!live(b)){
                for(var n:o.nodes()){var c=n.chamber();ledger.discard(c.fluid(),c.quantity(),Reason.removal);c.drain(c.quantity());}
                it.remove();dirty=true;
            }else if(o.team()!=b.team.id||o.rotation()!=b.rotation){pending.add(b);dirty=true;}
        }
        for(Building b:pending){
            if(!live(b))continue;
            PressureProvider p=(PressureProvider)b;List<PressureNetwork.Node> nodes=new ArrayList<>();
            long id=++incarnation;
            for(PressureChamber c:p.pressureChambers()){
                nodes.add(new PressureNetwork.Node(new Key(epoch,b.tileX(),b.tileY(),c.definition.index()),id,b.block.size,p.pressureRotation(),b.team.id,c));
            }
            owners.put(b.pos(),new Owner(b,id,b.team.id,b.rotation,List.copyOf(nodes)));dirty=true;
        }
        pending.clear();
        if(dirty){
            List<PressureNetwork.Node> all=new ArrayList<>();for(Owner o:owners.values())all.addAll(o.nodes());
            network.rebuild(all);dirty=false;rebuilds++;
        }
    }
    private boolean valid(){
        if(dirty)return false;
        for(Owner o:owners.values())if(!live(o.building())||o.team()!=o.building().team.id||o.rotation()!=o.building().rotation)return false;
        return true;
    }
    private void rupture(){
        List<Building> failures=new ArrayList<>();
        for(Owner o:owners.values())if(live(o.building())&&o.nodes().stream().anyMatch(n->n.chamber().ruptured()))failures.add(o.building());
        for(Building b:failures)if(live(b)){
            remove(b,Reason.rupture);b.kill();
        }
    }
    private Tile outlet(PressureNetwork.Node n){
        Owner o=owners.get(arc.math.geom.Point2.pack(n.key().x(),n.key().y()));
        if(o==null||o.incarnation()!=n.incarnation()||!live(o.building()))return null;
        Building b=o.building();
        if(((PressureProvider)b).outletConductance(n.key().index())<=0)return null;
        Tile tile=b.tile.nearby(b.rotation);
        return tile!=null&&tile.build==null&&tile.block()==Blocks.air&&!tile.floor().solid?tile:null;
    }
    private void discharge(){
        for(var leak:network.leaks()){
            Fluid f=leak.fluid();ledger.drain(f,leak.amount(),f.gas()?Reason.gasVent:Reason.liquidLeak);
            Tile tile=outlet(leak.node());if(tile==null)continue;
            var liquid=Vars.content.liquids().find(l->l.name.equals(f.name()));
            if(liquid==null)continue;
            if(f.gas()){
                if(!Vars.headless&&arc.math.Mathf.chanceDelta(.06))liquid.vaporEffect.at(tile.worldx(),tile.worldy(),liquid.gasColor);
            }else{
                float amount=(float)Math.min(Float.MAX_VALUE,leak.amount());
                if(amount>leak.amount())amount=Math.nextDown(amount);
                if(amount>0)Puddles.deposit(tile,liquid,amount);
            }
        }
    }
    public void prepare(){
        if(Vars.net.client())return;
        reconcile();rupture();if(dirty)reconcile();
    }
    public void step(double seconds){
        if(Vars.net.client()||!Double.isFinite(seconds)||seconds<=0)return;
        prepare();
        for(int order=0;order<=2;order++)for(Owner o:owners.values())if(live(o.building())){
            PressureProvider p=(PressureProvider)o.building();if(p.productionOrder()==order)p.pressureProduction(seconds,ledger);
        }
        rupture();if(dirty)reconcile();
        double remaining=seconds;
        limited=false;
        //retain elapsed time when a rupture changes the graph between passive steps
        for(int budget=16;budget>0&&remaining>0;budget--){
            if(dirty)reconcile();
            network.updateOutlets(n->{
                Tile tile=outlet(n);if(tile==null)return 0;
                Owner o=owners.get(arc.math.geom.Point2.pack(n.key().x(),n.key().y()));
                return ((PressureProvider)o.building()).outletConductance(n.key().index());
            });
            double h=network.stableStep(remaining,budget);
            boolean success=network.step(h,1,this::valid,()->{discharge();rupture();});
            limited|=network.limited();ledger.roundoff+=network.roundoff();
            if(!success)break;
            remaining=Math.max(0,remaining-h);
        }
    }
}
