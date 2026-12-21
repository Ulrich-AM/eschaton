//--- STUFF ---
//parse and validate versioned asset fields and face mappings
//resolve optional geometry dimensions from uv edges before creating the definition

package yugen.graphics.parts3d;

import arc.files.Fi;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import java.util.ArrayList;
import static yugen.graphics.parts3d.Part3DDefinition.*;

public final class Part3DAssetLoader{
    private Part3DAssetLoader(){}
    public static Part3DDefinition load(Fi file){return parse(file.readString());}
    private static JsonValue require(JsonValue v,String key){
        JsonValue out=v.get(key);if(out==null)throw new IllegalArgumentException("missing "+key);return out;
    }
    private static double number(JsonValue v,String key){return numeric(require(v,key),key);}
    private static double numeric(JsonValue v,String field){
        if(!v.isNumber())throw new IllegalArgumentException(field+" must be numeric");return v.asDouble();
    }
    private static Vec vector(JsonValue v,String key){
        JsonValue a=require(v,key);if(!a.isArray()||a.size!=3)throw new IllegalArgumentException(key+" requires three values");
        return new Vec(numeric(a.get(0),key),numeric(a.get(1),key),numeric(a.get(2),key));
    }
    private static boolean bool(JsonValue v,String key){
        JsonValue a=require(v,key);if(!a.isBoolean())throw new IllegalArgumentException(key+" must be boolean");return a.asBoolean();
    }
    private static String string(JsonValue v,String key){
        JsonValue a=require(v,key);if(!a.isString())throw new IllegalArgumentException(key+" must be string");return a.asString();
    }
    private static int color(String text){
        if(!text.matches("[0-9a-fA-F]{6}([0-9a-fA-F]{2})?"))throw new IllegalArgumentException("invalid outline color");
        return (int)Long.parseLong(text.length()==6?text+"ff":text,16);
    }
    public static Part3DDefinition parse(String json){
        String id="<unknown>";
        try{
            JsonValue root=new JsonReader().parse(json);
            id=string(root,"id");
            if(number(root,"version")!=1)throw new IllegalArgumentException("unsupported version");
            String texture=string(root,"texture");identifier(texture,"texture");
            JsonValue g=require(root,"geometry"),t=require(root,"transform"),r=require(root,"render");
            if(!string(g,"type").equals("rectangularPrism"))throw new IllegalArgumentException("unsupported geometry type");
            JsonValue o=require(r,"outline"),s=require(r,"shading"),f=require(root,"faces");
            if(!f.isObject()||f.size!=6)throw new IllegalArgumentException("exactly six recognized faces required");
            var faces=new ArrayList<Face>(6);
            for(Side side:sides){
                JsonValue face=require(f,side.name()),uv=require(face,"uv");
                if(!uv.isArray()||uv.size!=4)throw new IllegalArgumentException(side+" requires four UV pairs");
                var points=new ArrayList<UV>(4);
                for(JsonValue point:uv){
                    if(!point.isArray()||point.size!=2)throw new IllegalArgumentException(side+" invalid UV pair");
                    points.add(new UV(numeric(point.get(0),side+" u"),numeric(point.get(1),side+" v")));
                }
                faces.add(new Face(face.has("texture")?string(face,"texture"):texture,points));
            }
            Vec dimensions=Part3DDimensions.resolve(faces,
                g.has("length")?number(g,"length"):null,
                g.has("width")?number(g,"width"):null,
                g.has("height")?number(g,"height"):null);
            return new Part3DDefinition(id,root.has("pixelsPerWorldUnit")?number(root,"pixelsPerWorldUnit"):4,
                dimensions,vector(t,"position"),
                vector(t,"rotation"),vector(t,"pivot"),vector(t,"scale"),bool(t,"inheritBuildingRotation"),
                number(r,"layerOffset"),number(r,"opacity"),new Outline(bool(o,"enabled"),color(string(o,"color")),number(o,"thickness")),
                new Shading(bool(s,"enabled"),number(s,"strength"),number(s,"falloff")),faces);
        }catch(RuntimeException ex){throw new IllegalArgumentException("parts3d "+id+": "+ex.getMessage(),ex);}
    }
}
