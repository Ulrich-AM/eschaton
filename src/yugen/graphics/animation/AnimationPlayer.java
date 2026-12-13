//--- STUFF ---
//own an independent clip clock and mutable pose per instance
//support direction changes without resetting the pose
//sample clips directly and advance using mindustry game ticks
//stop on terminal keyframes or wrap configured loops

package yugen.graphics.animation;

public final class AnimationPlayer{
    private final AnimationAssembly assembly;
    public final AnimationPose pose;
    private AnimationClip clip;
    private float frame;
    private float direction = 1f;
    private boolean playing;

    public AnimationPlayer(AnimationAssembly assembly){
        this.assembly = assembly;
        pose = new AnimationPose(assembly);
    }

    public void play(AnimationClip clip, float normalized, boolean active){
        if(!assembly.id.equals(clip.assemblyId)){
            throw new IllegalArgumentException("mismatched clip assembly " + clip.assemblyId);
        }
        this.clip = clip;
        this.direction = 1f;
        this.frame = Math.max(0f, Math.min(1f, normalized)) * clip.durationFrames;
        this.playing = active && (clip.loop || frame < clip.durationFrames);
        pose.sample(clip, frame);
    }

    public void reverse(){
        direction = -direction;
        if(clip != null) playing = true;
    }

    public void stop(){
        playing = false;
    }

    public void replay(){
        if(clip == null) return;
        float savedDirection = direction;
        play(clip, savedDirection >= 0f ? 0f : 1f, true);
        //a reverse replay starts from the last keyframe rather than the first
        direction = savedDirection;
        playing = true;
    }

    public void seek(float normalized){
        if(clip == null) throw new IllegalStateException("no active clip");
        frame = Math.max(0f, Math.min(1f, normalized)) * clip.durationFrames;
        pose.sample(clip, frame);
    }

    public void advance(float deltaTicks){
        if(!playing || clip == null || !Float.isFinite(deltaTicks) || deltaTicks <= 0f) return;

        //mindustry delta is measured in 60hz simulation ticks
        frame += deltaTicks * clip.fps / 60f * clip.speed * direction;

        if(clip.loop){
            float length = clip.durationFrames;
            frame = ((frame % length) + length) % length;
        }else{
            if(frame >= clip.durationFrames){
                frame = clip.durationFrames;
                playing = false;
            }else if(frame <= 0f){
                frame = 0f;
                playing = false;
            }
        }
        pose.sample(clip, frame);
    }

    public AnimationClip clip(){return clip;}
    public boolean playing(){return playing;}
    public float progress(){return clip == null ? 0f : frame / clip.durationFrames;}
}
