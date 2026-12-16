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
    public static final class Definition{
        private final int index;
        private final double volume,capacity,safe,rupture,resistance,gasK,liquidK,stiffness,maxSlope;
        private final Set<Fluid> allowed;
        private final List<Port> ports;
        private final Map<Fluid,PressureLaw> laws;
        public Definition(int index,double volume,double capacity,double safe,double rupture,double resistance,
                          double gasK,double liquidK,double stiffness,Set<Fluid> allowed,List<Port> ports){
            allowed=Set.copyOf(allowed);ports=List.copyOf(ports);
            if(index<0||allowed.isEmpty()||!positive(capacity)||!positive(safe)||!positive(rupture)||
                rupture<safe||!positive(resistance)||!positive(1/resistance))throw new IllegalArgumentException("chamber");
            Set<String> names=new HashSet<>();Map<Fluid,PressureLaw> cached=new HashMap<>();double slope=0;
            for(Fluid f:allowed){
                if(!names.add(f.name()))throw new IllegalArgumentException("duplicate fluid");
                PressureProperties defaults=PressureProperties.of(f);
                double k=f.gas()?gasK:liquidK;
                PressureLaw law=new PressureLaw(volume,k==0?defaults.coefficient():k,f.gas()?1:stiffness==0?defaults.stiffness():stiffness);
                cached.put(f,law);slope=Math.max(slope,law.slope());
                double p=law.pressure(capacity);
                if(!Double.isFinite(p)||p<=rupture)throw new IllegalArgumentException("unreachable rupture");
            }
            this.index=index;this.volume=volume;this.capacity=capacity;this.safe=safe;this.rupture=rupture;this.resistance=resistance;
            this.gasK=gasK;this.liquidK=liquidK;this.stiffness=stiffness;this.allowed=allowed;this.ports=ports;this.laws=Map.copyOf(cached);maxSlope=slope;
        }
        public int index(){return index;}
        public double volume(){return volume;}
        public double capacity(){return capacity;}
        public double safe(){return safe;}
        public double rupture(){return rupture;}
        public double resistance(){return resistance;}
        public double gasK(){return gasK;}
        public double liquidK(){return liquidK;}
        public double stiffness(){return stiffness;}
        public Set<Fluid> allowed(){return allowed;}
        public List<Port> ports(){return ports;}
        public PressureLaw law(Fluid f){
            if(f==null)throw new IllegalArgumentException("missing fluid");
            PressureLaw law=laws.get(f);
            if(law==null)throw new IllegalArgumentException("incompatible fluid");
            return law;
        }
        public double maxSlope(){return maxSlope;}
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
