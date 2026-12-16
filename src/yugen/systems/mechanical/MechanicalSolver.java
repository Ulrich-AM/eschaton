//--- STUFF ---
//(function speed) find the highest feasible operating rpm
//aggregate demand once in reverse order
//propagate torque work and spatial stress in forward order
//collect rootmost physical failures and cancel affected components

package yugen.systems.mechanical;

import java.util.*;
import yugen.systems.mechanical.MechanicalTopology.*;

public final class MechanicalSolver{
    public static final double C=2*Math.PI/60;
    private MechanicalSolver(){}
    private static boolean fits(double a,double b,double n,Capability c){
        double torque=a+b*n;
        return Double.isFinite(torque)&&torque<=c.maxTorque()&&C*n*torque<=c.power();
    }
    public static double speed(double a,double b,Capability c){
        if(!Double.isFinite(a)||!Double.isFinite(b)||a<0||b<0||!c.available()||a>c.maxTorque()||
            a==c.maxTorque()&&b>0)return 0;
        if(fits(a,b,c.targetRPM(),c))return c.targetRPM();
        double lo=0,hi=c.targetRPM();
        for(int i=0;i<56;i++){
            double mid=lo+(hi-lo)*.5;
            if(fits(a,b,mid,c))lo=mid;else hi=mid;
        }
        return lo;
    }
    public record OwnerKey(long epoch,int x,int y,long incarnation) implements Comparable<OwnerKey>{
        public int compareTo(OwnerKey o){
            int c=Long.compare(epoch,o.epoch);if(c==0)c=Integer.compare(x,o.x);
            if(c==0)c=Integer.compare(y,o.y);return c==0?Long.compare(incarnation,o.incarnation):c;
        }
    }
    public static OwnerKey owner(Node n){return new OwnerKey(n.key.epoch(),n.key.x(),n.key.y(),n.incarnation);}
    public static void cancel(Component c,long epoch){
        for(Node n:c.forward())n.publish(new Result(Status.cancelled,0,0,0,0,0,0,0,0,0,0,false,epoch));
    }
    public static SortedSet<OwnerKey> solve(MechanicalTopology topology,double seconds,long epoch){
        if(!Double.isFinite(seconds)||seconds<=0)throw new IllegalArgumentException("step");
        SortedSet<OwnerKey> failures=new TreeSet<>();
        for(Component c:topology.components()){
            Node root=c.forward().get(0);Capability cap=root.capability;
            if(c.status()!=Status.preview||c.forward().size()==1){
                Status s=c.status()==Status.preview?Status.disconnected:c.status();
                for(Node n:c.forward())n.publish(new Result(s,0,0,0,0,0,0,0,0,0,0,false,epoch));
                continue;
            }
            for(Node n:c.reverse()){
                n.a=n.demand.a();n.b=n.demand.b();n.failed=false;
                for(Node child:n.children()){n.a+=child.a;n.b+=child.b;}
            }
            double rpm=speed(root.a,root.b,cap);
            Status status=!cap.available()?Status.inactive:rpm==0?Status.stalled:rpm<cap.targetRPM()?Status.loadLimited:Status.operating;
            for(Node n:c.forward()){
                double requested=n.a+n.b*rpm,tau=rpm>0?requested:0,power=C*rpm*tau;
                if(!Double.isFinite(n.torqueWeight)||!Double.isFinite(n.rpmWeight)||n.torqueWeight<0||n.rpmWeight<0){cancel(c,epoch);break;}
                double stress=n.parent()==null?0:n.parent().result().stress();
                if(rpm>0&&n.definition.role()==Role.transmission){
                    stress+=n.definition.stressCoefficient()*(n.torqueWeight*tau/n.definition.maxTorque()+n.rpmWeight*rpm/n.definition.maxRPM());
                    boolean overload=tau>n.definition.maxTorque()+Math.ulp(n.definition.maxTorque())*4||
                        rpm>n.definition.maxRPM()+Math.ulp(n.definition.maxRPM())*4||stress>=n.definition.maxStress()-Math.ulp(n.definition.maxStress())*8;
                    n.failed=n.parent()!=null&&n.parent().failed;
                    if(overload&&!n.failed){failures.add(owner(n));n.failed=true;}
                }
                boolean productive=n.definition.role()==Role.consumer&&n.demand.ready()&&rpm>0&&
                    rpm>=n.demand.minimumRPM()&&tau>=n.demand.minimumTorque();
                Status local=status;
                if(rpm>0&&n.definition.role()==Role.consumer)local=!n.demand.ready()?Status.idle:!productive?Status.belowMinimum:status;
                if(!Double.isFinite(requested)||!Double.isFinite(power)||!Double.isFinite(stress)||!Double.isFinite(power*seconds)){
                    cancel(c,epoch);break;
                }
                n.publish(new Result(local,rpm,root.key.x(),root.key.y(),cap.targetRPM(),cap.maxTorque(),requested,tau,power,power*seconds,stress,productive,epoch));
            }
        }
        for(Component c:topology.components()){
            for(Node n:c.forward())if(failures.contains(owner(n))){cancel(c,epoch);break;}
        }
        return failures;
    }
}
