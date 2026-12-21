//--- STUFF ---
//(class Track) store immutable keyframes and sample them with binary search
//validate clip bounds and prevent duplicate property tracks
//convert authoring frames to game ticks without renderer timing

package yugen.graphics.animation;

import java.util.HashSet;
import java.util.Set;

public final class AnimationClip{
    public enum Interpolation{
        step, linear, smooth, easeIn, easeOut, easeInOut, bezier
    }

    public enum RotationMode{direct, shortest, continuous}
    public enum LoopMode{once, loop, pingPong}

    public static final class Event{
        public final float frame;
        public final String id;
        public final boolean reverse;

        public Event(float frame,String id,boolean reverse){
            if(!Float.isFinite(frame) || frame < 0f || id == null || !id.matches("[A-Za-z][A-Za-z0-9_-]*")){
                throw new IllegalArgumentException("invalid timeline event");
            }
            this.frame=frame; this.id=id; this.reverse=reverse;
        }
    }

    public static final class Track{
        public final int part;
        public final AnimationProperty property;
        public final Interpolation interpolation;
        private final float[] frames;
        private final double[] values;
        private final AnimationCurve[] curves;
        public final RotationMode rotationMode;

        public Track(int part, AnimationProperty property, Interpolation interpolation,
                     float[] frames, float[] values){
            this(part,property,interpolation,frames,values,null,RotationMode.direct);
        }

        public Track(int part, AnimationProperty property, Interpolation interpolation,
                     float[] frames,float[] values,AnimationCurve[] segments,RotationMode rotationMode){
            this(part,property,interpolation,frames,precise(values),segments,rotationMode);
        }

        private static double[] precise(float[] values){
            if(values==null)return null;
            double[] result=new double[values.length];
            for(int i=0;i<values.length;i++)result[i]=values[i];
            return result;
        }

        public Track(int part,AnimationProperty property,Interpolation interpolation,float[] frames,double[] values,
                     AnimationCurve[] segments,RotationMode rotationMode){
            if(part < 0 || rotationMode == null || property == null || interpolation == null || frames == null || values == null
                || frames.length == 0 || frames.length != values.length || frames.length > 512){
                throw new IllegalArgumentException("invalid keyframe track");
            }
            this.part = part;
            this.property = property;
            this.interpolation = interpolation;
            this.rotationMode=rotationMode;
            if(segments != null && segments.length != frames.length-1) throw new IllegalArgumentException("one curve per segment required");
            curves=new AnimationCurve[frames.length-1];
            if(interpolation==Interpolation.bezier){
                if(segments==null)throw new IllegalArgumentException("bezier needs explicit segment curves");
                for(AnimationCurve segment:segments)if(segment==null)throw new IllegalArgumentException("bezier needs explicit segment curves");
            }
            AnimationCurve fallback=new AnimationCurve(interpolation);
            for(int i=0;i<curves.length;i++) curves[i]=segments == null || segments[i] == null ? fallback : segments[i];
            this.frames = frames.clone();
            this.values = values.clone();

            float previous = -1f;
            for(int i = 0; i < frames.length; i++){
                float time = frames[i];
                if(!Float.isFinite(time) || time < 0f || time <= previous){
                    throw new IllegalArgumentException("keyframe times must increase strictly from zero");
                }
                if(property.angular()){
                    if(!Double.isFinite(values[i]))throw new IllegalArgumentException("nonfinite rotation key");
                }else property.validate((float)values[i]);
                previous = time;
                if(i>0 && property.angular() && rotationMode==RotationMode.shortest){
                    double difference=(double)values[i]-this.values[i-1];
                    this.values[i]=this.values[i-1]+(((difference+180d)%360d+360d)%360d-180d);
                }
            }
        }

        public float lastFrame(){
            return frames[frames.length - 1];
        }

        public float sample(float frame){return (float)samplePrecise(frame);}

        public double samplePrecise(float frame){
            if(!Float.isFinite(frame))throw new IllegalArgumentException("nonfinite keyframe sample");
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
            if(property.discrete()) return values[low];
            t=curves[low].evaluate(t);
            return (1d-t)*values[low]+t*values[high];
        }
    }

    public final String id, assemblyId;
    public final float durationFrames, fps, speed;
    public final boolean loop;
    private final Track[] tracks;
    public final LoopMode loopMode;
    private final Event[] events;

    public AnimationClip(String id, String assemblyId, float durationFrames, float fps,
                         float speed, boolean loop, Track[] tracks){
        this(id,assemblyId,durationFrames,fps,speed,loop ? LoopMode.loop : LoopMode.once,tracks,new Event[0]);
    }

    public AnimationClip(String id,String assemblyId,float durationFrames,float fps,float speed,
                         LoopMode loopMode,Track[] tracks,Event[] events){
        if(loopMode == null || events == null || events.length>512 || tracks == null || tracks.length>1024 || id == null || !id.matches("[A-Za-z][A-Za-z0-9_-]*") || assemblyId == null || !assemblyId.matches("[A-Za-z][A-Za-z0-9_-]*")
            || !Float.isFinite(durationFrames) || durationFrames <= 0f || durationFrames>10_000_000f
            || !Float.isFinite(fps) || fps < 0.001f || fps > 240f
            || !Float.isFinite(speed) || speed <= 0f || speed>10000f){
            throw new IllegalArgumentException("invalid animation clip metadata");
        }
        this.id = id;
        this.assemblyId = assemblyId;
        this.durationFrames = durationFrames;
        this.fps = fps;
        this.speed = speed;
        this.loopMode=loopMode;
        this.loop=loopMode!=LoopMode.once;
        this.events=events.clone();
        java.util.Arrays.sort(this.events,java.util.Comparator.comparingDouble(e -> e.frame));
        for(Event event : this.events){
            if(event.frame>durationFrames) throw new IllegalArgumentException(id+": event outside clip");
        }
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

    public int eventCount(){return events.length;}
    public Event event(int index){return events[index];}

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
