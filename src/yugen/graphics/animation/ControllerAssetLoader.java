//--- STUFF ---
//load controller json and resolve registered gameplay parameters
//compile layer masks clips and procedural definitions into indexed bindings
//validate controller states and cross references before runtime creation

package yugen.graphics.animation;

import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

public final class ControllerAssetLoader{
    private ControllerAssetLoader(){}

    public static AnimationController.Definition load(String filename,AnimationAssembly assembly,AnimationParameters.Definition parameters){
        return parse(AnimationAssetLoader.readModAsset(filename),filename,assembly,parameters,AnimationAssetLoader::readModAsset);
    }

    private static JsonValue array(JsonValue parent,String name,boolean required,int limit){
        JsonValue value=parent.get(name);
        if(value==null&&!required)return new JsonValue(JsonValue.ValueType.array);
        if(value==null||!value.isArray()||value.size>limit)throw new IllegalArgumentException("invalid array "+name);
        return value;
    }

    private static String string(JsonValue parent,String name){
        JsonValue v=parent.get(name);
        if(v==null||!v.isString()||v.asString().trim().isEmpty())throw new IllegalArgumentException("missing string "+name);
        return v.asString();
    }

    private static float number(JsonValue raw,String field,float fallback){
        JsonValue v=raw.get(field);
        if(v==null)return fallback;
        if(!v.isNumber()||!Float.isFinite(v.asFloat()))throw new IllegalArgumentException("invalid number "+field);
        return v.asFloat();
    }

    private static ParameterMapping mapping(JsonValue raw,AnimationParameters.Definition parameters){
        if(raw==null)return null;
        if(!raw.isObject())throw new IllegalArgumentException("parameter mapping must be an object");
        return new ParameterMapping(parameters.index(string(raw,"parameter")),
            number(raw,"inMin",0f),number(raw,"inMax",1f),number(raw,"outMin",0f),number(raw,"outMax",1f),
            raw.getBoolean("clamp",true),raw.getBoolean("invert",false),number(raw,"multiplier",1f),number(raw,"offset",0f),
            AnimationAssetLoader.curve(raw.get("easing"),AnimationClip.Interpolation.linear));
    }

    public static AnimationController.Definition parse(String text,String filename,AnimationAssembly assembly,
                           AnimationParameters.Definition parameters,Function<String,String> readClip){
        try{
            JsonValue root=new JsonReader().parse(text);
            if(!root.isObject()||(root.getInt("schemaVersion",-1)!=2&&root.getInt("schemaVersion",-1)!=3)||!"controller".equals(root.getString("type",""))){
                throw new IllegalArgumentException("expected schemaVersion 2 controller");
            }
            String id=string(root,"id");
            if(!assembly.id.equals(string(root,"assembly")))throw new IllegalArgumentException("incompatible assembly");
            Map<String,AnimationClip> clips=new HashMap<>();
            for(JsonValue item:array(root,"clips",false,128)){
                if(!item.isString())throw new IllegalArgumentException("clip filename must be a string");
                String path=item.asString();
                if(!path.matches("[A-Za-z0-9_-]+[.]clip[.]json"))throw new IllegalArgumentException("invalid clip filename "+path);
                AnimationClip clip=AnimationAssetLoader.parseClip(readClip.apply(path),path,assembly);
                if(clips.putIfAbsent(clip.id,clip)!=null)throw new IllegalArgumentException("duplicate clip "+clip.id);
            }

            ArrayList<AnimationLayer.Definition> layers=new ArrayList<>();
            for(JsonValue raw:array(root,"layers",true,64)){
                String layerId=string(raw,"id");
                try{
                    boolean[] parts=new boolean[assembly.size()];
                    boolean[] properties=new boolean[AnimationPose.stride];
                    if(!raw.has("parts"))Arrays.fill(parts,true);
                    else for(JsonValue part:array(raw,"parts",false,128))parts[assembly.index(part.asString())]=true;
                    if(!raw.has("properties"))Arrays.fill(properties,true);
                    else for(JsonValue property:array(raw,"properties",false,64))properties[AnimationProperty.parse(property.asString()).ordinal()]=true;
                    boolean[] mask=new boolean[assembly.size()*AnimationPose.stride];
                    for(int p=0;p<parts.length;p++)for(int k=0;k<properties.length;k++)mask[p*properties.length+k]=parts[p]&&properties[k];

                    ArrayList<AnimationClip> layerClips=new ArrayList<>();
                    for(JsonValue name:array(raw,"clips",false,128)){
                        AnimationClip clip=clips.get(name.asString());
                        if(clip==null)throw new IllegalArgumentException("unknown clip "+name.asString());
                        layerClips.add(clip);
                    }

                    ArrayList<ProceduralMotion.Definition> sources=new ArrayList<>();
                    for(JsonValue s:array(raw,"sources",false,128)){
                        sources.add(new ProceduralMotion.Definition(assembly.index(string(s,"part")),
                            AnimationProperty.parse(string(s,"property")),ProceduralMotion.Kind.valueOf(string(s,"kind")),
                            mapping(s.get("mapping"),parameters),number(s,"amplitude",1f),number(s,"frequency",1f),
                            number(s,"phase",0f),number(s,"offset",0f),number(s,"speed",0f),
                            number(s,"acceleration",0f),number(s,"deceleration",0f),number(s,"smoothing",0f),number(s,"weight",1f)));
                    }
                    layers.add(new AnimationLayer.Definition(assembly,layerId,raw.getInt("priority",0),
                        AnimationLayer.Blend.valueOf(raw.getString("blend","override")),number(raw,"weight",1f),
                        raw.getBoolean("enabled",true),mask,layerClips.toArray(new AnimationClip[0]),raw.getString("initial",null),
                        mapping(raw.get("progress"),parameters),sources.toArray(new ProceduralMotion.Definition[0]),
                        AnimationLayer.TransitionEvents.valueOf(raw.getString("transitionEvents","deliver"))));
                }catch(RuntimeException e){throw new IllegalArgumentException("layer "+layerId+": "+e.getMessage(),e);}
            }
            ArrayList<AnimationController.State> states=new ArrayList<>();
            for(JsonValue raw:array(root,"states",false,128)){
                states.add(new AnimationController.State(string(raw,"id"),string(raw,"layer"),string(raw,"clip"),
                    number(raw,"transitionTicks",0f),AnimationAssetLoader.curve(raw.get("easing"),AnimationClip.Interpolation.linear)));
            }
            return new AnimationController.Definition(id,assembly,parameters,layers.toArray(new AnimationLayer.Definition[0]),
                states.toArray(new AnimationController.State[0]),root.getString("initialState",null));
        }catch(RuntimeException e){throw new IllegalArgumentException(filename+": "+e.getMessage(),e);}
    }
}
