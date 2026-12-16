//--- STUFF ---
//define immutable ports and channel specifications
//rotate exact footprint contacts
//(class Node) store resolved logical channel state
//(function rebuild) discover and validate directed trees
//(function preview) publish unloaded transmission results

package yugen.systems.mechanical;

import java.util.*;

public final class MechanicalTopology{
    public enum Role{source,transmission,consumer}
    public enum Direction{input,output,both;
        boolean in(){return this!=output;}
        boolean out(){return this!=input;}
    }
    public enum Status{pending,unpowered,disconnected,cycle,multipleSources,orientation,invalidPort,inactive,preview,stale,stalled,operating,loadLimited,belowMinimum,idle,cancelled}
    public record Port(int x,int y,int face,Direction direction){
        public Port{
            if(face<0 || face>3 || direction==null)throw new IllegalArgumentException("port");
        }
    }
    public record Definition(int index,Role role,List<Port> ports,int maxInputs,int maxOutputs,
                             double maxTorque,double maxRPM,double maxStress,double stressCoefficient){
        public Definition{
            ports=List.copyOf(ports);
            if(index<0 || role==null || maxInputs<0 || maxOutputs<0 || maxInputs>1 ||
                !positive(maxTorque) || !positive(maxRPM) || !positive(maxStress) ||
                !Double.isFinite(stressCoefficient) || stressCoefficient<0)throw new IllegalArgumentException("channel");
            if(role==Role.source && maxInputs!=0 || role==Role.consumer && maxOutputs!=0)throw new IllegalArgumentException("role");
            Set<Contact> contacts=new HashSet<>();
            int inputs=0,outputs=0;
            for(Port p:ports){
                if(!contacts.add(new Contact(p.x,p.y,p.face)))throw new IllegalArgumentException("duplicate port");
                if(p.direction.in())inputs++;
                if(p.direction.out())outputs++;
                if(role==Role.source&&p.direction.in()||role==Role.consumer&&p.direction.out())throw new IllegalArgumentException("port role");
            }
            if(maxInputs>inputs||maxOutputs>outputs||role!=Role.source&&maxInputs!=1||
                role!=Role.consumer&&maxOutputs<1)throw new IllegalArgumentException("port limits");
        }
    }
    public record Capability(double targetRPM,double maxTorque,double power,boolean active){
        public Capability{
            if(!finite(targetRPM)||!finite(maxTorque)||!finite(power))throw new IllegalArgumentException("capability");
        }
        public boolean available(){return active&&targetRPM>0&&maxTorque>0&&power>0;}
    }
    public record Demand(boolean ready,double a,double b,double minimumRPM,double minimumTorque){
        public Demand{
            if(!finite(a)||!finite(b)||!finite(minimumRPM)||!finite(minimumTorque))throw new IllegalArgumentException("demand");
        }
    }
    public record Result(Status status,double rpm,int sourceX,int sourceY,double targetRPM,double availableTorque,
                         double requestedTorque,double torque,double power,double work,double stress,boolean productive,long epoch){
        public Result(Status status,double rpm,int sourceX,int sourceY){
            this(status,rpm,sourceX,sourceY,0,0,0,0,0,0,0,false,0);
        }
        public boolean valid(){return status==Status.operating||status==Status.loadLimited||status==Status.belowMinimum||status==Status.idle||status==Status.stalled||status==Status.inactive;}
    }
    public static void validateDefinitions(int size,List<Definition> definitions){
        Set<Integer> indices=new HashSet<>();Set<Contact> contacts=new HashSet<>();
        for(Definition d:definitions){
            if(!indices.add(d.index))throw new IllegalArgumentException("duplicate channel index");
            for(Port p:d.ports)if(!contacts.add(contact(0,0,size,0,p)))throw new IllegalArgumentException("duplicate owner contact");
        }
    }
    public record Contact(int x,int y,int face){}
    public record Key(long epoch,int x,int y,int index) implements Comparable<Key>{
        public int compareTo(Key o){
            int c=Long.compare(epoch,o.epoch);if(c==0)c=Integer.compare(x,o.x);
            if(c==0)c=Integer.compare(y,o.y);return c==0?Integer.compare(index,o.index):c;
        }
    }
    private static boolean finite(double x){return Double.isFinite(x)&&x>=0;}
    private static boolean positive(double x){return finite(x)&&x>0;}
    private static final int[] dx={1,0,-1,0},dy={0,1,0,-1};
    public static Contact contact(int x,int y,int size,int rotation,Port p){
        if(size<1)throw new IllegalArgumentException("size");
        int lo=-(size-1)/2,hi=size/2;
        if(p.x<lo||p.x>hi||p.y<lo||p.y>hi||
            (p.face==0&&p.x!=hi)||(p.face==1&&p.y!=hi)||(p.face==2&&p.x!=lo)||(p.face==3&&p.y!=lo))
            throw new IllegalArgumentException("port not on edge");
        int r=Math.floorMod(rotation,4),center=lo+hi;
        int a=2*p.x-center,b=2*p.y-center;
        for(int i=0;i<r;i++){int t=a;a=-b;b=t;}
        return new Contact(x+(a+center)/2,y+(b+center)/2,(p.face+r)%4);
    }
    public static final class Node{
        public final Key key;
        public final long incarnation;
        public final int size,rotation,team;
        public final Definition definition;
        public Capability capability=new Capability(0,0,0,false);
        private final List<Edge> edges=new ArrayList<>();
        private final List<Node> children=new ArrayList<>();
        private Node parent,source;
        private Status topology=Status.pending;
        public Demand demand=new Demand(false,0,0,0,0);
        public double torqueWeight=.7,rpmWeight=.3;
        double a,b;
        boolean failed;
        void publish(Result value){result=value;}
        private Result result=new Result(Status.pending,0,0,0);
        public Node(Key key,long incarnation,int size,int rotation,int team,Definition definition){
            this.key=key;this.incarnation=incarnation;this.size=size;this.rotation=rotation;this.team=team;this.definition=definition;
        }
        public Node parent(){return parent;}
        private final List<Node> childView=Collections.unmodifiableList(children);
        public List<Node> children(){return childView;}
        public Node source(){return source;}
        public Result result(){return result;}
        public void invalidate(){result=new Result(Status.pending,0,0,0);}
    }
    private record Endpoint(Node node,Port port){}
    private record Edge(Node a,Node b,boolean ab,boolean ba){
        Node other(Node n){return n==a?b:a;}
        boolean allows(Node n){return n==a?ab:ba;}
    }
    public record Component(List<Node> forward,List<Node> reverse,Status status){
        public Component{forward=List.copyOf(forward);reverse=List.copyOf(reverse);}
    }
    private List<Component> components=List.of();
    public List<Component> components(){return components;}
    public void rebuild(Collection<Node> input){
        List<Node> nodes=new ArrayList<>(input);nodes.sort(Comparator.comparing(n->n.key));
        Map<Contact,Endpoint> ports=new HashMap<>();
        Set<Node> invalid=new HashSet<>();
        Set<Key> keys=new HashSet<>();
        for(Node n:nodes){
            n.edges.clear();n.children.clear();n.parent=null;n.source=null;n.invalidate();
            if(!keys.add(n.key))throw new IllegalArgumentException("duplicate channel key");
            for(Port p:n.definition.ports){
                Contact c=contact(n.key.x,n.key.y,n.size,n.rotation,p);
                Endpoint old=ports.putIfAbsent(c,new Endpoint(n,p));
                if(old!=null){invalid.add(n);invalid.add(old.node);}
            }
        }
        for(Node n:nodes){
            Set<Node> neighbors=new HashSet<>();
            for(Port p:n.definition.ports){
                Contact c=contact(n.key.x,n.key.y,n.size,n.rotation,p);
                Endpoint b=ports.get(new Contact(c.x+dx[c.face],c.y+dy[c.face],(c.face+2)%4));
                if(b==null||b.node.team!=n.team||b.node.key.epoch!=n.key.epoch)continue;
                boolean ab=p.direction.out()&&b.port.direction.in(),ba=b.port.direction.out()&&p.direction.in();
                if(!ab&&!ba)continue;
                if(b.node==n || (n.key.x==b.node.key.x&&n.key.y==b.node.key.y)){invalid.add(n);invalid.add(b.node);continue;}
                if(!neighbors.add(b.node)){invalid.add(n);invalid.add(b.node);continue;}
                if(n.key.compareTo(b.node.key)<0){
                    Edge e=new Edge(n,b.node,ab,ba);n.edges.add(e);b.node.edges.add(e);
                }
            }
        }
        for(Node n:nodes)n.edges.sort(Comparator.comparing(e->e.other(n).key));
        Set<Node> seen=new HashSet<>();List<Component> built=new ArrayList<>();
        for(Node start:nodes){
            if(!seen.add(start))continue;
            List<Node> weak=new ArrayList<>();weak.add(start);int edgeCount=0,sources=0;Node root=null;boolean bad=false;
            for(int i=0;i<weak.size();i++){
                Node n=weak.get(i);edgeCount+=n.edges.size();bad|=invalid.contains(n);
                if(n.definition.role==Role.source){sources++;root=n;}
                for(Edge e:n.edges)if(seen.add(e.other(n)))weak.add(e.other(n));
            }
            Status status=bad?Status.invalidPort:edgeCount/2!=weak.size()-1?Status.cycle:
                sources>1?Status.multipleSources:sources==0?Status.unpowered:Status.preview;
            List<Node> order=new ArrayList<>();
            if(status==Status.preview){
                order.add(root);
                for(int i=0;i<order.size();i++){
                    Node n=order.get(i);n.source=root;
                    for(Edge e:n.edges){
                        Node child=e.other(n);if(child==n.parent)continue;
                        if(!e.allows(n)||child.definition.maxInputs<1){status=Status.orientation;break;}
                        child.parent=n;n.children.add(child);order.add(child);
                    }
                    if(n.children.size()>n.definition.maxOutputs)status=Status.orientation;
                    if(status!=Status.preview)break;
                }
                if(order.size()!=weak.size())status=Status.orientation;
            }
            if(status!=Status.preview){
                order=weak;
                for(Node n:weak){n.parent=null;n.source=null;n.children.clear();}
            }
            for(Node n:weak)n.topology=status;
            List<Node> reverse=new ArrayList<>(order);Collections.reverse(reverse);
            built.add(new Component(order,reverse,status));
        }
        components=List.copyOf(built);preview();
    }
    public void preview(){
        for(Component c:components){
            Node root=c.forward.get(0);
            Status status=c.status;
            if(status==Status.preview){
                if(c.forward.size()==1)status=Status.disconnected;
                else if(!root.capability.available())status=Status.inactive;
            }
            double rpm=status==Status.preview?root.capability.targetRPM:0;
            for(Node n:c.forward)n.result=new Result(status,rpm,root.definition.role==Role.source?root.key.x:0,root.definition.role==Role.source?root.key.y:0);
        }
    }
}
