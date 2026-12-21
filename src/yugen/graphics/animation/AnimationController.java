//--- STUFF ---
//(class Definition) validate immutable controller and deterministically order layers
//create independent parameters layer clocks and procedural states
//(function advance) evaluate composition before resolving hierarchy once
//(function request) explicitly select a lightweight animation state

package yugen.graphics.animation;

import java.util.HashMap;
import java.util.Map;

public final class AnimationController{
    static final AnimationProperty[] properties=AnimationProperty.freeze();

    public static final class State{
        public final String id,layer,clip;
        public final float transitionTicks;
        public final AnimationCurve easing;

        public State(String id,String layer,String clip,float transitionTicks,AnimationCurve easing){
            if(id==null||!id.matches("[A-Za-z][A-Za-z0-9_-]*")||layer==null||clip==null||!Float.isFinite(transitionTicks)||transitionTicks<0||easing==null)throw new IllegalArgumentException("invalid state");
            this.id=id;this.layer=layer;this.clip=clip;this.transitionTicks=transitionTicks;this.easing=easing;
        }
    }

    public static final class Definition{
        public final String id;
        public final AnimationAssembly assembly;
        public final AnimationParameters.Definition parameters;
        private final AnimationLayer.Definition[] layers;
        private final Map<String,Integer> indices=new HashMap<>();
        private final Map<String,State> states=new HashMap<>();
        public final String initialState;
        private final int layoutHash;

        public Definition(String id,AnimationAssembly assembly,AnimationParameters.Definition parameters,
                          AnimationLayer.Definition[] layers,State[] states,String initialState){
            if(id==null||!id.matches("[A-Za-z][A-Za-z0-9_-]*")||layers.length>64||states.length>128)throw new IllegalArgumentException("invalid controller "+id);
            this.id=id;this.assembly=assembly;this.parameters=parameters;this.layers=layers.clone();
            java.util.Arrays.sort(this.layers,(a,b)->a.blend!=b.blend?Integer.compare(a.blend.ordinal(),b.blend.ordinal()):Integer.compare(a.priority,b.priority));
            int hash=assembly.id.hashCode();
            for(int i=0;i<assembly.size();i++)hash=31*hash+assembly.part(i).id.hashCode();
            for(AnimationProperty property:properties)hash=31*hash+property.name().hashCode();
            java.util.HashSet<String> rotations=new java.util.HashSet<>();
            for(int i=0;i<this.layers.length;i++){
                for(var m:this.layers[i].sources())if(m.kind==ProceduralMotion.Kind.rotation&&m.property.angular()&&!rotations.add(m.part+":"+m.property))throw new IllegalArgumentException("duplicate rotation integrator "+m.property);
                this.layers[i].validateParameters(parameters);
                hash=31*hash+this.layers[i].layoutHash();
                if(indices.putIfAbsent(this.layers[i].id,i)!=null)throw new IllegalArgumentException("duplicate layer "+this.layers[i].id);
            }
            for(State s:states){
                if(this.states.putIfAbsent(s.id,s)!=null)throw new IllegalArgumentException("duplicate state "+s.id);
                AnimationLayer.Definition l=this.layers[index(s.layer)];
                if(l.progress!=null)throw new IllegalArgumentException("state targets progress layer "+s.layer);
                l.clip(s.clip);
            }
            if(initialState!=null&&!this.states.containsKey(initialState))throw new IllegalArgumentException("unknown initial state "+initialState);
            this.initialState=initialState;
            layoutHash=hash;
        }

        public int index(String id){
            Integer index=indices.get(id);
            if(index==null)throw new IllegalArgumentException("unknown layer "+id);
            return index;
        }
    }

    public interface StateListener{
        void changed(String previous,String current);
    }

    public final Definition definition;
    public final AnimationParameters parameters;
    public final AnimationPose pose;
    private final AnimationLayer[] layers;
    private String state;
    private AnimationPlayer.EventSink events;
    private StateListener listener;

