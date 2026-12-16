package yugen.systems.pressure;

import yugen.systems.pressure.PressureChamber.Fluid;

//one prepared change owned by the authoritative transaction
public record ChamberChange(PressureChamber chamber,long version,Fluid before,double quantityBefore,Fluid after,double quantityAfter){
    public ChamberChange{
        if(chamber==null||!Double.isFinite(quantityBefore)||quantityBefore<0||!Double.isFinite(quantityAfter)||
            quantityAfter<0||quantityAfter>chamber.definition.capacity()||quantityAfter>0&&(after==null||!chamber.definition.allowed().contains(after))||
            before!=null&&quantityAfter>0&&!before.equals(after))throw new IllegalArgumentException("chamber change");
    }
    public static ChamberChange injection(PressureChamber c,Fluid f,double maximum,double target){
        if(f==null||!c.definition.allowed().contains(f)||c.fluid()!=null&&!c.fluid().equals(f)||
            !Double.isFinite(maximum)||maximum<0||!Double.isFinite(target)||target<0)return plan(c,c.fluid(),c.quantity());
        double limit=Math.min(c.definition.capacity(),c.definition.law(f).quantity(Math.min(target,c.definition.safe())));
        double q=Math.max(c.quantity(),Math.min(limit,c.quantity()+maximum));
        if(q-c.quantity()>maximum)q=Math.nextDown(q);
        return plan(c,f,Math.max(q,c.quantity()));
    }
    public static ChamberChange extraction(PressureChamber c,double maximum){
        if(!Double.isFinite(maximum)||maximum<0)throw new IllegalArgumentException("extraction");
        double q=Math.max(0,c.quantity()-maximum);
        if(c.quantity()-q>maximum)q=Math.nextUp(q);
        return plan(c,c.fluid(),Math.min(q,c.quantity()));
    }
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
