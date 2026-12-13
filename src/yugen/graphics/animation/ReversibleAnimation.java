//--- STUFF ---
//(function validatePair) validate shared forward and backward clips once at load time
//(function setTarget) switch clip direction without moving the visible pose
//restore saved target and normalized state independently of rendering

package yugen.graphics.animation;

public final class ReversibleAnimation{
    private final AnimationClip forward, backward;
    private final AnimationPlayer player;
    private boolean targetEnd;

    public ReversibleAnimation(AnimationAssembly assembly, AnimationClip forward, AnimationClip backward){
        if(!forward.assemblyId.equals(assembly.id) || !backward.assemblyId.equals(assembly.id)
            || forward.loop || backward.loop){
            throw new IllegalArgumentException("reversible clips must target the same assembly and must not loop");
        }
        if(Math.abs(forward.durationTicks() - backward.durationTicks()) > 0.0001f){
            throw new IllegalArgumentException("reversible clips must have matching durations");
        }

        this.forward = forward;
        this.backward = backward;
        this.player = new AnimationPlayer(assembly);
        restore(false, 0f, false);
    }

    public static void validatePair(AnimationAssembly assembly, AnimationClip forward, AnimationClip backward){
        if(!forward.assemblyId.equals(assembly.id) || !backward.assemblyId.equals(assembly.id)
            || forward.loop || backward.loop){
            throw new IllegalArgumentException("reversible clips must target the same assembly and must not loop");
        }
        if(Math.abs(forward.durationTicks() - backward.durationTicks()) > 0.0001f){
            throw new IllegalArgumentException("reversible clips must have matching durations");
        }

        //a switch maps forward time t to backward time 1-t
        //reject incompatible assets rather than allowing visible jumps on interruption
        AnimationPose a = new AnimationPose(assembly), b = new AnimationPose(assembly);
        for(int sample = 0; sample <= 64; sample++){
            float t = sample / 64f;
            a.sample(forward, forward.durationFrames * t);
            b.sample(backward, backward.durationFrames * (1f - t));
            for(int part = 0; part < assembly.size(); part++){
                for(AnimationProperty property : AnimationProperty.values()){
                    if(Math.abs(a.get(part, property) - b.get(part, property)) > 0.01f){
                        throw new IllegalArgumentException("nonreversible pair " + forward.id + " and " + backward.id
                            + " at part " + assembly.part(part).id + " property " + property);
                    }
                }
            }
        }

    }

    public void setTarget(boolean end){
        if(end == targetEnd) return;
        float value = fraction();
        targetEnd = end;
        player.play(end ? forward : backward, end ? value : 1f - value, true);
    }

    public void replay(){
        player.play(targetEnd ? forward : backward, 0f, true);
    }

    public void restore(boolean end, float fraction, boolean active){
        if(!Float.isFinite(fraction)) throw new IllegalArgumentException("invalid restored progress");
        targetEnd = end;
        float p = Math.max(0f, Math.min(1f, fraction));
        player.play(end ? forward : backward, end ? p : 1f - p, active);
    }

    public void advance(float deltaTicks){
        player.advance(deltaTicks);
    }

    public float fraction(){
        return targetEnd ? player.progress() : 1f - player.progress();
    }

    public boolean targetEnd(){return targetEnd;}
    public boolean playing(){return player.playing();}
    public AnimationPose pose(){return player.pose;}
    public AnimationPlayer player(){return player;}
}
