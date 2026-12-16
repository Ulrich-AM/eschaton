package yugen.systems.mechanical;

import java.util.List;
import yugen.systems.mechanical.MechanicalTopology.*;

public interface MechanicalProvider{
    List<Definition> mechanicalChannels();
    interface Plan{
        boolean valid();
        void commit();
        default void afterCommit(){}
    }
    Plan NONE=new Plan(){public boolean valid(){return true;}public void commit(){}};
    default void beginMechanicalStep(){}
    default Plan planConsumer(int channel,Result result,double seconds){return NONE;}
    default Plan planSource(int channel,Capability snapshot,double work,double seconds){
        return work>=0&&Double.isFinite(work)&&work<=snapshot.power()*seconds+Math.ulp(snapshot.power()*seconds)*4?NONE:null;
    }
    default double torqueStressWeight(){return .7;}
    default double rpmStressWeight(){return .3;}
    default int mechanicalRotation(){return 0;}
    default Capability mechanicalCapability(int channel,double seconds){return mechanicalCapability(channel);}
    default Capability mechanicalCapability(int channel){return new Capability(0,0,0,false);}
    default Demand mechanicalDemand(int channel){return new Demand(false,0,0,0,0);}
}
