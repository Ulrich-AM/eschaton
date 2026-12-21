//--- STUFF ---
//(class Definition) hold immutable layer priority masks and animation sources
//evaluate sparse local property contributions without resolving hierarchy
//(function transition) capture only this layer's current contribution
//blend sparse coverage and destination values through interrupted transitions

package yugen.graphics.animation;

import java.util.HashMap;
import java.util.Map;

public final class AnimationLayer{
    public enum Blend{override,additive}
    public enum TransitionEvents{deliver,suppress}

    public static final class Definition{
        public final String id;
        public final int priority;
        public final Blend blend;
        public final TransitionEvents transitionEvents;
        public final float weight;
        public final boolean enabled;
        public final String initial;
        public final ParameterMapping progress;
        private final boolean[] mask;
        private final Map<String,AnimationClip> clips=new HashMap<>();
        private final ProceduralMotion.Definition[] motions;

        public Definition(AnimationAssembly assembly,String id,int priority,Blend blend,float weight,boolean enabled,
                          boolean[] mask,AnimationClip[] clips,String initial,ParameterMapping progress,ProceduralMotion.Definition[] motions){
            this(assembly,id,priority,blend,weight,enabled,mask,clips,initial,progress,motions,TransitionEvents.deliver);
        }

        public Definition(AnimationAssembly assembly,String id,int priority,Blend blend,float weight,boolean enabled,
                          boolean[] mask,AnimationClip[] clips,String initial,ParameterMapping progress,ProceduralMotion.Definition[] motions,
                          TransitionEvents transitionEvents){
            if(transitionEvents==null)throw new IllegalArgumentException("missing transition event policy");
            this.transitionEvents=transitionEvents;
            if(id==null || !id.matches("[A-Za-z][A-Za-z0-9_-]*") || blend==null || !Float.isFinite(weight) || weight<0 || weight>1
                || mask.length!=assembly.size()*AnimationPose.stride || motions.length>128) throw new IllegalArgumentException("invalid layer "+id);
            this.id=id;this.priority=priority;this.blend=blend;this.weight=weight;this.enabled=enabled;
            this.mask=mask.clone();this.initial=initial;this.progress=progress;this.motions=motions.clone();
            for(AnimationClip clip:clips){
                if(!clip.assemblyId.equals(assembly.id) || this.clips.putIfAbsent(clip.id,clip)!=null) throw new IllegalArgumentException(id+": duplicate or incompatible clip "+clip.id);
                for(int i=0;i<clip.trackCount();i++) if(clip.track(i).part>=assembly.size()||!assembly.part(clip.track(i).part).supports(clip.track(i).property)) throw new IllegalArgumentException(id+": invalid track part");
            }
            if(initial!=null) clip(initial);
            if(progress!=null && initial==null) throw new IllegalArgumentException(id+": progress layer requires a clip");
            for(ProceduralMotion.Definition motion:motions){
                if(motion.part>=assembly.size() || !assembly.part(motion.part).supports(motion.property) || !allows(motion.part,motion.property)) throw new IllegalArgumentException(id+": masked or invalid procedural target");
                if(blend==Blend.additive && motion.property.additive==AnimationProperty.Additive.none) throw new IllegalArgumentException(id+": discrete additive source");
            }
        }

        ProceduralMotion.Definition[] sources(){return motions.clone();}

        void validateParameters(AnimationParameters.Definition parameters){
            if(progress!=null&&progress.parameter>=parameters.size())throw new IllegalArgumentException(id+": invalid progress parameter");
            for(ProceduralMotion.Definition motion:motions){
                if(motion.mapping!=null&&motion.mapping.parameter>=parameters.size())throw new IllegalArgumentException(id+": invalid source parameter");
            }
        }

        int layoutHash(){
            int hash=31*id.hashCode()+blend.ordinal();
            hash=31*hash+java.util.Arrays.hashCode(mask);
            for(ProceduralMotion.Definition motion:motions){
                hash=31*hash+motion.part;hash=31*hash+motion.property.name().hashCode();
                hash=31*hash+motion.kind.ordinal();
            }
            return hash;
        }

        public AnimationClip clip(String id){
            AnimationClip clip=clips.get(id);
            if(clip==null) throw new IllegalArgumentException(this.id+": unknown clip "+id);
            return clip;
        }

        public boolean allows(int part,AnimationProperty property){return mask[part*AnimationPose.stride+property.ordinal()];}
    }

