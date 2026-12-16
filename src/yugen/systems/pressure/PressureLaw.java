package yugen.systems.pressure;

public record PressureLaw(double volume,double coefficient,double stiffness){
    public PressureLaw{
        if(!Double.isFinite(volume)||volume<=0||!Double.isFinite(coefficient)||coefficient<=0||
            !Double.isFinite(stiffness)||stiffness<1||!Double.isFinite(coefficient*stiffness/volume))
            throw new IllegalArgumentException("pressure law");
    }
    public double pressure(double quantity){
        if(!Double.isFinite(quantity)||quantity<0)throw new IllegalArgumentException("quantity");
        double u=quantity/volume;
        return coefficient*(Math.min(u,1)+stiffness*Math.max(0,u-1));
    }
    public double quantity(double pressure){
        if(!Double.isFinite(pressure)||pressure<0)throw new IllegalArgumentException("pressure");
        double u=pressure/coefficient;
        return volume*(Math.min(u,1)+Math.max(0,u-1)/stiffness);
    }
    public double slope(){return coefficient*stiffness/volume;}
}
