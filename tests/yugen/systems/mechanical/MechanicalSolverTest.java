//--- STUFF ---
//verify operating point against the phase 0 reference
//verify branch conservation and independent failure cancellation

package yugen.systems.mechanical;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import yugen.systems.mechanical.MechanicalTopology.*;

public class MechanicalSolverTest{
    private Capability cap(double n,double t,double p){return new Capability(n,t,p,true);}
    @Test void operatingPoint(){
        assertEquals(140.30497899038338,MechanicalSolver.speed(8,.04,cap(300,40,200)),1e-10);
        assertEquals(50,MechanicalSolver.speed(8,.04,cap(300,10,10000)),1e-10);
        assertEquals(300,MechanicalSolver.speed(0,0,cap(300,40,200)));
        assertEquals(0,MechanicalSolver.speed(0,0,cap(300,40,0)));
        assertEquals(0,MechanicalSolver.speed(8,.04,cap(300,8,1000)));
        assertEquals(0,MechanicalSolver.speed(9,0,cap(300,8,1000)));
        assertEquals(0,MechanicalSolver.speed(0,0,cap(0,40,200)));
        assertEquals(0,MechanicalSolver.speed(0,0,cap(300,0,200)));
        assertEquals(0,MechanicalSolver.speed(Double.NaN,0,cap(300,40,200)));
        assertThrows(IllegalArgumentException.class,()->cap(300,40,Double.NaN));
    }
    private Port port(int face,Direction d){return new Port(0,0,face,d);}
    private Node node(int x,int y,int index,int rot,Role role,double rating,Port... ports){
        return new Node(new Key(1,x,y,index),1,1,rot,1,new Definition(index,role,List.of(ports),role==Role.source?0:1,role==Role.consumer?0:role==Role.source?1:ports.length-1,rating,600,100,1));
    }
    private Node source(int x,int y,int rot){
        Node n=node(x,y,0,rot,Role.source,100,port(0,Direction.output));n.capability=cap(120,100,1000);return n;
    }
    private Node load(int x,int y,int rot,double a){
        Node n=node(x,y,0,rot,Role.consumer,100,port(2,Direction.input));n.demand=new Demand(true,a,0,0,0);return n;
    }
    private Node shaft(int x,int y,double rating){return node(x,y,0,0,Role.transmission,rating,port(2,Direction.input),port(0,Direction.output));}
    @Test void branchesAndChangingDemand(){
        Node s=source(0,0,0),split=node(1,0,0,0,Role.transmission,100,port(2,Direction.input),port(0,Direction.output),port(1,Direction.output),port(3,Direction.output));
        Node a=load(2,0,0,10),b=load(1,1,1,20),c=load(1,-1,3,30);
        MechanicalTopology t=new MechanicalTopology();t.rebuild(List.of(s,split,a,b,c));
        assertTrue(MechanicalSolver.solve(t,1,1).isEmpty());
        assertEquals(60,s.result().torque(),1e-10);
        assertEquals(s.result().power(),a.result().power()+b.result().power()+c.result().power(),1e-9);
        assertEquals(10,a.result().torque());assertEquals(20,b.result().torque());assertEquals(30,c.result().torque());
        c.demand=new Demand(false,0,0,0,0);MechanicalSolver.solve(t,1,2);
        assertEquals(30,s.result().torque());assertFalse(c.result().productive());
        assertSame(split,c.parent());
    }
    @Test void failureCancelsBothAxesButNotIndependentNetwork(){
        Node s=source(-1,0,0),v=source(0,-1,1),h=node(0,0,0,0,Role.transmission,5,port(0,Direction.both),port(2,Direction.both)),
            j=node(0,0,1,0,Role.transmission,100,port(1,Direction.both),port(3,Direction.both));
        Node a=load(1,0,0,10),b=load(0,1,1,20),other=source(10,0,0),end=load(11,0,0,8);
        MechanicalTopology t=new MechanicalTopology();t.rebuild(List.of(s,v,h,j,a,b,other,end));
        var failed=MechanicalSolver.solve(t,1,1);
        assertEquals(Set.of(MechanicalSolver.owner(h)),failed);
        for(Node n:List.of(s,v,h,j,a,b)){assertEquals(Status.cancelled,n.result().status());assertEquals(0,n.result().work());}
        assertTrue(end.result().productive());assertEquals(8,end.result().torque());
    }
    @Test void firstFailureAndUnloadedStress(){
        Node s=source(0,0,0),a=shaft(1,0,5),b=shaft(2,0,5),c=load(3,0,0,10);
        MechanicalTopology t=new MechanicalTopology();t.rebuild(List.of(s,a,b,c));
        assertEquals(Set.of(MechanicalSolver.owner(a)),MechanicalSolver.solve(t,1,1));
        c.demand=new Demand(false,0,0,0,0);assertTrue(MechanicalSolver.solve(t,1,2).isEmpty());
        assertEquals(.06,a.result().stress(),1e-9);assertEquals(.12,b.result().stress(),1e-9);
    }
}
