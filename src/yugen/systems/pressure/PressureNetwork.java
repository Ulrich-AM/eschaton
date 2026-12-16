//--- STUFF ---
//cache exact contacts and deduplicate chamber pairs
//(function step) choose bounded stable substeps
//(function transfer) snapshot, select identities, allocate and validate simultaneous flow

package yugen.systems.pressure;

import java.util.*;
import yugen.systems.mechanical.MechanicalTopology;
import yugen.systems.mechanical.MechanicalTopology.*;
import yugen.systems.pressure.PressureChamber.Fluid;

public final class PressureNetwork{
    public record Node(Key key,long incarnation,int size,int rotation,int team,PressureChamber chamber){}
    public record Edge(int a,int b,boolean ab,boolean ba,double conductance){}
    private record Endpoint(int node,Port port){}
    private record Pair(int a,int b) implements Comparable<Pair>{
        public int compareTo(Pair p){int c=Integer.compare(a,p.a);return c==0?Integer.compare(b,p.b):c;}
    }
    private List<Node> nodes=List.of();
    private List<Edge> edges=List.of();
    private double lambda;
    private double[] incident,leakG,leakAmount;
    private final List<Leak> leaks=new ArrayList<>();
    public record Leak(Node node,Fluid fluid,double amount){}
    public List<Leak> leaks(){return List.copyOf(leaks);}
    private double[] q,p,out,in,delta,amount;
    private long[] version;
    private Fluid[] identity,choice;
    private int[] from,to;
    private boolean limited;
    private double roundoff;
    public List<Node> nodes(){return nodes;}
    public List<Edge> edges(){return edges;}
    public boolean limited(){return limited;}
    public double roundoff(){return roundoff;}
    public void rebuild(Collection<Node> input){
        var sorted=new ArrayList<>(input);sorted.sort(Comparator.comparing(Node::key));
        Map<Contact,Endpoint> contacts=new HashMap<>();
        Set<Key> keys=new HashSet<>();
        Set<PressureChamber> owned=Collections.newSetFromMap(new IdentityHashMap<>());
        for(int i=0;i<sorted.size();i++){
            Node n=sorted.get(i);
            if(!owned.add(n.chamber()))throw new IllegalArgumentException("duplicate chamber ownership");
            if(!keys.add(n.key()))throw new IllegalArgumentException("duplicate chamber key");
            for(Port port:n.chamber().definition.ports()){
                Contact c=MechanicalTopology.contact(n.key().x(),n.key().y(),n.size(),n.rotation(),port);
                if(contacts.putIfAbsent(c,new Endpoint(i,port))!=null)throw new IllegalArgumentException("duplicate fluid port");
            }
        }
        int[] dx={1,0,-1,0},dy={0,1,0,-1};
        Map<Pair,Edge> pairs=new TreeMap<>();
        for(var entry:contacts.entrySet()){
            Contact c=entry.getKey();Endpoint a=entry.getValue(),b=contacts.get(new Contact(c.x()+dx[c.face()],c.y()+dy[c.face()],(c.face()+2)%4));
            if(b==null||a.node()>=b.node())continue;
            Node na=sorted.get(a.node()),nb=sorted.get(b.node());
            if(na.team()!=nb.team()||na.key().epoch()!=nb.key().epoch()||
                na.key().x()==nb.key().x()&&na.key().y()==nb.key().y()||
                Collections.disjoint(na.chamber().definition.allowed(),nb.chamber().definition.allowed()))continue;
            boolean ab=a.port().direction()!=Direction.input&&b.port().direction()!=Direction.output;
            boolean ba=b.port().direction()!=Direction.input&&a.port().direction()!=Direction.output;
            if(!ab&&!ba)continue;
            double g=1/(na.chamber().definition.resistance()*.5+nb.chamber().definition.resistance()*.5);
            Pair key=new Pair(a.node(),b.node());Edge old=pairs.get(key);
            pairs.put(key,new Edge(key.a(),key.b(),ab||old!=null&&old.ab(),ba||old!=null&&old.ba(),g));
        }
        nodes=List.copyOf(sorted);edges=List.copyOf(pairs.values());
        int n=nodes.size(),e=edges.size();
        q=new double[n];p=new double[n];out=new double[n];in=new double[n];delta=new double[n];version=new long[n];
        identity=new Fluid[n];choice=new Fluid[n];amount=new double[e];from=new int[e];to=new int[e];
        for(Edge edge:edges){out[edge.a()]+=edge.conductance();out[edge.b()]+=edge.conductance();}
        incident=out.clone();leakG=new double[n];leakAmount=new double[n];leaks.clear();
        updateOutlets(node->0);
        if(!Double.isFinite(lambda))throw new IllegalArgumentException("pressure stiffness overflow");
    }
    public void updateOutlets(java.util.function.ToDoubleFunction<Node> conductance){
        lambda=0;
        for(int i=0;i<nodes.size();i++){
            double g=conductance.applyAsDouble(nodes.get(i));
            if(!Double.isFinite(g)||g<0)throw new IllegalArgumentException("outlet conductance");
            leakG[i]=g;
            lambda=Math.max(lambda,(incident[i]+g)*nodes.get(i).chamber().definition.maxSlope());
        }
        if(!Double.isFinite(lambda))throw new IllegalArgumentException("pressure stiffness overflow");
    }
    public double stableStep(double remaining,int budget){
        if(!Double.isFinite(remaining)||remaining<=0||budget<1)throw new IllegalArgumentException("step budget");
        int count=(int)Math.max(1,Math.min(budget,Math.ceil(remaining*lambda/.5)));
        return remaining/count;
    }
    public boolean step(double seconds,int maxSteps,java.util.function.BooleanSupplier live,Runnable afterTransfer){
        if(!Double.isFinite(seconds)||seconds<=0||maxSteps<1||maxSteps>16)throw new IllegalArgumentException("pressure step");
        int count=(int)Math.max(1,Math.min(maxSteps,Math.ceil(seconds*lambda/.5)));
        double h=seconds/count,scale=lambda==0?1:Math.min(1,.5/h/lambda);
        limited=scale<1;roundoff=0;leaks.clear();
        for(int i=0;i<count;i++){
            if(!live.getAsBoolean()||!transfer(h,scale,live))return false;
            afterTransfer.run();
        }
        return true;
    }
    private boolean transfer(double h,double scale,java.util.function.BooleanSupplier live){
        Arrays.fill(out,0);Arrays.fill(in,0);Arrays.fill(delta,0);Arrays.fill(amount,0);
        Arrays.fill(leakAmount,0);
        List<Map<Fluid,Double>> candidates=new ArrayList<>(nodes.size());
        for(int i=0;i<nodes.size();i++){
            PressureChamber c=nodes.get(i).chamber();q[i]=c.quantity();p[i]=c.pressure();
            identity[i]=choice[i]=c.fluid();version[i]=c.version();candidates.add(null);
            double x=h*scale*leakG[i]*p[i];if(!Double.isFinite(x))return false;
            leakAmount[i]=x;out[i]=x;
        }
        for(int k=0;k<edges.size();k++){
            Edge e=edges.get(k);int a=e.a(),b=e.b();
            if(p[a]<p[b]){if(!e.ba())continue;int t=a;a=b;b=t;}else if(!e.ab())continue;
            Fluid f=identity[a];PressureChamber dest=nodes.get(b).chamber();
            if(f==null||!dest.definition.allowed().contains(f)||identity[b]!=null&&!identity[b].equals(f))continue;
            double x=(h*scale*e.conductance())*(p[a]-p[b]);
            if(!Double.isFinite(x))return false;
            if(x<=0)continue;
            from[k]=a;to[k]=b;amount[k]=x;
            if(identity[b]==null){
                Map<Fluid,Double> map=candidates.get(b);
                if(map==null){map=new HashMap<>();candidates.set(b,map);}
                map.merge(f,x,Double::sum);
            }
        }
        for(int i=0;i<nodes.size();i++){
            var map=candidates.get(i);if(map==null)continue;
            double best=map.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
            if(!Double.isFinite(best))return false;
            choice[i]=map.entrySet().stream().filter(e->best-e.getValue()<=Math.ulp(best)*4)
                .map(Map.Entry::getKey).min(Comparator.comparing(Fluid::name)).orElseThrow();
        }
        for(int k=0;k<edges.size();k++){
            if(amount[k]==0)continue;
            int a=from[k],b=to[k];
            if(!identity[a].equals(choice[b])){amount[k]=0;continue;}
            out[a]+=amount[k];in[b]+=amount[k];
        }
        for(int k=0;k<edges.size();k++){
            double x=amount[k];if(x==0)continue;
            int a=from[k],b=to[k];
            if(!Double.isFinite(out[a])||!Double.isFinite(in[b]))return false;
            double f=x*Math.min(1,Math.min(q[a]/out[a],(nodes.get(b).chamber().definition.capacity()-q[b])/in[b]));
            delta[a]-=f;delta[b]+=f;
        }
        //allocate external discharge with the same outgoing bound as internal flow
        for(int i=0;i<nodes.size();i++)if(leakAmount[i]>0){
            double x=leakAmount[i]*Math.min(1,q[i]/out[i]);
            double prior=q[i]+delta[i],next=Math.max(0,prior-x);
            if(prior-next>x)next=Math.nextUp(next);
            leakAmount[i]=Math.max(0,prior-next);delta[i]=next-q[i];
        }
        //validate representable changes by fluid before mutating any chamber
        Map<Fluid,Double> balance=new HashMap<>(),tolerance=new HashMap<>();
        for(int i=0;i<nodes.size();i++){
            PressureChamber c=nodes.get(i).chamber();
            if(c.version()!=version[i])return false;
            double next=q[i]+delta[i];
            if(!Double.isFinite(next)||next<0||next>c.definition.capacity()||next>0&&choice[i]==null)return false;
            if(choice[i]!=null){
                balance.merge(choice[i],next-q[i]+leakAmount[i],Double::sum);
                tolerance.merge(choice[i],Math.ulp(Math.max(q[i],next))*8,Double::sum);
            }
        }
        for(var e:balance.entrySet())if(Math.abs(e.getValue())>tolerance.get(e.getKey()))return false;
        if(!live.getAsBoolean())return false;
        for(int i=0;i<nodes.size();i++)if(q[i]+delta[i]!=q[i])nodes.get(i).chamber().restore(choice[i],q[i]+delta[i]);
        for(int i=0;i<nodes.size();i++)if(leakAmount[i]>0)leaks.add(new Leak(nodes.get(i),identity[i],leakAmount[i]));
        for(double error:balance.values())roundoff+=Math.abs(error);
        return true;
    }
}
