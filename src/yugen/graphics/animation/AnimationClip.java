package yugen.graphics.animation;

//--- STUFF ---
//(class Track) sample scalar keyframes without allocating per frame
//(class AnimationClip) hold immutable playback data shared by buildings

public final class AnimationClip{
    public enum Interpolation{
        step, linear, smooth
    }

    public static final class Track{
        public final int part;
        public final AnimationProperty property;
        public final float[] frames;
        public final float[] values;
        public final Interpolation interpolation;

        public Track(int part, AnimationProperty property, float[] frames, float[] values, Interpolation interpolation){
            if(frames.length == 0 || frames.length != values.length){
                throw new IllegalArgumentException("invalid keyframes");
            }
            float previous = -1f;
            for(int i = 0; i < frames.length; i++){
                if(!Float.isFinite(frames[i]) || !Float.isFinite(values[i]) || frames[i] < 0f || frames[i] <= previous){
                    throw new IllegalArgumentException("keyframe times must be finite and strictly increasing");
                }
                previous = frames[i];
            }
            this.part = part;
            this.property = property;
            this.frames = frames.clone();
            this.values = values.clone();
            this.interpolation = interpolation;
        }

        public float evaluate(float frame){
            if(frame <= frames[0]) return values[0];
            int last = frames.length - 1;
            if(frame >= frames[last]) return values[last];

            //binary search prevents a long track from requiring a full linear scan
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

    public final String id;
    public final float durationFrames;
    public final float fps;
    public final Track[] tracks;

    public AnimationClip(String id, float durationFrames, float fps, Track[] tracks){
        if(id == null || id.isEmpty() || durationFrames <= 0f || fps <= 0f ||
            !Float.isFinite(durationFrames) || !Float.isFinite(fps)){
            throw new IllegalArgumentException("invalid clip settings");
        }
        for(Track track : tracks){
            if(track.frames[track.frames.length - 1] > durationFrames){
                throw new IllegalArgumentException("keyframe extends beyond clip duration");
            }
        }
        this.id = id;
        this.durationFrames = durationFrames;
        this.fps = fps;
        this.tracks = tracks.clone();
    }

    public float durationTicks(){
        return durationFrames * 60f / fps;
    }
}
