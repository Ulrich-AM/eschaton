//--- STUFF ---
//define immutable prism geometry and face mapping
//validate authored defaults and texture coordinates

package yugen.graphics.parts3d;

import java.util.List;

public final class Part3DDefinition{
    public record Vec(double x,double y,double z){
        public Vec{finite(x,"x");finite(y,"y");finite(z,"z");}
    }
    public record UV(double u,double v){
        public UV{nonnegative(u,"u");nonnegative(v,"v");}
    }
    public record Face(String texture,List<UV> uv){
        public Face{
            identifier(texture,"texture");
            uv=List.copyOf(uv);
            if(uv.size()!=4)throw new IllegalArgumentException("face requires four UV pairs");
        }
    }
    public record Outline(boolean enabled,int rgba,double thickness){
        public Outline{nonnegative(thickness,"outline thickness");}
    }
    public record Shading(boolean enabled,double strength,double falloff){
        public Shading{unit(strength,"shading strength");positive(falloff,"shading falloff");}
    }
    public enum Side{
        positiveX(1,2,6,5,1,0,0), negativeX(0,4,7,3,-1,0,0),
        positiveY(3,7,6,2,0,1,0), negativeY(0,1,5,4,0,-1,0),
        positiveZ(4,5,6,7,0,0,1), negativeZ(0,3,2,1,0,0,-1);
        private final int[] indices;
        public final Vec normal;
        Side(int a,int b,int c,int d,int x,int y,int z){
            indices=new int[]{a,b,c,d};normal=new Vec(x,y,z);
        }
        public int vertex(int index){return indices[index];}
    }
    static final Side[] sides=Side.values();
    public final String id;
    public final double pixelsPerWorldUnit;
    public final Vec dimensions,position,rotation,pivot,scale;
    public final boolean inheritBuildingRotation;
    public final double layerOffset,opacity;
    public final Outline outline;
    public final Shading shading;
    private final List<Vec> vertices;
    private final List<Face> faces;

    public Part3DDefinition(String id,double pixelsPerWorldUnit,Vec dimensions,Vec position,Vec rotation,Vec pivot,Vec scale,
                            boolean inheritBuildingRotation,double layerOffset,double opacity,Outline outline,Shading shading,List<Face> faces){
        identifier(id,"id");positive(pixelsPerWorldUnit,"pixelsPerWorldUnit");
        positiveVector(dimensions,"geometry dimensions");positiveVector(scale,"scale");
        finite(layerOffset,"layerOffset");unit(opacity,"opacity");
        this.id=id;this.pixelsPerWorldUnit=pixelsPerWorldUnit;this.dimensions=dimensions;
        this.position=position;this.rotation=rotation;this.pivot=pivot;this.scale=scale;
        this.inheritBuildingRotation=inheritBuildingRotation;this.layerOffset=layerOffset;this.opacity=opacity;
        this.outline=outline;this.shading=shading;
        this.faces=List.copyOf(faces);
        if(this.faces.size()!=6)throw new IllegalArgumentException(id+": exactly six faces required");
        double x=dimensions.x/2,y=dimensions.y/2,z=dimensions.z/2;
        vertices=List.of(new Vec(-x,-y,-z),new Vec(x,-y,-z),new Vec(x,y,-z),new Vec(-x,y,-z),
            new Vec(-x,-y,z),new Vec(x,-y,z),new Vec(x,y,z),new Vec(-x,y,z));
    }
    public Vec vertex(int index){return vertices.get(index);}
    public Face face(Side side){return faces.get(side.ordinal());}
    static void finite(double n,String field){if(!Double.isFinite(n))throw new IllegalArgumentException(field+" must be finite");}
    static void positive(double n,String field){finite(n,field);if(n<=0)throw new IllegalArgumentException(field+" must be positive");}
    static void nonnegative(double n,String field){finite(n,field);if(n<0)throw new IllegalArgumentException(field+" must be nonnegative");}
    static void unit(double n,String field){nonnegative(n,field);if(n>1)throw new IllegalArgumentException(field+" must be <= 1");}
    static void identifier(String s,String field){if(s==null||!s.matches("[A-Za-z0-9][A-Za-z0-9_.-]*"))throw new IllegalArgumentException("invalid "+field);}
    static void positiveVector(Vec v,String field){positive(v.x,field+" x");positive(v.y,field+" y");positive(v.z,field+" z");}
}
