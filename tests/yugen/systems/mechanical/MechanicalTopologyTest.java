//--- STUFF ---
//construct isolated logical channel fixtures
//verify direction branching crossing and invalid components
//verify multiblock contacts and deterministic large graphs

package yugen.systems.mechanical;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import yugen.systems.mechanical.MechanicalTopology.*;

public class MechanicalTopologyTest{
    private Port p(int face,Direction d){return new Port(0,0,face,d);}
    private Definition def(int index,Role role,int in,int out,Port... ports){
        return new Definition(index,role,List.of(ports),in,out,100,600,100,1);
    }
    private Node node(int x,int y,int rot,int team,Definition d){
        return new Node(new Key(1,x,y,d.index()),1,1,rot,team,d);
    }
    private Node source(int x,int y,int rot,int rpm){
        Node n=node(x,y,rot,1,def(0,Role.source,0,1,p(0,Direction.output)));
        n.capability=new Capability(rpm,100,1000,true);return n;
    }
    private Node shaft(int x,int y,int rot){return node(x,y,rot,1,def(0,Role.transmission,1,1,p(2,Direction.input),p(1,Direction.input),p(3,Direction.input),p(0,Direction.output)));}
    private Node split(int x,int y,int rot){return node(x,y,rot,1,def(0,Role.transmission,1,3,p(2,Direction.input),p(0,Direction.output),p(1,Direction.output),p(3,Direction.output)));}
    private Node axis(int x,int y,int i){return node(x,y,0,1,def(i,Role.transmission,1,1,p(i,Direction.both),p(i+2,Direction.both)));}
    private Node consumer(int x,int y,int rot){return node(x,y,rot,1,def(0,Role.consumer,1,0,p(2,Direction.input)));}
    private MechanicalTopology graph(Node... nodes){MechanicalTopology t=new MechanicalTopology();t.rebuild(List.of(nodes));return t;}
    @Test void cardinalStraightAndReversal(){
        int[] dx={1,0,-1,0},dy={0,1,0,-1};
        for(int r=0;r<4;r++){
            Node s=source(0,0,r,120),a=shaft(dx[r],dy[r],r),b=shaft(2*dx[r],2*dy[r],r);
            graph(b,a,s);assertSame(s,a.parent());assertSame(a,b.parent());assertEquals(120,b.result().rpm());assertEquals(0,b.result().torque());assertFalse(b.result().productive());
            Node reversed=shaft(dx[r],dy[r],(r+2)%4);graph(s,reversed);assertEquals(Status.disconnected,s.result().status());assertEquals(Status.unpowered,reversed.result().status());
        }
    }
    @Test void cornersAndSecondUpstream(){
        for(int r=0;r<4;r++){
            int[] dx={1,0,-1,0},dy={0,1,0,-1};
            for(int side:new int[]{1,3}){
                int face=(r+side)%4;
                Node s=source(dx[face],dy[face],(face+2)%4,120),a=shaft(0,0,r),b=consumer(dx[r],dy[r],r);
                graph(b,a,s);assertSame(s,a.parent());assertSame(a,b.parent());
                Node second=source(-dx[r],-dy[r],r,120);
                graph(second,b,a,s);assertEquals(Status.multipleSources,a.result().status());
            }
        }
    }
    @Test void sourceCapabilitiesDoNotRebuild(){
        Node s=source(0,0,0,120),a=shaft(1,0,0);MechanicalTopology t=graph(s,a);
        s.capability=new Capability(100,100,1000,false);t.preview();assertEquals(Status.inactive,a.result().status());assertEquals(0,a.result().rpm());
        s.capability=new Capability(100,100,0,true);t.preview();assertEquals(0,a.result().rpm());
        s.capability=new Capability(300,100,1000,true);t.preview();assertEquals(300,a.result().rpm());assertSame(s,a.parent());
        graph(s);assertEquals(Status.disconnected,s.result().status());
    }
    @Test void branchCountsAndCorner(){
        Node s=source(0,0,0,120),a=split(1,0,0),b=consumer(2,0,0),c=consumer(1,1,1),d=consumer(1,-1,3);
        graph(s,a,c);assertEquals(List.of(c),a.children());
        graph(s,a,b,c);assertEquals(2,a.children().size());
        graph(s,a,b,c,d);assertEquals(3,a.children().size());for(Node n:List.of(b,c,d))assertEquals(120,n.result().rpm());
        Node second=split(2,0,0),end=consumer(3,0,0);graph(s,a,second,end);assertSame(second,end.parent());
    }
    @Test void crossingDirectionsAndIndependentSources(){
        for(int r=0;r<4;r++){
            int[] dx={1,0,-1,0},dy={0,1,0,-1};
            Node s=source(-dx[r],-dy[r],r,120),a=axis(0,0,r%2),end=consumer(dx[r],dy[r],r);
            graph(s,a,end);assertSame(s,a.parent());assertSame(a,end.parent());
        }
        Node h=axis(0,0,0),v=axis(0,0,1),s=source(-1,0,0,120),t=source(0,-1,1,240),e=consumer(1,0,0),n=consumer(0,1,1);
        MechanicalTopology g=graph(h,v,s,t,e,n);assertEquals(120,h.result().rpm());assertEquals(240,v.result().rpm());
        t.capability=new Capability(240,100,0,true);g.preview();assertEquals(0,v.result().rpm());assertEquals(120,h.result().rpm());
        graph(h,v,s,e);assertEquals(Status.unpowered,v.result().status());assertEquals(120,h.result().rpm());
        Node conflict=source(1,0,2,999);graph(h,v,s,conflict,t,n);assertEquals(Status.multipleSources,h.result().status());assertEquals(Status.inactive,v.result().status());
        graph(s,t,e,n);assertEquals(0,e.result().rpm());assertEquals(0,n.result().rpm());
        Node replacement=axis(0,0,0);graph(s,replacement,e);assertSame(replacement,e.parent());assertNotSame(h,e.parent());
    }
    @Test void cyclesAndTeamIsolation(){
        Node a=split(0,0,3),b=split(1,0,0),c=split(1,1,1),d=split(0,1,2);
        graph(a,b,c,d);assertEquals(Status.cycle,a.result().status());
        Node s=source(0,-1,1,120); //incompatible fixed output contact does not create a new edge
        graph(s,a,b,c,d);assertEquals(Status.cycle,a.result().status());
        Node enemy=node(1,0,0,2,def(0,Role.consumer,1,0,p(2,Direction.input)));Node src=source(0,0,0,120);
        graph(src,enemy);assertEquals(Status.unpowered,enemy.result().status());
    }
    @Test void geometryEverySlot(){
        for(int size=1;size<=3;size++){
            int lo=-(size-1)/2,hi=size/2;
            for(int face=0;face<4;face++)for(int slot=lo;slot<=hi;slot++){
                Port p=new Port(face==0?hi:face==2?lo:slot,face==1?hi:face==3?lo:slot,face,Direction.both);
                Contact original=MechanicalTopology.contact(20,30,size,0,p);
                for(int r=0;r<4;r++){
                    Contact c=MechanicalTopology.contact(20,30,size,r,p);
                    assertEquals((face+r)%4,c.face());
                    assertTrue(c.x()>=20+lo&&c.x()<=20+hi&&c.y()>=30+lo&&c.y()<=30+hi);
                    assertEquals(c.face()==0?20+hi:c.face()==2?20+lo:c.x(),c.x());
                    assertEquals(c.face()==1?30+hi:c.face()==3?30+lo:c.y(),c.y());
                }
                assertEquals(original,MechanicalTopology.contact(20,30,size,4,p));
            }
        }
        assertEquals(new Contact(1,1,1),MechanicalTopology.contact(0,0,2,1,new Port(1,0,0,Direction.output)));
    }
    @Test void exactMultiblockContacts(){
        Definition s=def(0,Role.source,0,1,new Port(1,0,0,Direction.output));
        Node source=new Node(new Key(1,0,0,0),1,2,0,1,s);source.capability=new Capability(120,10,100,true);
        Node aligned=shaft(2,0,0),misaligned=shaft(2,1,0);
        graph(source,aligned,misaligned);assertEquals(120,aligned.result().rpm());assertEquals(0,misaligned.result().rpm());
    }
    @Test void deterministicAndLargeGraphs(){
        for(int count:new int[]{256,1024,4096}){
            List<Node> nodes=new ArrayList<>();nodes.add(source(0,0,0,120));
            for(int i=1;i<count;i++)nodes.add(shaft(i,0,0));
            MechanicalTopology t=new MechanicalTopology();long start=System.nanoTime();t.rebuild(nodes);
            List<Key> order=t.components().get(0).forward().stream().map(n->n.key).toList();
            Collections.shuffle(nodes,new Random(42));t.rebuild(nodes);
            assertEquals(order,t.components().get(0).forward().stream().map(n->n.key).toList());
            assertEquals(count,t.components().get(0).reverse().size());assertEquals(120,t.components().get(0).forward().get(count-1).result().rpm());
            for(int i=0;i<20;i++)t.preview();
            System.out.println("mechanical "+count+" channels two rebuilds and 20 previews ms="+(System.nanoTime()-start)/1e6);
            t.rebuild(List.of());assertTrue(t.components().isEmpty());
        }
    }
}
