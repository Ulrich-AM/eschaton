package yugen.systems.pressure;

//fluid defaults are separate from chamber-specific effective laws
public record PressureProperties(double sourcePressure,double coefficient,double stiffness,boolean gas){
    public static int defaultTarget(PressureChamber.Fluid fluid,double maximum){
        return (int)Math.round(Math.min(maximum,of(fluid).sourcePressure())*100);
    }
    public static PressureProperties of(PressureChamber.Fluid fluid){
        return fluid.gas()?new PressureProperties(1,1,1,true):new PressureProperties(.5,.5,8,false);
    }
}
