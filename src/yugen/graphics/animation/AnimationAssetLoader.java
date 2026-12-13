//--- STUFF ---
//load versioned external animation assets from the mod archive
//validate parts and their parent references
//parse timeline tracks into immutable keyframes

package yugen.graphics.animation;

import arc.files.Fi;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import mindustry.Vars;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class AnimationAssetLoader{
    public static final int formatVersion = 1;

    public static final class Asset{
        private final AnimationRig rig;
        private final AnimationClip clip;

        public Asset(AnimationRig rig, AnimationClip clip){
            this.rig = rig;
            this.clip = clip;
        }

        public AnimationRig rig(){
            return rig;
        }

        public AnimationClip clip(){
            return clip;
        }
    }

    private AnimationAssetLoader(){}

    public static Asset load(String path){
        var mod = Vars.mods.getMod("yugen");
        if(mod == null) throw new IllegalStateException("yugen mod is not loaded");
        Fi file = mod.root.child(path);
        if(!file.exists()) throw new IllegalArgumentException("animation asset not found: " + path);
        return parse(file.readString("UTF-8"));
    }

    public static Asset parse(String json){
        JsonValue root = new JsonReader().parse(json);
        if(root.getInt("version", -1) != formatVersion){
            throw new IllegalArgumentException("unsupported animation format version");
        }

        JsonValue partData = root.require("parts");
        if(!partData.isArray() || partData.size == 0){
            throw new IllegalArgumentException("animation must declare parts");
        }

        ArrayList<AnimationRig.Part> parts = new ArrayList<>();
        Map<String, Integer> ids = new HashMap<>();
        for(JsonValue part : partData){
            String id = part.require("id").asString();
            String parent = part.getString("parent", "");
            int parentIndex = -1;

            if(!parent.isEmpty()){
                Integer result = ids.get(parent);
                if(result == null) throw new IllegalArgumentException("parent must appear before child: " + id);
                parentIndex = result;
            }

            if(ids.putIfAbsent(id, parts.size()) != null){
                throw new IllegalArgumentException("duplicate part id: " + id);
            }

            parts.add(new AnimationRig.Part(
                id, parentIndex,
                part.getFloat("x", 0f), part.getFloat("y", 0f),
                part.getFloat("z", 0f), part.getBoolean("mirrorX", false)
            ));
        }

        AnimationRig rig = new AnimationRig(parts.toArray(new AnimationRig.Part[0]));
        JsonValue clipData = root.require("clip");
        float fps = clipData.getFloat("fps", 60f);
        float duration = clipData.require("durationFrames").asFloat();
        ArrayList<AnimationClip.Track> tracks = new ArrayList<>();
        for(JsonValue track : clipData.require("tracks")){
            int part = rig.index(track.require("part").asString());
            AnimationProperty property = AnimationProperty.valueOf(track.require("property").asString());
            AnimationClip.Interpolation interpolation =
                AnimationClip.Interpolation.valueOf(track.getString("interpolation", "linear"));
            JsonValue keys = track.require("keys");
            if(!keys.isArray() || keys.size == 0 || keys.size > 512){
                throw new IllegalArgumentException("invalid key count");
            }

            float[] times = new float[keys.size];
            float[] values = new float[keys.size];
            int i = 0;
            for(JsonValue key : keys){
                if(!key.isArray() || key.size != 2) throw new IllegalArgumentException("keys must contain [frame,value]");
                times[i] = key.get(0).asFloat();
                values[i] = key.get(1).asFloat();
                i++;
            }
            tracks.add(new AnimationClip.Track(part, property, times, values, interpolation));
        }

        AnimationClip clip = new AnimationClip(
            clipData.require("id").asString(), duration, fps,
            tracks.toArray(new AnimationClip.Track[0])
        );
        return new Asset(rig, clip);
    }
}
