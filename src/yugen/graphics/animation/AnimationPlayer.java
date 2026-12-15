//--- STUFF ---
//hold independent clip clock direction speed and playback status
//(function advance) evaluate elapsed simulation time and crossed events
//bound event delivery without truncating the final clock position
//sample poses and support silent seeking and playback restoration

package yugen.graphics.animation;

public final class AnimationPlayer{
    @FunctionalInterface
    public interface EventSink{
        void accept(AnimationClip.Event event);
    }

    private final AnimationAssembly assembly;
    public final AnimationPose pose;
    private final boolean evaluatePose;
    private AnimationClip clip;
    private double frame;
    private int direction=1;
    private float speed=1f;
    private boolean playing;
    private EventSink sink;
    private int eventBudget;
    private int skippedBoundaries;

    public AnimationPlayer(AnimationAssembly assembly){this(assembly,true);}

    AnimationPlayer(AnimationAssembly assembly,boolean evaluatePose){
        this.assembly=assembly;
        this.evaluatePose=evaluatePose;
        pose=evaluatePose ? new AnimationPose(assembly) : null;
    }

    public void play(AnimationClip clip,float normalized,boolean active){
        if(!assembly.id.equals(clip.assemblyId)) throw new IllegalArgumentException("mismatched clip assembly "+clip.assemblyId);
        this.clip=clip;
        direction=1;
        speed=1f;
        frame=clamp(normalized)*clip.durationFrames;
        playing=active && (clip.loop || frame<clip.durationFrames);
        refresh();
    }

    private static float clamp(float x){
        if(!Float.isFinite(x)) throw new IllegalArgumentException("nonfinite playback position");
        return Math.max(0f,Math.min(1f,x));
    }

    public void events(EventSink sink){this.sink=sink;}
    public void reverse(){direction=-direction; if(clip!=null) playing=true;}
    public void pause(){playing=false;}
    public void stop(){pause();}
    public void resume(){if(clip!=null) playing=true;}
    public void speed(float value){
        if(!Float.isFinite(value) || value<0f || value>10000f) throw new IllegalArgumentException("invalid playback speed");
        speed=value;
    }
    public float speed(){return speed;}
    public int direction(){return direction;}
    public void replay(){
        if(clip==null) return;
        frame=direction>0 ? 0d : clip.durationFrames;
        playing=true;
        refresh();
    }
    public void restart(){replay();}
    public void seek(float normalized){
        if(clip==null) throw new IllegalStateException("no active clip");
        frame=clamp(normalized)*clip.durationFrames;
        refresh();
    }
    public void sampleAt(float frame,AnimationPose destination){
        if(clip==null) throw new IllegalStateException("no active clip");
        destination.sample(clip,frame);
    }

    private void refresh(){if(evaluatePose && clip!=null) pose.sample(clip,(float)frame);}

    private void emit(AnimationClip.Event event){
        if(eventBudget>0){eventBudget--; sink.accept(event);}
    }

    private void crossing(double from,double to,int sign){
        if(sink==null || eventBudget==0 || from==to) return;
        if(sign>0){
            for(int i=0;i<clip.eventCount();i++){
                AnimationClip.Event e=clip.event(i);
                if(e.frame>from && e.frame<=to) emit(e);
            }
        }else{
            for(int i=clip.eventCount()-1;i>=0;i--){
                AnimationClip.Event e=clip.event(i);
                if(e.reverse && e.frame<from && e.frame>=to) emit(e);
            }
        }
    }

    private void boundary(double at){
        if(sink==null || eventBudget==0) return;
        for(int i=0;i<clip.eventCount();i++){
            AnimationClip.Event e=clip.event(i);
            if(e.frame==at && (direction>0 || e.reverse)) emit(e);
        }
    }

    private static double mod(double n,double d){double r=n%d;return r<0?r+d:r;}

    public void advance(float deltaTicks){
        advancePrecise(deltaTicks);
    }

    void advancePrecise(double deltaTicks){
        if(!playing || clip==null || !Double.isFinite(deltaTicks) || deltaTicks<=0f || speed==0f) return;
        double remaining=deltaTicks*clip.fps/60d*clip.speed*speed;
        double length=clip.durationFrames;
        eventBudget=256;
        skippedBoundaries=0;
        int crossings=0;

        //walk only a bounded number of event boundaries then calculate the remaining phase directly
        while(remaining>0d && crossings<256){
            double distance=direction>0 ? length-frame : frame;
            double step=Math.min(remaining,distance);
            double next=frame+direction*step;
            crossing(frame,next,direction);
            frame=next;
            remaining-=step;
            if(step<distance) break;
            if(clip.loopMode==AnimationClip.LoopMode.once){playing=false;break;}
            crossings++;
            if(clip.loopMode==AnimationClip.LoopMode.pingPong) direction=-direction;
            else{
                frame=direction>0 ? 0d : length;
                boundary(frame);
            }
        }
        if(remaining>0d && playing){
            skippedBoundaries=1;
            if(clip.loopMode==AnimationClip.LoopMode.loop){
                frame=mod(frame+direction*remaining,length);
                if(direction<0 && frame==0d) frame=length;
            }else if(clip.loopMode==AnimationClip.LoopMode.pingPong){
                double phase=mod((direction>0?frame:2d*length-frame)+remaining,2d*length);
                direction=phase<length?1:-1;
                frame=phase<=length?phase:2d*length-phase;
            }
        }
        refresh();
    }

    public void restore(AnimationClip clip,float progress,int direction,float speed,boolean active){
        if(direction!=1 && direction!=-1) throw new IllegalArgumentException("invalid playback direction");
        play(clip,progress,false);
        this.direction=direction;
        speed(speed);
        playing=active;
    }

    public int skippedBoundaries(){return skippedBoundaries;}
    public AnimationClip clip(){return clip;}
    public boolean playing(){return playing;}
    public float frame(){return (float)frame;}
    public float progress(){return clip==null?0f:(float)(frame/clip.durationFrames);}
}
