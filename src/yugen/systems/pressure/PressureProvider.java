package yugen.systems.pressure;

import java.util.List;

public interface PressureProvider{
    List<PressureChamber> pressureChambers();
    default int pressureRotation(){return 0;}
    default double outletConductance(int chamberIndex){return 0;}
    default int productionOrder(){return 2;}
    default void pressureProduction(double seconds,PressureManager.Ledger ledger){}
}