    public final Definition definition;
    public final AnimationPlayer player;
    private final ProceduralMotion[] motions;
    private final float[] coverage,fromCoverage,rest;
    private final double[] value,fromValue;
    private double elapsed;
    private float duration;
    private AnimationCurve easing;
    private boolean transitioning;
    private float weight;
    private boolean enabled;

    public AnimationLayer(AnimationAssembly assembly,Definition definition){
        this.definition=definition;
        player=new AnimationPlayer(assembly,false);
        int size=assembly.size()*AnimationPose.stride;
        value=new double[size];coverage=new float[size];fromValue=new double[size];fromCoverage=new float[size];rest=new float[size];
        for(int part=0;part<assembly.size();part++){
            for(AnimationProperty p:AnimationController.properties) rest[part*AnimationPose.stride+p.ordinal()]=assembly.part(part).rest(p);
        }
        motions=new ProceduralMotion[definition.motions.length];
        for(int i=0;i<motions.length;i++) motions[i]=new ProceduralMotion(definition.motions[i]);
        weight=definition.weight;enabled=definition.enabled;
        if(definition.initial!=null) player.play(definition.clip(definition.initial),0f,definition.progress==null);
        sampleTracks();
    }

    public void weight(float value){
        if(!Float.isFinite(value)||value<0f||value>1f) throw new IllegalArgumentException("invalid layer weight");
        weight=value;
    }
    public float weight(){return weight;}
    public boolean enabled(){return enabled;}
    public void enabled(boolean enabled){this.enabled=enabled;}

    private void sampleTracks(){
        java.util.Arrays.fill(coverage,0f);
        AnimationClip clip=player.clip();
        if(clip==null)return;
        for(int i=0;i<clip.trackCount();i++){
            AnimationClip.Track track=clip.track(i);
            if(!definition.allows(track.part,track.property))continue;
            if(definition.blend==Blend.additive && track.property.additive==AnimationProperty.Additive.none)continue;
            int slot=track.part*AnimationPose.stride+track.property.ordinal();
            value[slot]=track.samplePrecise(player.frame());
            coverage[slot]=1f;
        }
    }

    private void mixTransition(){
        if(!transitioning)return;
        float t=easing.evaluate((float)Math.min(1d,elapsed/duration));
        //interpolate premultiplied contributions so missing tracks reveal the lower layer
        for(int i=0;i<value.length;i++){
            float old=fromCoverage[i]*(1f-t), next=coverage[i]*t, sum=old+next;
            if(sum>0f)value[i]=(fromValue[i]*old+value[i]*next)/sum;
            coverage[i]=sum;
        }
        if(elapsed>=duration)transitioning=false;
    }

    public void transition(String id,float ticks,AnimationCurve curve){
        if(!Float.isFinite(ticks)||ticks<0f||curve==null)throw new IllegalArgumentException("invalid transition");
        if(definition.progress!=null)throw new IllegalStateException("cannot transition a progress-driven layer");
        AnimationClip clip=definition.clip(id);
        //the last evaluated sparse timeline contribution excludes procedural offsets
        System.arraycopy(value,0,fromValue,0,value.length);
        System.arraycopy(coverage,0,fromCoverage,0,coverage.length);
        player.play(clip,0f,true);
        elapsed=0d;duration=ticks;easing=curve;transitioning=ticks>0f;
        sampleTracks();
        mixTransition();
    }

    public void cancelTransition(){
        transitioning=false;
        sampleTracks();
    }

    public boolean transitioning(){return transitioning;}

    void advance(AnimationParameters parameters,float ticks,AnimationPlayer.EventSink sink){
        if(!enabled)return;
        if(definition.progress!=null){
            player.seek(definition.progress.map(parameters));
        }else{
            AnimationPlayer.EventSink active=weight>0f?sink:null;
            if(transitioning && definition.transitionEvents==TransitionEvents.suppress){
                //split at the exact fade boundary and discard only crossings inside the fade
                double silent=Math.min((double)ticks,duration-elapsed);
                player.events(null);
                player.advancePrecise(silent);
                player.events(active);
                player.advancePrecise(ticks-silent);
            }else{
                player.events(active);
                player.advance(ticks);
            }
        }
        sampleTracks();
        if(transitioning){
            elapsed=Math.min((double)duration,elapsed+ticks);
            mixTransition();
        }
        for(ProceduralMotion motion:motions)motion.advance(parameters,ticks);
    }

