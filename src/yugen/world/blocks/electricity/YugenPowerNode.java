package yugen.world.blocks.electricity;

import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.math.geom.Point2;
import arc.struct.IntSeq;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.core.Renderer;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.blocks.power.PowerNode;
import mindustry.world.meta.Env;
import yugen.systems.electricity.ElectricalDevice;
import yugen.systems.electricity.ElectricalNetwork;
import yugen.systems.electricity.ElectricalNetworkManager;

public class YugenPowerNode extends Block{
    public float laserRange = 6f;
    public int maxNodes = 10;

    public YugenPowerNode(String name){
        super(name);
        update = true;
        solid = true;
        configurable = true;
        saveConfig = true;
        sync = true;
        noUpdateDisabled = true;
        canOverdrive = false;
        envEnabled = Env.any;

        config(Integer.class, (YugenPowerNodeBuild node, Integer target) -> node.toggleLink(target));
        config(Point2[].class, (YugenPowerNodeBuild node, Point2[] points) -> node.replaceLinks(points));
    }

    @Override
    public void load(){
        super.load();
        region = Blocks.powerNode.region;
    }

    @Override
    public void init(){
        super.init();
        clipSize = Math.max(clipSize, laserRange * Vars.tilesize * 2f);
    }

    @Override
    public void setBars(){
        super.setBars();
        addBar("yugen-links", building -> new Bar(
            () -> "Connections: " + ((YugenPowerNodeBuild)building).links.size + "/" + maxNodes,
            () -> Pal.accent,
            () -> (float)((YugenPowerNodeBuild)building).links.size / maxNodes
        ));
        addBar("yugen-power", building -> new Bar(
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                if(network == null) return "Power: 0/0 p/s";
                return "Power: " + network.production + "/" + network.demand + " p/s";
            },
            () -> Pal.powerBar,
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                return network == null ? 0f : network.satisfaction();
            }
        ));
        addBar("yugen-impelles", building -> new Bar(
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                return "Impelles: " + (network == null || network.impelles < 0 ?
                    "none" : network.impelles + " Imp");
            },
            () -> Pal.accent,
            //impelles is a potential rather than a stored quantity
            //the bar indicates whether a source establishes a potential
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                return network != null && network.impelles >= 0 ? 1f : 0f;
            }
        ));
    }

    public class YugenPowerNodeBuild extends Building implements ElectricalDevice{
        public final IntSeq links = new IntSeq();

        public int maxConnections(){
            return maxNodes;
        }

        //links never contact vanilla power modules or power graphs
        public boolean linkValid(Building target){
            if(target == null || target == this || !(target instanceof ElectricalDevice)) return false;
            if(target.team != team || !target.isValid()) return false;

            float range = laserRange * Vars.tilesize + (target.block.size - 1f) * Vars.tilesize * 0.5f;
            if(dst2(target) > range * range) return false;

            return !PowerNode.insulated(this, target);
        }

        public void toggleLink(int position){
            if(links.contains(position)){
                removeLink(position);
                ElectricalNetworkManager.invalidate();
                return;
            }

            Building target = Vars.world.build(position);
            if(!linkValid(target) || links.size >= maxNodes) return;

            if(target instanceof YugenPowerNodeBuild node && node.links.size >= node.maxConnections()
                && !node.links.contains(pos())) return;
            if(!ElectricalNetworkManager.canJoin(this, target)) return;

            links.add(position);
            if(target instanceof YugenPowerNodeBuild node){
                node.links.addUnique(pos());
            }
            ElectricalNetworkManager.invalidate();
        }

        private void removeLink(int position){
            links.removeValue(position);
            Building target = Vars.world.build(position);
            if(target instanceof YugenPowerNodeBuild node){
                node.links.removeValue(pos());
            }
        }

        public void replaceLinks(Point2[] points){
            IntSeq old = new IntSeq(links);
            for(int i = 0; i < old.size; i++){
                removeLink(old.get(i));
            }

            ElectricalNetworkManager.invalidate();

            if(points == null) return;
            for(Point2 point : points){
                if(links.size >= maxNodes) break;
                toggleLink(Point2.pack(tileX() + point.x, tileY() + point.y));
            }
        }

        @Override
        public void created(){
            super.created();
            ElectricalNetworkManager.invalidate();
        }

        @Override
        public void onProximityUpdate(){
            super.onProximityUpdate();
            ElectricalNetworkManager.invalidate();
        }

        @Override
        public void onRemoved(){
            super.onRemoved();
            ElectricalNetworkManager.disconnectRemoved(pos());
        }

        @Override
        public boolean onConfigureBuildTapped(Building other){
            if(other == this){
                deselect();
                return false;
            }
            if(other instanceof ElectricalDevice){
                configure(other.pos());
                return false;
            }
            return true;
        }

        @Override
        public void drawSelect(){
            super.drawSelect();
            Draw.color(Pal.accent);
            Drawf.circles(x, y, laserRange * Vars.tilesize);
            Draw.reset();
        }

        @Override
        public void drawConfigure(){
            Draw.color(Pal.accent);
            Drawf.circles(x, y, laserRange * Vars.tilesize);
            for(int tx = tileX() - (int)laserRange - 2; tx <= tileX() + laserRange + 2; tx++){
                for(int ty = tileY() - (int)laserRange - 2; ty <= tileY() + laserRange + 2; ty++){
                    Building other = Vars.world.build(tx, ty);
                    if(linkValid(other)){
                        Drawf.square(other.x, other.y, other.block.size * Vars.tilesize * 0.5f + 1f,
                            links.contains(other.pos()) ? Pal.place : Pal.accent);
                    }
                }
            }
            Draw.reset();
        }

        @Override
        public void draw(){
            super.draw();
            if(Mathf.zero(Renderer.laserOpacity) || isPayload()) return;

            PowerNode vanilla = (PowerNode)Blocks.powerNode;
            Draw.z(Layer.power);
            Draw.color(Pal.powerLight);

            for(int i = 0; i < links.size; i++){
                Building other = Vars.world.build(links.get(i));
                if(!linkValid(other)) continue;

                //each node pair draws its laser only once
                if(other instanceof YugenPowerNodeBuild && other.pos() < pos()) continue;

                float angle = angleTo(other);
                float dx = Mathf.cosDeg(angle), dy = Mathf.sinDeg(angle);
                float start = block.size * Vars.tilesize / 2f - 1.5f;
                float end = other.block.size * Vars.tilesize / 2f - 1.5f;

                Drawf.laser(vanilla.laser, vanilla.laserEnd, vanilla.laserEnd,
                    x + dx * start, y + dy * start,
                    other.x - dx * end, other.y - dy * end, 0.25f, true, true);
            }
            Draw.reset();
        }

        @Override
        public Point2[] config(){
            Point2[] points = new Point2[links.size];
            for(int i = 0; i < points.length; i++){
                Point2 point = Point2.unpack(links.get(i));
                points[i] = point.sub(tileX(), tileY());
            }
            return points;
        }

        @Override
        public void write(Writes write){
            super.write(write);
            write.s(links.size);
            for(int i = 0; i < links.size; i++){
                write.i(links.get(i));
            }
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);
            links.clear();
            int count = read.s();
            for(int i = 0; i < count; i++){
                int position = read.i();
                if(i < maxNodes && !links.contains(position)) links.add(position);
            }
            ElectricalNetworkManager.invalidate();
        }
    }
}
