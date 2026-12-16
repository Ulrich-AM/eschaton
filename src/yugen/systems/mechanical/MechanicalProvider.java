package yugen.systems.mechanical;

import java.util.List;
import yugen.systems.mechanical.MechanicalTopology.*;

public interface MechanicalProvider{
    List<Definition> mechanicalChannels();
    default int mechanicalRotation(){return 0;}
    default Capability mechanicalCapability(int channel){return new Capability(0,0,0,false);}
    default Demand mechanicalDemand(int channel){return new Demand(false,0,0,0,0);}
}