    public AnimationController(Definition definition){
        this.definition=definition;
        parameters=new AnimationParameters(definition.parameters);
        pose=new AnimationPose(definition.assembly);
        layers=new AnimationLayer[definition.layers.length];
        for(int i=0;i<layers.length;i++)layers[i]=new AnimationLayer(definition.assembly,definition.layers[i]);
        if(definition.initialState!=null)request(definition.initialState);
        advance(0f);
    }

    public AnimationLayer layer(String id){return layers[definition.index(id)];}
    public int layerCount(){return layers.length;}
    public AnimationLayer layer(int index){return layers[index];}
    public void events(AnimationPlayer.EventSink sink){events=sink;}
    public void states(StateListener listener){this.listener=listener;}

    public void request(String id){
        State next=definition.states.get(id);
        if(next==null)throw new IllegalArgumentException("unknown state "+id);
        if(id.equals(state))return;
        //state requests are layer scoped and never stop unrelated layer clocks
        String old=state;
        layer(next.layer).transition(next.clip,next.transitionTicks,next.easing);
        state=id;
        if(listener!=null)listener.changed(old,state);
    }

    public String state(){return state;}

    //frame the cosmetic payload so mismatched definitions can safely fall back
    public void write(arc.util.io.Writes out){
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        arc.util.io.Writes data=new arc.util.io.Writes(new java.io.DataOutputStream(bytes));
        data.i(2);data.str(definition.id);data.str(definition.assembly.id);data.i(definition.layoutHash);
        data.str(state==null?"":state);
        data.i(layers.length);
        for(AnimationLayer layer:layers){data.str(layer.definition.id);layer.write(data);}
        byte[] payload=bytes.toByteArray();
        out.i(payload.length);out.b(payload);
    }

    public static AnimationController read(Definition definition,arc.util.io.Reads in){
        int count=in.i();
        if(count<0||count>8_000_000)throw new IllegalArgumentException("invalid controller save length");
        byte[] payload=in.b(count);
        try{
            arc.util.io.Reads data=new arc.util.io.Reads(new java.io.DataInputStream(new java.io.ByteArrayInputStream(payload)));
            if(data.i()!=2||!definition.id.equals(data.str())||!definition.assembly.id.equals(data.str())||data.i()!=definition.layoutHash)throw new IllegalArgumentException("controller version or id changed");
            AnimationController result=new AnimationController(definition);
            String savedState=data.str();
            if(!savedState.isEmpty()&&!definition.states.containsKey(savedState))throw new IllegalArgumentException("state removed");
            result.state=savedState.isEmpty()?null:savedState;
            if(data.i()!=result.layers.length)throw new IllegalArgumentException("layer count changed");
            for(AnimationLayer layer:result.layers){
                if(!layer.definition.id.equals(data.str()))throw new IllegalArgumentException("layer order changed");
                layer.read(data);
            }
            result.compose();
            return result;
        }catch(RuntimeException incompatible){
            //gameplay remains authoritative if cosmetic assets changed since saving
            arc.util.Log.warn("Yugen animation controller @ restored defaults: @",definition.id,incompatible.getMessage());
            return new AnimationController(definition);
        }
    }

    public boolean setExternalPhase(String layer,int motion,double degrees){
        boolean accepted=layer(layer).motion(motion).setExternalPhase(degrees);if(accepted)compose();return accepted;
    }
    public void resumeIntegrated(String layer,int motion){layer(layer).motion(motion).resumeIntegrated();}

    public void compose(){
        pose.reset();
        for(AnimationLayer layer:layers)layer.apply(pose);
        pose.resolve();
    }

    public void advance(float deltaTicks){
        if(!Float.isFinite(deltaTicks)||deltaTicks<0f)throw new IllegalArgumentException("invalid controller delta");
        pose.reset();
        for(AnimationLayer layer:layers){
            layer.advance(parameters,deltaTicks,events);
            layer.apply(pose);
        }
        pose.resolve();
    }
}
