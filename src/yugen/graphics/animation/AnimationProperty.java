//--- STUFF ---
//register built in and explicitly approved scalar visual channels
//freeze the registry before any assembly or pose is created
//validate channel ranges and define additive composition behavior

package yugen.graphics.animation;

import java.util.LinkedHashMap;
import java.util.Map;

public final class AnimationProperty{
    public enum Domain{free,nonnegative,unit,discrete}
    public enum Additive{offset,ratio,none}
    private static final Map<String,AnimationProperty> registry=new LinkedHashMap<>();
    private static boolean frozen;
    public static final AnimationProperty
        x=register("x",0f,Domain.free,Additive.offset),
        y=register("y",0f,Domain.free,Additive.offset),
        rotation=register("rotation",0f,Domain.free,Additive.offset),
        scaleX=register("scaleX",1f,Domain.nonnegative,Additive.ratio),
        scaleY=register("scaleY",1f,Domain.nonnegative,Additive.ratio),
        opacity=register("opacity",1f,Domain.unit,Additive.offset),
        visibility=register("visibility",1f,Domain.discrete,Additive.none),
        tintR=register("tintR",1f,Domain.unit,Additive.offset),
        tintG=register("tintG",1f,Domain.unit,Additive.offset),
        tintB=register("tintB",1f,Domain.unit,Additive.offset),
        textureBlend=register("textureBlend",0f,Domain.unit,Additive.offset),
        z=register("z",0f,Domain.free,Additive.offset),
        rotationX=register("rotationX",0f,Domain.free,Additive.offset),
        rotationY=register("rotationY",0f,Domain.free,Additive.offset),
        scaleZ=register("scaleZ",1f,Domain.nonnegative,Additive.ratio),
        layerOffset=register("layerOffset",0f,Domain.free,Additive.offset);

    private final String name;
    private final int ordinal;
    public final float defaultValue;
    public final Domain domain;
    public final Additive additive;

    private AnimationProperty(String name,float defaultValue,Domain domain,Additive additive,int ordinal){
        this.name=name;this.defaultValue=defaultValue;this.domain=domain;this.additive=additive;this.ordinal=ordinal;
        validate(defaultValue);
    }

    public static synchronized AnimationProperty register(String name,float defaultValue,Domain domain,Additive additive){
        if(frozen)throw new IllegalStateException("animation properties are frozen");
        if(name==null||!name.matches("[A-Za-z][A-Za-z0-9_-]*")||domain==null||additive==null
            ||registry.containsKey(name)||registry.size()>=64||(domain==Domain.discrete&&additive!=Additive.none)){
            throw new IllegalArgumentException("invalid or duplicate animation property "+name);
        }
        AnimationProperty p=new AnimationProperty(name,defaultValue,domain,additive,registry.size());
        registry.put(name,p);
        return p;
    }

    static synchronized AnimationProperty[] freeze(){
        frozen=true;
        return values();
    }
    public static synchronized AnimationProperty[] values(){return registry.values().toArray(new AnimationProperty[0]);}
    public static synchronized AnimationProperty parse(String name){
        AnimationProperty p=registry.get("rotationZ".equals(name)?"rotation":name);
        if(p==null)throw new IllegalArgumentException("unknown animation property: "+name);
        return p;
    }

    public boolean spatial(){return this==z||this==rotationX||this==rotationY||this==scaleZ||this==layerOffset;}
    public boolean angular(){return this==rotation||this==rotationX||this==rotationY;}
    public int ordinal(){return ordinal;}
    public String name(){return name;}
    public boolean discrete(){return domain==Domain.discrete;}
    public boolean unitRange(){return domain==Domain.unit||domain==Domain.discrete;}
    @Override public String toString(){return name;}

    public void validate(float value){
        if(!Float.isFinite(value)||(domain==Domain.nonnegative&&value<0f)
            ||(unitRange()&&(value<0f||value>1f))||(discrete()&&value!=0f&&value!=1f)){
            throw new IllegalArgumentException(name+": invalid property value "+value);
        }
    }

    public float bounded(float value){
        if(!Float.isFinite(value))throw new IllegalArgumentException(name+": nonfinite property");
        if(discrete())return value>=0.5f?1f:0f;
        if(unitRange())return Math.max(0f,Math.min(1f,value));
        if(domain==Domain.nonnegative)return Math.max(0f,value);
        return value;
    }
}
