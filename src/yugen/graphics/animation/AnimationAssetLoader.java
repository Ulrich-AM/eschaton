//--- STUFF ---
//read packaged json assets without depending on graphics
//(function parseAssembly) validate ids parents transforms and sprite references
//(function parseClip) validate tracks keyframes duration and interpolation
//report the source filename and invalid field when loading fails

package yugen.graphics.animation;

import arc.files.Fi;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import mindustry.Vars;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class AnimationAssetLoader{
    public static final int schemaVersion = 1;

    private AnimationAssetLoader(){}

    public static String readModAsset(String filename){
        var mod = Vars.mods.getMod("yugen");
        if(mod == null) throw new IllegalStateException("yugen mod is not registered");
        Fi file = mod.root.child("animations").child(filename);
        if(!file.exists()) throw new IllegalArgumentException("missing animation asset animations/" + filename);
        return file.readString("UTF-8");
    }

    public static AnimationAssembly loadAssembly(String filename){
        return parseAssembly(readModAsset(filename), filename);
    }

    public static AnimationClip loadClip(String filename, AnimationAssembly assembly){
        return parseClip(readModAsset(filename), filename, assembly);
    }

    private static JsonValue json(String source, String filename){
        try{
            JsonValue result = new JsonReader().parse(source);
            if(result == null || !result.isObject()) throw new IllegalArgumentException("root must be an object");
            if(result.getInt("schemaVersion", -1) != 1 && result.getInt("schemaVersion", -1) != 2){
                throw new IllegalArgumentException("unsupported schemaVersion " + result.getInt("schemaVersion", -1));
            }
            return result;
        }catch(RuntimeException error){
            throw new IllegalArgumentException(filename + ": " + error.getMessage(), error);
        }
    }

    private static JsonValue array(JsonValue parent, String field, String context){
        JsonValue value = parent.get(field);
        if(value == null || !value.isArray()) throw new IllegalArgumentException(context + ": expected array " + field);
        return value;
    }

    private static String requiredString(JsonValue parent, String field, String context){
        JsonValue value = parent.get(field);
        if(value == null || !value.isString() || value.asString().trim().isEmpty()){
            throw new IllegalArgumentException(context + ": missing string " + field);
        }
        return value.asString();
    }

    public static AnimationAssembly parseAssembly(String text, String filename){
        try{
            JsonValue root = json(text, filename);
            if(!"assembly".equals(requiredString(root, "type", filename))){
                throw new IllegalArgumentException("expected assembly asset");
            }
            String id = requiredString(root, "id", filename);
            JsonValue parts = array(root, "parts", id);
            if(parts.size == 0 || parts.size > 128) throw new IllegalArgumentException(id + ": invalid part count");

            Map<String, Integer> ids = new HashMap<>();
            ArrayList<JsonValue> raws = new ArrayList<>();
            for(JsonValue raw : parts){
                if(!raw.isObject()) throw new IllegalArgumentException(id + ": part must be an object");
                String name = requiredString(raw, "id", id);
                if(ids.putIfAbsent(name, raws.size()) != null){
                    throw new IllegalArgumentException(id + ": duplicate part id " + name);
                }
                raws.add(raw);
            }

            AnimationAssembly.Part[] parsed = new AnimationAssembly.Part[raws.size()];
            for(int i = 0; i < raws.size(); i++){
                JsonValue raw = raws.get(i);
                String name = requiredString(raw, "id", id);
                String parent = raw.getString("parent", "");
                Integer parentIndex = parent.trim().isEmpty() ? -1 : ids.get(parent);
                if(parentIndex == null){
                    throw new IllegalArgumentException(name + ": unknown parent " + parent);
                }
                String type = raw.getString("kind", "sprite");
                if(!type.equals("sprite")){
                    throw new IllegalArgumentException(name + ": unsupported part kind " + type);
                }
                float[] rest=null;
                String textureTarget=null;
                if(raw.has("properties")||raw.has("textureTarget")){
                    if(root.getInt("schemaVersion")!=2)throw new IllegalArgumentException(name+": appearance fields require schemaVersion 2");
                    AnimationProperty[] properties=AnimationProperty.freeze();
                    rest=new float[properties.length];
                    for(AnimationProperty p:properties)rest[p.ordinal()]=p.defaultValue;
                    if(raw.has("properties")){
                        JsonValue fields=raw.require("properties");
                        if(!fields.isObject())throw new IllegalArgumentException(name+": properties must be an object");
                        for(JsonValue value:fields){
                            AnimationProperty p=AnimationProperty.parse(value.name);
                            if(p.ordinal()<6||!value.isNumber())throw new IllegalArgumentException(name+": invalid extra rest property "+value.name);
                            rest[p.ordinal()]=value.asFloat();
                        }
                    }
                    textureTarget=raw.getString("textureTarget",null);
                }
                parsed[i] = new AnimationAssembly.Part(
                    name,
                    requiredString(raw, "sprite", name),
                    parentIndex,
                    raw.getInt("drawOrder", 0),
                    raw.getFloat("x", 0f),
                    raw.getFloat("y", 0f),
                    raw.getFloat("pivotX", 0f),
                    raw.getFloat("pivotY", 0f),
                    raw.getFloat("rotation", 0f),
                    raw.getFloat("scaleX", 1f),
                    raw.getFloat("scaleY", 1f),
                    raw.getFloat("opacity", 1f),
                    raw.require("width").asFloat(),
                    raw.require("height").asFloat(),
                    raw.getBoolean("mirrorX", false),textureTarget,rest
                );
            }
            return new AnimationAssembly(id, parsed);
        }catch(RuntimeException error){
            throw new IllegalArgumentException(filename + ": " + error.getMessage(), error);
        }
    }

    static AnimationCurve curve(JsonValue value,AnimationClip.Interpolation fallback){
        if(value==null) return new AnimationCurve(fallback);
        if(value.isString()){
            AnimationClip.Interpolation mode=AnimationClip.Interpolation.valueOf(value.asString());
            if(mode==AnimationClip.Interpolation.bezier)throw new IllegalArgumentException("bezier requires control points");
            return new AnimationCurve(mode);
        }
        if(!value.isObject() || !"bezier".equals(value.getString("mode",""))) throw new IllegalArgumentException("invalid curve");
        JsonValue points=value.require("points");
        if(!points.isArray() || points.size!=4) throw new IllegalArgumentException("bezier requires four control coordinates");
        for(JsonValue p:points) if(!p.isNumber()) throw new IllegalArgumentException("curve point must be numeric");
        return new AnimationCurve(AnimationClip.Interpolation.bezier,points.get(0).asFloat(),points.get(1).asFloat(),points.get(2).asFloat(),points.get(3).asFloat());
    }

    private static float strictNumber(JsonValue parent,String key,float fallback){
        JsonValue value=parent.get(key);
        if(value==null){
            if(Float.isNaN(fallback))throw new IllegalArgumentException("missing numeric field "+key);
            return fallback;
        }
        if(!value.isNumber()||!Float.isFinite(value.asFloat()))throw new IllegalArgumentException("invalid numeric field "+key);
        return value.asFloat();
    }

    public static AnimationClip parseClip(String text, String filename, AnimationAssembly assembly){
        try{
            JsonValue root = json(text, filename);
            if(!"clip".equals(requiredString(root, "type", filename))){
                throw new IllegalArgumentException("expected clip asset");
            }
            String id = requiredString(root, "id", filename);
            String target = requiredString(root, "assembly", id);
            if(!target.equals(assembly.id)) throw new IllegalArgumentException(id + ": mismatched assembly " + target);

            JsonValue tracks = array(root, "tracks", id);
            if(tracks.size > 1024) throw new IllegalArgumentException(id + ": too many tracks");
            ArrayList<AnimationClip.Track> parsed = new ArrayList<>();

            for(JsonValue track : tracks){
                if(!track.isObject()) throw new IllegalArgumentException(id + ": track must be an object");
                String partId = requiredString(track, "part", id);
                int part = assembly.index(partId);
                AnimationProperty property = AnimationProperty.parse(requiredString(track, "property", partId));
                String mode = track.getString("interpolation", "linear");
                AnimationClip.Interpolation interpolation;
                try{
                    interpolation = AnimationClip.Interpolation.valueOf(mode);
                }catch(IllegalArgumentException error){
                    throw new IllegalArgumentException(partId + ": unsupported interpolation " + mode);
                }

                JsonValue keys = array(track, "keys", partId + "." + property);
                if(keys.size == 0 || keys.size > 512){
                    throw new IllegalArgumentException(partId + "." + property + ": key count must be 1 to 512");
                }

                float[] frames = new float[keys.size], values = new float[keys.size];
                int k = 0;
                for(JsonValue key : keys){
                    if(!key.isArray() || key.size != 2 || !key.get(0).isNumber() || !key.get(1).isNumber()){
                        throw new IllegalArgumentException(partId + "." + property + ": key must be [frame,value]");
                    }
                    frames[k] = key.get(0).asFloat();
                    values[k] = key.get(1).asFloat();
                    k++;
                }

                boolean extended=root.getInt("schemaVersion")==2;
                if(!extended && (track.has("segments") || track.has("rotationMode") || interpolation.ordinal()>2 || property.ordinal()>5)){
                    throw new IllegalArgumentException("extended track requires schemaVersion 2");
                }
                AnimationCurve[] segments=null;
                if(track.has("segments")){
                    JsonValue raw=array(track,"segments",partId);
                    if(raw.size!=frames.length-1) throw new IllegalArgumentException("incorrect segment count");
                    segments=new AnimationCurve[raw.size];
                    int s=0;
                    for(JsonValue v:raw) segments[s++]=curve(v,interpolation);
                }
                parsed.add(new AnimationClip.Track(part,property,interpolation,frames,values,segments,
                    AnimationClip.RotationMode.valueOf(track.getString("rotationMode","direct"))));
            }

            if(root.getInt("schemaVersion")==1 && (root.has("events") || root.has("loopMode"))) throw new IllegalArgumentException("events and loopMode require schemaVersion 2");
            ArrayList<AnimationClip.Event> events=new ArrayList<>();
            if(root.has("events")){
                for(JsonValue e:array(root,"events",id)){
                    events.add(new AnimationClip.Event(strictNumber(e,"frame",Float.NaN),requiredString(e,"id",id),e.getBoolean("reverse",false)));
                }
            }
            return new AnimationClip(
                id, target,
                strictNumber(root,"durationFrames",Float.NaN),
                strictNumber(root,"fps",Float.NaN),
                strictNumber(root,"speed",1f),
                AnimationClip.LoopMode.valueOf(root.getString("loopMode",root.getBoolean("loop",false)?"loop":"once")),
                parsed.toArray(new AnimationClip.Track[0]),events.toArray(new AnimationClip.Event[0])
            );
        }catch(RuntimeException error){
            throw new IllegalArgumentException(filename + ": " + error.getMessage(), error);
        }
    }
}
