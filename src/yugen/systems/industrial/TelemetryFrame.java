//--- STUFF ---
//encode bounded read only industrial samples
//reject malformed fields and stale request identities

package yugen.systems.industrial;

import java.util.*;

public record TelemetryFrame(long world,long sequence,int position,int block,int team,int rotation,long serverWorld,int owner,List<Double> values){
    public static final int fields=12;
    public TelemetryFrame{
        values=List.copyOf(values);
        if(world<0||sequence<=0||block<0||team<0||team>255||rotation<0||rotation>3||serverWorld<0||owner<0||values.size()!=fields)
            throw new IllegalArgumentException("telemetry identity");
        for(double v:values)if(!Double.isFinite(v)||v<0||v>1e12)throw new IllegalArgumentException("telemetry value");
    }
    public String encode(){
        StringBuilder b=new StringBuilder().append(world).append(',').append(sequence).append(',').append(position).append(',').append(block).append(',').append(team).append(',').append(rotation).append(',').append(serverWorld).append(',').append(owner);
        for(double v:values)b.append(',').append(v);
        return b.toString();
    }
    public static TelemetryFrame decode(String s){
        if(s==null||s.length()>512)throw new IllegalArgumentException("telemetry length");
        String[] a=s.split(",",-1);
        if(a.length!=8+fields)throw new IllegalArgumentException("telemetry fields");
        List<Double> values=new ArrayList<>(fields);
        for(int i=8;i<a.length;i++)values.add(Double.parseDouble(a[i]));
        return new TelemetryFrame(Long.parseLong(a[0]),Long.parseLong(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3]),Integer.parseInt(a[4]),Integer.parseInt(a[5]),Long.parseLong(a[6]),Integer.parseInt(a[7]),values);
    }
    public boolean matches(long world,long seq,int pos,int block,int team,int rotation){
        return this.world==world&&sequence==seq&&position==pos&&this.block==block&&this.team==team&&this.rotation==rotation;
    }
}
