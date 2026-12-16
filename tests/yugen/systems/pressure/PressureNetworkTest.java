//--- STUFF ---
//verify pressure laws and exact topology
//verify conservative flows, fluid selection and stiffness limiting
//verify chamber isolation and rupture detection

package yugen.systems.pressure;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import yugen.systems.mechanical.MechanicalTopology.Key;
import yugen.systems.mechanical.MechanicalTopology.Port;
import yugen.systems.mechanical.MechanicalTopology.Direction;
import yugen.systems.pressure.PressureChamber.*;

public class PressureNetworkTest{
    private static final Fluid water=new Fluid("water",false),gas=new Fluid("gas",true);
    private static final Set<Fluid> fluids=Set.of(water,gas);
    private static List<Port> ports(){
        return List.of(new Port(0,0,0,Direction.both),new Port(0,0,1,Direction.both),
            new Port(0,0,2,Direction.both),new Port(0,0,3,Direction.both));
    }
    private PressureChamber chamber(int index,double volume,double resistance,List<Port> ports){
        return new PressureChamber(new Definition(index,volume,volume*10,1,8,resistance,1,.5,8,fluids,ports));
    }
    private PressureNetwork.Node node(int x,int y,PressureChamber c){
        return new PressureNetwork.Node(new Key(1,x,y,c.definition.index()),1,1,0,1,c);
    }
    private PressureNetwork network(PressureNetwork.Node... nodes){
        PressureNetwork n=new PressureNetwork();n.rebuild(List.of(nodes));return n;
    }
    private void step(PressureNetwork n,double h){assertTrue(n.step(h,16,()->true,()->{}));}
    @Test void pressureLaws(){
        PressureLaw gasLaw=new PressureLaw(10,2,1),liquid=new PressureLaw(10,.5,8);
        assertEquals(3,gasLaw.pressure(15));assertEquals(.5,liquid.pressure(10));
        assertEquals(2.5,liquid.pressure(15));assertEquals(15,liquid.quantity(2.5));
        assertEquals(.4,liquid.slope());assertThrows(IllegalArgumentException.class,()->new PressureLaw(0,1,1));
    }
    @Test void unequalVolumesAndConservation(){
        var a=chamber(0,1,1,ports());var b=chamber(0,3,1,ports());a.restore(gas,4);
        var n=network(node(0,0,a),node(1,0,b));
        for(int i=0;i<500;i++){step(n,.1);assertEquals(4,a.quantity()+b.quantity(),1e-10);}
        assertEquals(1,a.quantity(),1e-8);assertEquals(3,b.quantity(),1e-8);
    }
    @Test void cycleAndBranch(){
        var a=chamber(0,1,1,ports());var b=chamber(0,1,1,ports());var c=chamber(0,1,1,ports());var d=chamber(0,1,1,ports());var e=chamber(0,1,1,ports());
        a.restore(gas,4);var n=network(node(0,0,a),node(1,0,b),node(1,1,c),node(0,1,d),node(-1,0,e));
        assertEquals(5,n.edges().size());
        for(int i=0;i<500;i++){
            step(n,.1);assertEquals(4,List.of(a,b,c,d,e).stream().mapToDouble(PressureChamber::quantity).sum(),1e-10);
            for(var x:List.of(a,b,c,d,e))assertTrue(x.pressure()>=0&&x.pressure()<=4);
        }
        for(var x:List.of(a,b,c,d,e))assertEquals(.8,x.quantity(),1e-7);
    }
    @Test void incompatibleFluidsDeterministic(){
        var a=chamber(0,1,1,ports());var b=chamber(0,1,1,ports());var c=chamber(0,1,1,ports());
        a.restore(water,1);c.restore(gas,.5);var n=network(node(-1,0,a),node(0,0,b),node(1,0,c));
        step(n,.1);assertEquals(gas,b.fluid());assertEquals(1,a.quantity());assertEquals(.5,b.quantity()+c.quantity(),1e-12);
        double prior=b.quantity();step(n,.1);assertTrue(b.quantity()>prior);assertEquals(1,a.quantity());
    }
    @Test void stiffnessLimiterAndCapacity(){
        var a=chamber(0,1,.0001,ports());var b=chamber(0,1,.0001,ports());a.restore(water,4);
        var n=network(node(0,0,a),node(1,0,b));
        assertTrue(n.step(100,1,()->true,()->{}));assertTrue(n.limited());
        assertEquals(4,a.quantity()+b.quantity(),1e-10);
        assertTrue(a.pressure()<=12.5&&b.pressure()<=12.5);
        a.restore(water,10);b.restore(water,10);step(n,1);assertEquals(10,a.quantity());assertEquals(10,b.quantity());
    }
    @Test void directionalPortsAndIndependentChambers(){
        var a=chamber(0,1,1,List.of(new Port(0,0,0,Direction.output)));
        var b=chamber(0,1,1,List.of(new Port(0,0,2,Direction.input)));
        var c=chamber(1,1,1,List.of(new Port(0,0,1,Direction.both)));
        b.restore(gas,2);var n=network(node(0,0,a),node(1,0,b),node(1,0,c));
        assertEquals(1,n.edges().size());step(n,1);assertEquals(0,a.quantity());assertEquals(0,c.quantity());
        a.restore(gas,4);step(n,.1);assertTrue(b.quantity()>2);assertEquals(0,c.quantity());
        n.rebuild(List.of(node(0,0,a),new PressureNetwork.Node(new Key(1,1,0,0),1,1,0,2,b)));
        assertTrue(n.edges().isEmpty());
    }
    @Test void injectionDrainAndRupture(){
        var a=chamber(0,1,1,ports());
        assertEquals(1,a.inject(gas,10,1));assertEquals(0,a.inject(water,10,1));
        assertFalse(a.ruptured());a.restore(gas,8);assertTrue(a.ruptured());
        assertEquals(8,a.drain(10));assertNull(a.fluid());assertFalse(a.ruptured());
        assertThrows(IllegalArgumentException.class,()->a.restore(gas,Double.NaN));
        assertThrows(IllegalArgumentException.class,()->a.restore(null,1));
    }
    @Test void invalidatedTransactionDoesNotCommit(){
        var a=chamber(0,1,1,ports());var b=chamber(0,1,1,ports());a.restore(gas,2);
        var n=network(node(0,0,a),node(1,0,b));int[] calls={0};
        assertFalse(n.step(.01,1,()->++calls[0]<2,()->{}));assertEquals(2,a.quantity());assertEquals(0,b.quantity());
    }
    @Test void exactRotatedMultiblockContact(){
        var a=chamber(0,1,1,List.of(new Port(1,0,0,Direction.output)));
        var b=chamber(0,1,1,ports());var c=chamber(0,1,1,ports());
        var n=network(new PressureNetwork.Node(new Key(1,0,0,0),1,2,1,1,a),node(1,2,b),node(0,2,c));
        assertEquals(2,n.edges().size());assertTrue(n.edges().stream().anyMatch(e->e.a()==0&&e.b()==2));
    }
}
