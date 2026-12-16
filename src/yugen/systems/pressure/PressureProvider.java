package yugen.systems.pressure;

import java.util.List;

public interface PressureProvider{
    List<PressureChamber> pressureChambers();
    default int pressureRotation(){return 0;}
    default void pressureProduction(double seconds,PressureManager.Ledger ledger){}
}
