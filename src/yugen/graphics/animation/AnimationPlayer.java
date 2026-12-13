package yugen.graphics.animation;

//--- STUFF ---
//advance playback using simulation ticks rather than frame renders
//support timeline playback and direct normalized gameplay progress
//hold an independent playback state for each building

public final class AnimationPlayer{
    public final AnimationClip clip;
    public final AnimationPose pose;
    private float positionTicks;
    private boolean playing;
    private boolean loop;
    private float speed = 1f;

    public AnimationPlayer(AnimationRig rig, AnimationClip clip){
        this.clip = clip;
        this.pose = new AnimationPose(rig);
        pose.sample(clip, 0f);
    }

    public void play(boolean reverse, boolean loop){
        this.loop = loop;
        this.speed = reverse ? -1f : 1f;
        this.playing = true;
    }

    public void setSpeed(float speed){
        if(!Float.isFinite(speed)) throw new IllegalArgumentException("invalid playback speed");
        this.speed = speed;
    }

    public void advance(float deltaTicks){
        if(!playing || deltaTicks <= 0f) return;
        positionTicks += deltaTicks * speed;
        float duration = clip.durationTicks();

        if(loop){
            positionTicks = ((positionTicks % duration) + duration) % duration;
        }else{
            if(positionTicks >= duration){
                positionTicks = duration;
                playing = false;
            }else if(positionTicks <= 0f){
                positionTicks = 0f;
                playing = false;
            }
        }
        pose.sample(clip, positionTicks / duration);
    }

    public void seek(float normalized){
        positionTicks = Math.max(0f, Math.min(1f, normalized)) * clip.durationTicks();
        pose.sample(clip, positionTicks / clip.durationTicks());
    }

    public void sampleGameplayProgress(float normalized){
        //direct sampling avoids tying visuals to render frequency
        playing = false;
        seek(normalized);
    }

    public float progress(){
        return positionTicks / clip.durationTicks();
    }

    public boolean playing(){
        return playing;
    }
}
