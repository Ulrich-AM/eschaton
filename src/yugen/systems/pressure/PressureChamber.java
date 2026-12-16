//--- STUFF ---
//define immutable chamber properties and fluid response
//validate authoritative quantity and identity changes

package yugen.systems.pressure;

import java.util.*;
import yugen.systems.mechanical.MechanicalTopology.Port;

public final class PressureChamber{
    public record Fluid(String name,boolean gas){
        public Fluid{if(name==null||name.isBlank())throw new IllegalArgumentException("fluid name");}
    }
    public record Definition(int index,double volume,double capacity,double safe,double rupture,double resistance,
                             double gasK,double liquidK,double stiffness,Set<Fluid> allowed,List<Port> ports){
        public Definition{
            allowed=Set.copyOf(allowed);ports=List.copyOf(ports);
            if(index<0||allowed.isEmpty()||!positive(capacity)||!positive(safe)||!positive(rupture)||
                rupture<safe||!positive(resistance)||!positive(1/resistance))throw new IllegalArgumentException("chamber");
            Set<String> names=new HashSet<>();
            for(Fluid f:allowed){
                if(!names.add(f.name()))throw new IllegalArgumentException("duplicate fluid");
                PressureLaw law=new PressureLaw(volume,f.gas()?gasK:liquidK,f.gas()?1:stiffness);
                double p=law.pressure(capacity);
                if(!Double.isFinite(p)||p<=rupture)throw new IllegalArgumentException("unreachable rupture");
            }
        }
        public PressureLaw law(Fluid f){
            if(!allowed.contains(f))throw new IllegalArgumentException("incompatible fluid");
            return new PressureLaw(volume,f.gas()?gasK:liquidK,f.gas()?1:stiffness);
        }
        public double maxSlope(){
            double m=0;for(Fluid f:allowed)m=Math.max(m,law(f).slope());return m;
        }
        public Fluid fluid(String name){for(Fluid f:allowed)if(f.name().equals(name))return f;return null;}
    }
    private static boolean positive(double x){return Double.isFinite(x)&&x>0;}
    public final Definition definition;
    private Fluid fluid;
    private double quantity;
    private long version;
    public PressureChamber(Definition definition){this.definition=Objects.requireNonNull(definition);}
    public Fluid fluid(){return fluid;}
    public double quantity(){return quantity;}
    public long version(){return version;}
    public double pressure(){return fluid==null?0:definition.law(fluid).pressure(quantity);}
    public boolean ruptured(){return pressure()>=definition.rupture();}
    public void restore(Fluid f,double q){
        if(!Double.isFinite(q)||q<0||q>definition.capacity()||q>0&&(f==null||!definition.allowed().contains(f)))
            throw new IllegalArgumentException("invalid chamber contents");
        fluid=q==0?null:f;quantity=q;version++;
    }
    public double inject(Fluid f,double maximum,double target){
        if(!definition.allowed().contains(f)||fluid!=null&&!fluid.equals(f)||!Double.isFinite(maximum)||maximum<0||
            !Double.isFinite(target)||target<0)return 0;
        double next=Math.max(quantity,Math.min(definition.capacity(),Math.min(quantity+maximum,definition.law(f).quantity(target))));
        double added=next-quantity;
        if(added>0)restore(f,next);
        return added;
    }
    public double drain(double maximum){
        if(!Double.isFinite(maximum)||maximum<0)return 0;
        double next=Math.max(0,quantity-maximum),removed=quantity-next;
        if(removed>0)restore(fluid,next);
        return removed;
    }
}