    private void applyValue(AnimationPose pose,int part,AnimationProperty property,double v,float w,boolean offset){
        if(w<=0f)return;
        float old=pose.get(part,property), result;
        if(property.angular()){
            pose.blendRotation(part,property,v,w,definition.blend==Blend.additive,offset?0f:rest[part*AnimationPose.stride+property.ordinal()]);
            return;
        }
        if(definition.blend==Blend.override){
            result=property.discrete()?(w>=0.5f?(float)v:old):(float)(old+(v-old)*w);
        }else{
            if(property.additive==AnimationProperty.Additive.none)return;
            float ref=rest[part*AnimationPose.stride+property.ordinal()];
            if(property.additive==AnimationProperty.Additive.ratio){
                result=(float)(old*(1f+((offset?v:(ref==0f?v-1f:v/ref-1f)))*w));
            }else{
                result=(float)(old+(offset?v:v-ref)*w);
            }
        }
        pose.set(part,property,result);
    }

    void apply(AnimationPose pose){
        if(!enabled || weight<=0f)return;
        for(int part=0;part<pose.assembly.size();part++){
            for(AnimationProperty property:AnimationController.properties){
                int slot=part*AnimationPose.stride+property.ordinal();
                if(coverage[slot]>0f)applyValue(pose,part,property,value[slot],weight*coverage[slot],false);
            }
        }
        for(ProceduralMotion motion:motions){
            ProceduralMotion.Definition d=motion.definition;
            if(d.kind==ProceduralMotion.Kind.rotation && d.property.angular()){
                pose.blendRotation(d.part,d.property,motion.angle()+d.offset,weight*d.weight,definition.blend==Blend.additive,0d);
            }else{
                applyValue(pose,d.part,d.property,motion.value(),weight*d.weight,true);
            }
        }
    }

    //serialize only instance data and keep snapshots keyed to the current assembly layout
    void write(arc.util.io.Writes out){
        out.f(weight);out.bool(enabled);
        AnimationClip clip=player.clip();
        out.str(clip==null?"":clip.id);
        out.f(player.progress());out.b(player.direction());out.f(player.speed());out.bool(player.playing());
        out.bool(transitioning);
        if(transitioning){
            out.f((float)elapsed);out.f(duration);easing.write(out);
            out.i(fromValue.length);
            for(int i=0;i<fromValue.length;i++){out.d(fromValue[i]);out.f(fromCoverage[i]);}
        }
        out.i(motions.length);
        for(ProceduralMotion motion:motions){
            out.d(motion.angle());out.d(motion.phase());out.f(motion.velocity());out.f(motion.value());out.bool(motion.initialized());out.bool(motion.external());
        }
    }

    void read(arc.util.io.Reads in){
        weight(in.f());enabled=in.bool();
        String clip=in.str();
        float progress=in.f();int direction=in.b();float speed=in.f();boolean playing=in.bool();
        if(!clip.isEmpty())player.restore(definition.clip(clip),progress,direction,speed,playing);
        else if(player.clip()!=null)throw new IllegalArgumentException("saved layer clip missing");
        transitioning=in.bool();
        if(transitioning){
            elapsed=in.f();duration=in.f();easing=AnimationCurve.read(in);
            if(!Double.isFinite(elapsed)||!Float.isFinite(duration)||elapsed<0f||duration<=0f||elapsed>duration)throw new IllegalArgumentException("invalid saved transition");
            if(in.i()!=fromValue.length)throw new IllegalArgumentException("saved pose layout changed");
            for(int i=0;i<fromValue.length;i++){
                fromValue[i]=in.d();fromCoverage[i]=in.f();
                if(!Double.isFinite(fromValue[i])||!Float.isFinite(fromCoverage[i])||fromCoverage[i]<0||fromCoverage[i]>1)throw new IllegalArgumentException("invalid transition snapshot");
            }
        }
        if(in.i()!=motions.length)throw new IllegalArgumentException("saved procedural layout changed");
        for(ProceduralMotion motion:motions){motion.restore(in.d(),in.d(),in.f(),in.f(),in.bool());motion.restoreExternal(in.bool());}
        sampleTracks();mixTransition();
    }

    public int motionCount(){return motions.length;}
    public ProceduralMotion motion(int index){return motions[index];}
}
