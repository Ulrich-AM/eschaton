package yugen.world.blocks.electricity;

import arc.Core;
import arc.graphics.Color;
import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.graphics.Pal;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.draw.DrawDefault;
import mindustry.world.draw.DrawFlame;
import mindustry.world.draw.DrawMulti;
import yugen.systems.electricity.ElectricalDevice;
import yugen.systems.electricity.ElectricalNetwork;
import yugen.systems.electricity.ElectricalNetworkManager;
import yugen.systems.electricity.ElectricalStatus;

public class YugenSiliconSmelter extends GenericCrafter{
    public int requiredPowerPerSecond = 30;
    public int minimumVoltage = 5;
    public int maximumVoltage = 20;

    public YugenSiliconSmelter(String name){
        super(name);

        //reuse vanilla drawing behavior but bind it to vanilla atlas regions
        drawer = new DrawMulti(new DrawDefault(), new DrawFlame(Color.valueOf("ffef99")){
            @Override
            public void load(Block block){
                super.load(block);
                top = Core.atlas.find("silicon-smelter-top");
            }
        });
    }

    @Override
    public void load(){
        super.load();
        region = Blocks.siliconSmelter.region;
    }

    @Override
    public void setBars(){
        super.setBars();
        addBar("yugen-power", building -> new Bar(
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                long available = network == null ? 0L : network.production;
                long required = network == null ? requiredPowerPerSecond :
                    Math.max(requiredPowerPerSecond, network.demand);
                return "Power: " + available + "/" + required + " p/s";
            },
            () -> Pal.powerBar,
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                if(network == null) return 0f;
                long required = Math.max(requiredPowerPerSecond, network.demand);
                return Math.min(1f, network.production / (float)required);
            }
        ));
        addBar("yugen-impelles", building -> new Bar(
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                String current = network == null || network.impelles < 0 ?
                    "none" : Integer.toString(network.impelles);
                return "Impelles: " + current + " (need " + minimumVoltage + "-" + maximumVoltage + ")";
            },
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                if(network == null || network.impelles < 0) return Color.gray;
                return network.impelles >= minimumVoltage && network.impelles <= maximumVoltage ?
                    Pal.accent : Color.scarlet;
            },
            () -> {
                ElectricalNetwork network = ElectricalNetworkManager.network(building);
                return network != null &&
                    network.impelles >= minimumVoltage && network.impelles <= maximumVoltage ? 1f : 0f;
            }
        ));
        addBar("yugen-status", building -> new Bar(
            () -> ElectricalNetworkManager.status(building).label,
            () -> ElectricalNetworkManager.status(building) == ElectricalStatus.operational ?
                Pal.accent : Color.scarlet,
            () -> ElectricalNetworkManager.status(building) == ElectricalStatus.operational ? 1f : 0f
        ));
    }

    public class YugenSiliconSmelterBuild extends GenericCrafterBuild implements ElectricalDevice{
        @Override
        public boolean isElectricalConsumer(){
            return true;
        }

        @Override
        public long electricalDemand(){
            //count only crafters that can use inputs and have output space
            if(!enabled || !shouldConsume() || items == null ||
                items.get(Items.coal) < 1 || items.get(Items.sand) < 2) return 0L;
            return requiredPowerPerSecond;
        }

        @Override
        public int minimumImpelles(){
            return minimumVoltage;
        }

        @Override
        public int maximumImpelles(){
            return maximumVoltage;
        }

        @Override
        public float efficiencyScale(){
            return ElectricalNetworkManager.status(this) == ElectricalStatus.operational ? 1f : 0f;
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
    }
}
