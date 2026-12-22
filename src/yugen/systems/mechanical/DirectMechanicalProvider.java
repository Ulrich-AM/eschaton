package yugen.systems.mechanical;

public interface DirectMechanicalProvider extends MechanicalProvider{
    boolean directSource();
    default int topologyShape(){return mechanicalRotation();}
    double directRPM();
    double directTorque();
    DirectChainState directChannel(int index);
    DirectChainState directFallback();
    void directBind(DirectChainState state,int stress,boolean supplied);
    DirectChainState directState();
    boolean directSupplied();
    int directStress();
}
