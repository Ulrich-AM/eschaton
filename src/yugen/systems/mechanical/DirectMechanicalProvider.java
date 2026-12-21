package yugen.systems.mechanical;

public interface DirectMechanicalProvider extends MechanicalProvider{
    boolean directSource();
    double directRPM();
    double directTorque();
    DirectChainState directChannel(int index);
    DirectChainState directFallback();
    void directBind(DirectChainState state,int stress,boolean supplied);
    DirectChainState directState();
    boolean directSupplied();
    int directStress();
}
