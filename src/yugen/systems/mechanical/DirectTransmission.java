//--- STUFF ---
//reuse the mechanical topology for isolated direct transmission components
//preserve source channel state and reconstruct disconnected residual motion
//collect conflict and overload failures before the manager commits destruction

package yugen.systems.mechanical;

import mindustry.gen.Building;
import java.util.*;
import static yugen.systems.mechanical.MechanicalTopology.*;

final class DirectTransmission{
    private final MechanicalTopology topology=new MechanicalTopology();
    private final List<Chain> chains=new ArrayList<>();
    private final List<DirectChainState> residuals=new ArrayList<>();
    private final List<Building> conflicts=new ArrayList<>();
    private final Map<Node,Building> buildings=new IdentityHashMap<>();
    private record Chain(DirectMechanicalProvider source,DirectChainState state,List<Building> shafts){}
    void reset(){topology.rebuild(List.of());chains.clear();residuals.clear();conflicts.clear();buildings.clear();}
    private static DirectMechanicalProvider provider(Building b){return (DirectMechanicalProvider)b;}

    void rebuild(Map<Node,Building> registered,Set<Building> changed){
        buildings.clear();buildings.putAll(registered);
        topology.rebuild(registered.keySet());chains.clear();residuals.clear();conflicts.clear();
        Set<DirectChainState> active=Collections.newSetFromMap(new IdentityHashMap<>());
        Set<DirectChainState> remaining=Collections.newSetFromMap(new IdentityHashMap<>());
        //resolve all ownership before detaching source channels
        for(Component component:topology.components()){
            List<Node> nodes=component.forward();
            if(component.status()==Status.multipleSources){
                conflict(nodes,changed);
                continue;
            }
            if(component.status()==Status.preview&&nodes.size()>1){
                Node root=nodes.get(0);
                var source=provider(buildings.get(root));
                var state=source.directChannel(root.definition.index());
                List<Building> shafts=new ArrayList<>();
                for(int i=1;i<nodes.size();i++)shafts.add(buildings.get(nodes.get(i)));
                var first=provider(shafts.get(0));
                state.attach(first.directState().phase());
                active.add(state);
                for(int i=0;i<shafts.size();i++)provider(shafts.get(i)).directBind(state,i+1,true);
                chains.add(new Chain(source,state,List.copyOf(shafts)));
            }else if(component.status()==Status.unpowered||component.status()==Status.cycle){
                DirectChainState state=null;
                for(Node node:nodes){
                    var p=provider(buildings.get(node));
                    if(p.directSource())continue;
                    if(p.directSupplied()){
                        state=DirectChainState.residual(p.directState().rpm(),p.directState().phase());break;
                    }
                    if(state==null||(!state.used()&&p.directState().used()))state=p.directState();
                }
                if(state==null)continue;
                //a disconnected segment may share a residual clock but never a source clock
                if(state.connected())state=DirectChainState.residual(state.rpm(),state.phase());
                for(Node node:nodes)provider(buildings.get(node)).directBind(state,0,false);
                if(remaining.add(state))residuals.add(state);
            }
        }
        for(Node node:registered.keySet()){
            if(node.definition.role()!=Role.source)continue;
            var state=provider(buildings.get(node)).directChannel(node.definition.index());
            if(!active.contains(state)&&state.connected())state.detach();
        }
    }
    private void conflict(List<Node> nodes,Set<Building> changed){
        List<Node> roots=new ArrayList<>();List<Building> shafts=new ArrayList<>();
        for(Node n:nodes)if(n.definition.role()==Role.source)roots.add(n);else shafts.add(buildings.get(n));
        List<Building> triggers=shafts.stream().filter(changed::contains).toList();
        List<Node> newSources=roots.stream().filter(n->changed.contains(buildings.get(n))).toList();
        Set<Building> victims=Collections.newSetFromMap(new IdentityHashMap<>());
        if(shafts.size()==1)victims.add(shafts.get(0));
        else if(triggers.size()==1&&newSources.isEmpty()){
            Building trigger=triggers.get(0);
            for(Building shaft:shafts){
                if(shaft==trigger)continue;
                if(provider(shaft).directSupplied()&&adjacent(trigger,shaft))victims.add(shaft);
            }
            for(Node root:roots)if(adjacent(buildings.get(root),trigger))victims.add(trigger);
            if(victims.isEmpty())adjacentRoots(roots,shafts,victims);
        }else if(triggers.isEmpty()&&newSources.size()==1){
            adjacentRoots(newSources,shafts,victims);
        }else adjacentRoots(roots,shafts,victims);
        conflicts.addAll(victims);
    }
    private static boolean adjacent(Building a,Building b){return Math.abs(a.tileX()-b.tileX())+Math.abs(a.tileY()-b.tileY())==1;}
    private void adjacentRoots(List<Node> roots,List<Building> shafts,Set<Building> out){
        for(Node root:roots){
            var port=contact(root.key.x(),root.key.y(),root.size,root.rotation,root.definition.ports().get(0));
            int dx=arc.math.geom.Geometry.d4x(port.face()),dy=arc.math.geom.Geometry.d4y(port.face());
            for(Building b:shafts)if(b.tileX()==port.x()+dx&&b.tileY()==port.y()+dy)out.add(b);
        }
    }
    List<Building> advance(double seconds){
        if(!conflicts.isEmpty())return List.copyOf(conflicts);
        List<Building> failures=new ArrayList<>();
        for(Chain c:chains){
            var state=c.state;
            state.retarget(c.source.directRPM(),c.source.directTorque());
            state.advance(seconds);
            for(int i=0;i<c.shafts.size();i++){
                if(i+1>65||Math.abs(state.rpm())>70||state.torque()>50){failures.add(c.shafts.get(i));break;}
            }
        }
        for(var s:residuals)s.advance(seconds);
        return failures;
    }
    List<Building> conflicts(){return List.copyOf(conflicts);}
}
