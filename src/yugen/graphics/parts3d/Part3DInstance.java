package yugen.graphics.parts3d;

import static yugen.graphics.parts3d.Part3DDefinition.*;

public final class Part3DInstance{
    public final Part3DDefinition definition;
    private Vec position,rotation,pivot,scale;
    private boolean inherit,visible=true;
    private double layer,opacity;
    private Outline outline;
    private Shading shading;
    public Part3DInstance(Part3DDefinition d){
        definition=d;position=d.position;rotation=d.rotation;pivot=d.pivot;scale=d.scale;
        inherit=d.inheritBuildingRotation;layer=d.layerOffset;opacity=d.opacity;outline=d.outline;shading=d.shading;
    }
    public Vec position(){return position;}
    public Vec rotation(){return rotation;}
    public Vec pivot(){return pivot;}
    public Vec scale(){return scale;}
    public boolean inheritBuildingRotation(){return inherit;}
    public boolean visible(){return visible;}
    public double layerOffset(){return layer;}
    public double opacity(){return opacity;}
    public Outline outline(){return outline;}
    public Shading shading(){return shading;}
    public void setPosition(double x,double y,double z){position=new Vec(x,y,z);}
    public void setRotation(double x,double y,double z){rotation=new Vec(x,y,z);}
    public void setRotationX(double x){setRotation(x,rotation.y(),rotation.z());}
    public void setRotationY(double y){setRotation(rotation.x(),y,rotation.z());}
    public void setRotationZ(double z){setRotation(rotation.x(),rotation.y(),z);}
    public void setPivot(double x,double y,double z){pivot=new Vec(x,y,z);}
    public void setScale(double x,double y,double z){Vec v=new Vec(x,y,z);positiveVector(v,"scale");scale=v;}
    public void setInheritBuildingRotation(boolean value){inherit=value;}
    public void setVisible(boolean value){visible=value;}
    public void setLayerOffset(double value){finite(value,"layer");layer=value;}
    public void setOpacity(double value){unit(value,"opacity");opacity=value;}
    public void setOutline(Outline value){outline=java.util.Objects.requireNonNull(value);}
    public void setShading(Shading value){shading=java.util.Objects.requireNonNull(value);}
    public void setOutlineEnabled(boolean value){setOutline(new Outline(value,outline.rgba(),outline.thickness()));}
    public void setShadingEnabled(boolean value){setShading(new Shading(value,shading.strength(),shading.falloff()));}
}
