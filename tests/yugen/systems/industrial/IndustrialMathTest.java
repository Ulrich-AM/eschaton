//--- STUFF ---
//verify fuel credit and integrated steam expenditure
//verify hold challenges and stale chamber reservations

package yugen.systems.industrial;

import org.junit.jupiter.api.Test;
import java.util.*;
import yugen.systems.pressure.*;
import static org.junit.jupiter.api.Assertions.*;

public class IndustrialMathTest{
    @Test void finiteEnergyReference(){
        var m=new SteamEnergyModel(10,.4,.8,3,1,4,.5);
        assertEquals(2,m.maximum(),1e-12);assertEquals(17.28,m.budget(),1e-10);
        double x=m.expenditure(9);
        assertEquals(.9861218113,x,1e-8);assertEquals(9,m.work(x),1e-10);
        assertEquals(m.maximum(),m.expenditure(m.budget()),1e-12);
        assertThrows(IllegalArgumentException.class,()->m.expenditure(m.budget()+1));
    }
    @Test void finiteBudgetBoundaries(){
        for(var m:List.of(new SteamEnergyModel(0,1,1,2,0,4,1),new SteamEnergyModel(10,1,0,2,0,4,1),
            new SteamEnergyModel(1,1,1,2,2,4,1),new SteamEnergyModel(10,1,1,2,0,4,0))){
            assertEquals(0,m.budget());assertEquals(0,m.expenditure(0));
            assertThrows(IllegalArgumentException.class,()->m.expenditure(1));
        }
        var m=new SteamEnergyModel(10,1,1,2,9,100,1);
        assertEquals(1,m.maximum());assertEquals(19,m.budget());
        assertThrows(IllegalArgumentException.class,()->m.expenditure(1e-30));
        assertThrows(IllegalArgumentException.class,()->new SteamEnergyModel(Double.NaN,1,1,2,0,4,1));
        assertEquals(.001,m.work(m.expenditure(.001)),1e-10);
    }
    @Test void fuelCreditAndBatchBoundaries(){
        var first=SteamRecipe.plan(0,2,10,.25,3,100,100);
        assertEquals(new SteamRecipe(1,7,.75,3),first);
        assertEquals(new SteamRecipe(0,2,1.25,5),SteamRecipe.plan(first.credit(),0,10,.25,5,100,100));
        assertEquals(new SteamRecipe(2,0,5.5,22),SteamRecipe.plan(2,2,10,.25,30,100,100));
        assertEquals(new SteamRecipe(0,2,0,0),SteamRecipe.plan(2,2,10,.25,30,100,0));
        assertEquals(4,SteamRecipe.plan(0,1,10,.25,30,1,100).steam());
        assertEquals(0,SteamRecipe.plan(0,0,10,.25,30,100,100).steam());
    }
    @Test void leaseChallengeLifecycle(){
        var l=new PumpLeases<Object,Object>();Object p=new Object(),b=new Object(),q=new Object(),replacement=new Object();
        long t=l.offer(p,b,.5);assertFalse(l.active(b));
        assertFalse(l.renew(p,replacement,t,1,.5));assertTrue(l.renew(p,b,t,1,.5));
        assertFalse(l.renew(p,b,t,1,.5));l.advance(.3,(a,c)->true);
        assertTrue(l.renew(p,b,t,2,.5));l.advance(.3,(a,c)->true);assertTrue(l.active(b));
        long second=l.offer(q,b,.5);assertTrue(l.renew(q,b,second,1,.5));l.release(p,t);
        assertTrue(l.active(b));assertFalse(l.renew(p,b,t,3,.5));l.advance(.6,(a,c)->true);
        assertFalse(l.active(b));assertFalse(l.renew(q,b,second,2,.5));
        long n=l.offer(p,b,.5);assertTrue(l.renew(p,b,n,1,.5));l.advance(.01,(a,c)->false);
        assertFalse(l.active(b));l.clear();assertFalse(l.renew(p,b,n,2,.5));
    }
    @Test void chamberVersionAndIdentity(){
        var f=new PressureChamber.Fluid("steam",true);
        var c=new PressureChamber(new PressureChamber.Definition(0,10,30,1,2,1,1,.5,8,Set.of(f),List.of()));
        c.restore(f,10);var plan=ChamberChange.plan(c,f,9);
        c.restore(f,10);assertFalse(plan.valid());assertThrows(IllegalStateException.class,plan::commit);
        var next=ChamberChange.plan(c,f,8);next.commit();assertEquals(8,c.quantity());assertFalse(next.valid());
    }
}
