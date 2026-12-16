package yugen.systems.pressure;

import yugen.systems.pressure.PressureChamber.Fluid;

//one prepared change owned by the authoritative transaction
public record ChamberChange(PressureChamber chamber,long version,Fluid before,double quantityBefore,Fluid after,double quantityAfter){
    public static ChamberChange plan(PressureChamber c,Fluid f,double q){
        if(!Double.isFinite(q)||q<0||q>c.definition.capacity()||
            q>0&&(f==null||!c.definition.allowed().contains(f))||
            c.fluid()!=null&&q>0&&!c.fluid().equals(f))throw new IllegalArgumentException("chamber change");
        return new ChamberChange(c,c.version(),c.fluid(),c.quantity(),q==0?null:f,q);
    }
    public double difference(){return quantityAfter-quantityBefore;}
    public boolean valid(){
        return chamber.version()==version&&chamber.fluid()==before&&chamber.quantity()==quantityBefore&&!chamber.ruptured();
    }
    public void commit(){
        if(!valid())throw new IllegalStateException("stale chamber change");
        if(difference()!=0)chamber.restore(after,quantityAfter);
    }
}
