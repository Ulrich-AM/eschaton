package yugen.systems.electricity;

import arc.struct.IntMap;
import arc.struct.ObjectMap;
import arc.struct.ObjectSet;
import arc.struct.Queue;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import yugen.world.blocks.electricity.YugenPowerNode.YugenPowerNodeBuild;

public final class ElectricalNetworkManager{
    private static final Seq<ElectricalNetwork> networks = new Seq<>();
    private static final ObjectMap<Building, ElectricalNetwork> memberships = new ObjectMap<>();
    private static boolean dirty = true;

    private ElectricalNetworkManager(){}

    public static void invalidate(){
        dirty = true;
    }

    public static void reset(){
        networks.clear();
        memberships.clear();
        dirty = true;
    }

    public static void disconnectRemoved(int position){
        //tile coordinates can be reused by a different building in the same update
        //remove the old edges instead of silently linking to the replacement
        Groups.build.each(building -> {
            if(building instanceof YugenPowerNodeBuild node){
                node.links.removeValue(position);
            }
        });
        invalidate();
    }

    public static ElectricalNetwork network(Building building){
        return memberships.get(building);
    }

    public static ElectricalStatus status(Building building){
        ElectricalNetwork net = memberships.get(building);
        return net == null ? ElectricalStatus.disconnected : net.statusFor(building);
    }

    public static void update(){
        if(!Vars.state.isGame() || Vars.state.isPaused()) return;

        if(dirty){
            rebuild();
        }

        //the graph is solved once before buildings update
        //there is no dependence on individual building update order
        for(ElectricalNetwork network : networks){
            network.solve();
        }
    }

    public static boolean canJoin(Building first, Building second){
        if(dirty){
            rebuild();
        }

        ElectricalNetwork a = memberships.get(first);
        ElectricalNetwork b = memberships.get(second);

        if(a == null || b == null || a == b) return true;

        //do not allow a connection between two energized incompatible networks
        a.solve();
        b.solve();
        return a.impelles < 0 || b.impelles < 0 || a.impelles == b.impelles;
    }

    private static void rebuild(){
        dirty = false;

        ObjectMap<Building, ElectricalNetwork> old = new ObjectMap<>(memberships);
        memberships.clear();
        networks.clear();

        Seq<Building> devices = new Seq<>();
        IntMap<Building> positions = new IntMap<>();
        ObjectMap<Building, Seq<Building>> adjacent = new ObjectMap<>();

        //scan active building entities once when the topology changes
        Groups.build.each(building -> {
            if(building instanceof ElectricalDevice && building.isValid()){
                devices.add(building);
                positions.put(building.pos(), building);
                adjacent.put(building, new Seq<>());
            }
        });

        for(Building building : devices){
            if(!(building instanceof YugenPowerNodeBuild node)) continue;

            //discard links to removed, replaced, distant or hostile buildings
            for(int i = node.links.size - 1; i >= 0; i--){
                Building other = positions.get(node.links.get(i));

                if(!node.linkValid(other)){
                    node.links.removeIndex(i);
                    continue;
                }

                if(other instanceof YugenPowerNodeBuild otherNode &&
                    !otherNode.links.contains(node.pos())){
                    if(otherNode.links.size < otherNode.maxConnections()){
                        otherNode.links.add(node.pos());
                    }else{
                        node.links.removeIndex(i);
                        continue;
                    }
                }

                adjacent.get(node).add(other);
                adjacent.get(other).add(node);
            }
        }

        ObjectSet<Building> visited = new ObjectSet<>();
        Queue<Building> queue = new Queue<>();

        for(Building building : devices){
            if(!visited.add(building)) continue;

            ElectricalNetwork network = new ElectricalNetwork();
            queue.addLast(building);

            while(queue.size > 0){
                Building current = queue.removeFirst();
                network.members.add(current);
                memberships.put(current, network);

                for(Building next : adjacent.get(current)){
                    if(visited.add(next)){
                        queue.addLast(next);
                    }
                }
            }

            //preserve old potential if a component splits or is rebuilt
            //the solver will replace it only when no remaining source supports it
            for(Building member : network.members){
                ElectricalNetwork previous = old.get(member);
                if(previous != null && previous.impelles >= 0){
                    network.impelles = previous.impelles;
                    break;
                }
            }

            network.solve();
            networks.add(network);
        }
    }
}
