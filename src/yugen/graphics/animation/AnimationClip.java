//--- STUFF ---
//(class Track) store immutable keyframes and sample them with binary search
//validate clip bounds and prevent duplicate property tracks
//convert authoring frames to game ticks without renderer timing

package yugen.graphics.animation;

import java.util.HashSet;
import java.util.Set;

public final class AnimationClip{
    public enum Interpolation{
        step, linear, smooth
    }

    public static final class Track{
        public final int part;
        public final AnimationProperty property;
        public final Interpolation interpolation;
        private final float[] frames, values;

        public Track(int part, AnimationProperty property, Interpolation interpolation,
                     float[] frames, float[] values){
            if(property == null || interpolation == null || frames == null || values == null
                || frames.length == 0 || frames.length != values.length || frames.length > 512){
                throw new IllegalArgumentException("invalid keyframe track");
            }
            this.part = part;
            this.property = property;
            this.interpolation = interpolation;
            this.frames = frames.clone();
            this.values = values.clone();

            float previous = -1f;
            for(int i = 0; i < frames.length; i++){
                float time = frames[i];
                if(!Float.isFinite(time) || time < 0f || time <= previous){
                    throw new IllegalArgumentException("keyframe times must increase strictly from zero");
                }
                property.validate(values[i]);
                previous = time;
            }
        }

        public float lastFrame(){
            return frames[frames.length - 1];
        }

        public float sample(float frame){
            if(frame <= frames[0]) return values[0];
            int last = frames.length - 1;
            if(frame >= frames[last]) return values[last];

            int low = 0, high = last;
            while(high - low > 1){
                int middle = (low + high) >>> 1;
                if(frame < frames[middle]) high = middle;
                else low = middle;
            }
            float t = (frame - frames[low]) / (frames[high] - frames[low]);
            if(interpolation == Interpolation.step) return values[low];
            if(interpolation == Interpolation.smooth) t = t * t * (3f - 2f * t);
            return values[low] + (values[high] - values[low]) * t;
        }
    }

    public final String id, assemblyId;
    public final float durationFrames, fps, speed;
    public final boolean loop;
    private final Track[] tracks;

    public AnimationClip(String id, String assemblyId, float durationFrames, float fps,
                         float speed, boolean loop, Track[] tracks){
        if(id == null || id.trim().isEmpty() || assemblyId == null || assemblyId.trim().isEmpty()
            || !Float.isFinite(durationFrames) || durationFrames <= 0f
            || !Float.isFinite(fps) || fps <= 0f || fps > 240f
            || !Float.isFinite(speed) || speed <= 0f){
            throw new IllegalArgumentException("invalid animation clip metadata");
        }
        this.id = id;
        this.assemblyId = assemblyId;
        this.durationFrames = durationFrames;
        this.fps = fps;
        this.speed = speed;
        this.loop = loop;
        this.tracks = tracks.clone();

        Set<String> targets = new HashSet<>();
        for(Track track : tracks){
            if(track.lastFrame() > durationFrames){
                throw new IllegalArgumentException(id + ": keyframes exceed clip duration");
            }
            if(!targets.add(track.part + ":" + track.property)){
                throw new IllegalArgumentException(id + ": duplicate property track " + track.property);
            }
        }
    }

    public int trackCount(){
        return tracks.length;
    }

    public Track track(int index){
        return tracks[index];
    }

    public float durationTicks(){
        return durationFrames * 60f / fps;
    }
}
