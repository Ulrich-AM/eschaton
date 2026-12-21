//--- STUFF ---
//transform shared vertices once and calculate camera-facing normals
//derive a convex hull and exterior bevel ring in projected space
//convert authored uv boundaries and compute face brightness

package yugen.graphics.parts3d;

import static yugen.graphics.parts3d.Part3DDefinition.*;

public final class Part3DMath{
    public static final double FACE_EPS=1e-7;
    private final double[] x=new double[8],y=new double[8],z=new double[8],facing=new double[6];
    private final int[] sorted=new int[8],hull=new int[16];
    private final double[] nx=new double[8],ny=new double[8];
    private int hullSize;
    public double x(int i){return x[i];}
    public double y(int i){return y[i];}
    public double z(int i){return z[i];}
    public double facing(Side side){return facing[side.ordinal()];}
    public boolean visible(Side side){return facing(side)>FACE_EPS;}
    public int hullSize(){return hullSize;}
    public int hullVertex(int i){return hull[i];}
    public double edgeNormalX(int i){return nx[i];}
    public double edgeNormalY(int i){return ny[i];}

    public void transform(Part3DInstance p,double worldX,double worldY,double parentDegrees){
        Vec r=p.rotation(),s=p.scale(),q=p.pivot(),t=p.position();
        double a=Math.toRadians(r.x()%360),b=Math.toRadians(r.y()%360);
        double c=Math.toRadians((r.z()+(p.inheritBuildingRotation()?parentDegrees:0))%360);
        double pa=Math.toRadians(p.inheritBuildingRotation()?parentDegrees%360:0);
        double cx=Math.cos(a),sx=Math.sin(a),cy=Math.cos(b),sy=Math.sin(b),cz=Math.cos(c),sz=Math.sin(c);
        double m00=cz*cy,m01=cz*sy*sx-sz*cx,m02=cz*sy*cx+sz*sx;
        double m10=sz*cy,m11=sz*sy*sx+cz*cx,m12=sz*sy*cx-cz*sx;
        double m20=-sy,m21=cy*sx,m22=cy*cx;
        double cp=Math.cos(pa),sp=Math.sin(pa),unit=1/p.definition.pixelsPerWorldUnit;
        double ox=worldX+(cp*(q.x()+t.x())-sp*(q.y()+t.y()))*unit;
        double oy=worldY+(sp*(q.x()+t.x())+cp*(q.y()+t.y()))*unit;
        double oz=(q.z()+t.z())*unit;
        for(int i=0;i<8;i++){
            Vec v=p.definition.vertex(i);
            double vx=(v.x()-q.x())*s.x()*unit,vy=(v.y()-q.y())*s.y()*unit,vz=(v.z()-q.z())*s.z()*unit;
            x[i]=ox+m00*vx+m01*vy+m02*vz;
            y[i]=oy+m10*vx+m11*vy+m12*vz;
            z[i]=oz+m20*vx+m21*vy+m22*vz;
        }
        facing[0]=m20;facing[1]=-m20;facing[2]=m21;facing[3]=-m21;facing[4]=m22;facing[5]=-m22;
        hullSize=0;
    }

    private double cross(int a,int b,int c){return (x[b]-x[a])*(y[c]-y[a])-(y[b]-y[a])*(x[c]-x[a]);}
    private boolean after(int a,int b){return x[a]>x[b]||(x[a]==x[b]&&y[a]>y[b]);}
    public int buildHull(){
        double minX=x[0],maxX=x[0],minY=y[0],maxY=y[0];
        for(int i=0;i<8;i++){
            minX=Math.min(minX,x[i]);maxX=Math.max(maxX,x[i]);minY=Math.min(minY,y[i]);maxY=Math.max(maxY,y[i]);
            int j=i;while(j>0&&after(sorted[j-1],i)){sorted[j]=sorted[j-1];j--;}sorted[j]=i;
        }
        double extent=Math.max(maxX-minX,maxY-minY),eps=extent*1e-10,areaEps=extent*eps;
        int unique=0;
        for(int i=0;i<8;i++){
            int v=sorted[i];boolean duplicate=false;
            for(int j=0;j<unique;j++)if(Math.abs(x[v]-x[sorted[j]])<=eps&&Math.abs(y[v]-y[sorted[j]])<=eps){duplicate=true;break;}
            if(!duplicate)sorted[unique++]=v;
        }
        int n=0;
        for(int i=0;i<unique;i++){
            int v=sorted[i];while(n>=2&&cross(hull[n-2],hull[n-1],v)<=areaEps)n--;
            hull[n++]=v;
        }
        int lower=n;
        for(int i=unique-2;i>=0;i--){
            int v=sorted[i];while(n>lower&&cross(hull[n-2],hull[n-1],v)<=areaEps)n--;
            hull[n++]=v;
        }
        hullSize=n>1?n-1:n;
        if(hullSize<3)return hullSize=0;
        for(int i=0;i<hullSize;i++){
            int a=hull[i],b=hull[(i+1)%hullSize];
            double dx=x[b]-x[a],dy=y[b]-y[a],len=Math.hypot(dx,dy);
            nx[i]=dy/len;ny[i]=-dx/len;
        }
        return hullSize;
    }
    public static double brightness(double dot,Shading shading){
        return shading.enabled()?1-shading.strength()*Math.pow(1-Math.max(0,Math.min(1,dot)),shading.falloff()):1;
    }
    public static float atlasCoordinate(double pixel,int size,float start,float end){
        if(size<=0||!Double.isFinite(pixel)||pixel<0||pixel>size)throw new IllegalArgumentException("UV outside source image: "+pixel+" / "+size);
        return (float)(start+(pixel/size)*(end-start));
    }
}
