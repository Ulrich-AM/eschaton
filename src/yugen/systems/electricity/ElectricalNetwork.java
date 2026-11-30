package yugen.systems.electricity;

import arc.struct.Seq;
import mindustry.gen.Building;

public final class ElectricalNetwork{
    public final Seq<Building> members = new Seq<>();

    public int impelles = -1;
    public long production;
    public long demand;
    public boolean satisfied;

    public void solve(){
        Building firstLiveSource = null;
        int firstPotential = -1;
        boolean existingPotentialSupported = false;

        //hold the previous potential as long as a live source supports it
        //this prevents a newly configured conflicting source from changing the whole network
        for(Building member : members){
            ElectricalDevice device = (ElectricalDevice)member;
            if(!device.isElectricalSource() || device.electricalProduction() <= 0) continue;

            if(device.electricalImpelles() == impelles){
                existingPotentialSupported = true;
            }

            if(firstLiveSource == null || member.pos() < firstLiveSource.pos()){
                firstLiveSource = member;
                firstPotential = device.electricalImpelles();
            }
        }

        if(!existingPotentialSupported){
            //the smallest tile position is the deterministic fallback on first load
            impelles = firstPotential;
        }

        production = 0L;
        demand = 0L;

        for(Building member : members){
            ElectricalDevice device = (ElectricalDevice)member;

            //sources with incompatible potential remain connected but cannot contribute
            if(device.isElectricalSource() && device.electricalImpelles() == impelles){
                production += device.electricalProduction();
            }

            //only eligible consumers with actual crafting work count toward demand
            if(device.isElectricalConsumer() && impelles >= device.minimumImpelles()
                && impelles <= device.maximumImpelles()){
                demand += device.electricalDemand();
            }
        }

        //full-speed or fully stopped with no partial allocation during phase 1
        satisfied = production >= demand && production > 0;
    }

    public float satisfaction(){
        return demand <= 0L ? (production > 0L ? 1f : 0f) :
            (float)Math.min(1d, (double)production / demand);
    }

    public ElectricalStatus statusFor(Building building){
        if(members.size <= 1) return ElectricalStatus.disconnected;
        if(!building.enabled) return ElectricalStatus.disabled;

        ElectricalDevice device = (ElectricalDevice)building;
        if(impelles >= 0){
            if(impelles < device.minimumImpelles()) return ElectricalStatus.undervoltage;
            if(impelles > device.maximumImpelles()) return ElectricalStatus.overvoltage;
        }

        if(impelles < 0 || production <= 0L || !satisfied){
            return ElectricalStatus.insufficientPower;
        }

        return ElectricalStatus.operational;
    }
}
