//--- STUFF ---
//track one challenged hold session per operator
//validate monotonic heartbeat and expiration
//revoke sessions on release or invalid ownership

package yugen.systems.industrial;

import java.util.*;
import java.util.function.BiPredicate;

public final class PumpLeases<P,B>{
    private static final class Lease<B>{
        B target;long challenge,sequence;double expiry;boolean active;
        Lease(B target,long challenge,double expiry){this.target=target;this.challenge=challenge;this.expiry=expiry;}
    }
    private final Map<P,Lease<B>> leases=new IdentityHashMap<>();
    private long challenge;
    private double now;
    public long offer(P player,B target,double timeout){
        long id=++challenge;leases.put(player,new Lease<>(target,id,now+timeout));return id;
    }
    public boolean renew(P player,B target,long id,long sequence,double timeout){
        Lease<B> l=leases.get(player);
        if(l==null||l.target!=target||l.challenge!=id||l.expiry<=now||sequence<=l.sequence)return false;
        l.sequence=sequence;l.expiry=now+timeout;l.active=true;return true;
    }
    public void release(P player,long id){
        Lease<B> l=leases.get(player);if(l!=null&&l.challenge==id)leases.remove(player);
    }
    public void remove(P player){leases.remove(player);}
    public void removeTarget(B target){leases.values().removeIf(l->l.target==target);}
    public void clear(){leases.clear();now=0;}
    public void advance(double seconds,BiPredicate<P,B> valid){
        now+=seconds;leases.entrySet().removeIf(e->e.getValue().expiry<=now||!valid.test(e.getKey(),e.getValue().target));
    }
    public boolean active(B target){
        for(Lease<B> l:leases.values())if(l.target==target&&l.active&&l.expiry>now)return true;
        return false;
    }
}
