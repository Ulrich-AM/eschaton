//--- STUFF ---
//resolve omitted dimensions from the four matching edges on each geometric axis
//reject ambiguous uv geometry and incompatible measurements without averaging

package yugen.graphics.parts3d;

import java.util.List;
import static yugen.graphics.parts3d.Part3DDefinition.*;

final class Part3DDimensions{
    private static final double absoluteTolerance=1e-6,relativeTolerance=1e-6;
    private static final String[] names={"length","width","height"};

    //vertex bit patterns follow the permanent version one prism convention
    private static final int[] corners={0,1,3,2,4,5,7,6};

    private Part3DDimensions(){}

    static Vec resolve(List<Face> faces,Double length,Double width,Double height){
        Double[] manual={length,width,height};
        double[] resolved=new double[3];
        for(int axis=0;axis<3;axis++){
            if(manual[axis]!=null){
                positive(manual[axis],names[axis]);
                resolved[axis]=manual[axis];
            }else{
                resolved[axis]=infer(faces,axis);
            }
        }
        return new Vec(resolved[0],resolved[1],resolved[2]);
    }

    private static double infer(List<Face> faces,int axis){
        double result=Double.NaN;
        String reference=null;
        for(Side side:sides){
            if(side.normal.x()!=0&&axis==0||side.normal.y()!=0&&axis==1||side.normal.z()!=0&&axis==2)continue;
            var points=faces.get(side.ordinal()).uv();
            int edge=-1;
            for(int i=0;i<4;i++){
                int changed=corners[side.vertex(i)]^corners[side.vertex((i+1)%4)];
                if(changed==(1<<axis)){edge=i;break;}
            }
            if(edge<0)throw new IllegalStateException("invalid prism face winding");
            UV a=points.get(edge),b=points.get((edge+1)%4),c=points.get((edge+2)%4),d=points.get((edge+3)%4);
            double ux=b.u()-a.u(),uy=b.v()-a.v(),vx=c.u()-d.u(),vy=c.v()-d.v();
            double first=Math.hypot(ux,uy),second=Math.hypot(vx,vy);
            double wx=d.u()-a.u(),wy=d.v()-a.v(),tx=c.u()-b.u(),ty=c.v()-b.v();
            double adjacent=Math.hypot(wx,wy),otherAdjacent=Math.hypot(tx,ty);
            String field=names[axis]+" on "+side.name();
            //a reliable dimension needs two matching directed edges and perpendicular adjacent edges
            if(!validLength(first)||!validLength(second)||!validLength(adjacent)||!validLength(otherAdjacent)
                ||!close(first,second)||Math.hypot(ux-vx,uy-vy)>tolerance(first,second)
                ||!perpendicular(ux,uy,first,wx,wy,adjacent)
                ||!perpendicular(ux,uy,first,tx,ty,otherAdjacent)){
                throw new IllegalArgumentException("cannot infer "+field+": ambiguous or nonrectangular UV edges; supply explicit "+names[axis]);
            }
            if(Double.isNaN(result)){result=first;reference=side.name();}
            else if(!close(result,first)||!close(result,second)){
                throw new IllegalArgumentException("conflicting UV "+names[axis]+": "+reference+" measures "+result+
                    " px but "+side.name()+" measures "+first+" and "+second+" px; supply explicit "+names[axis]);
            }
        }
        positive(result,names[axis]);
        return result;
    }
    private static boolean validLength(double value){return Double.isFinite(value)&&value>0;}
    private static double tolerance(double a,double b){return Math.max(absoluteTolerance,relativeTolerance*Math.max(a,b));}
    private static boolean close(double a,double b){return Math.abs(a-b)<=tolerance(a,b);}
    private static boolean perpendicular(double ax,double ay,double al,double bx,double by,double bl){
        return Math.abs((ax/al)*(bx/bl)+(ay/al)*(by/bl))<=relativeTolerance;
    }
}
