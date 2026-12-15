//--- STUFF ---
//(class Definition) validate immutable controller and deterministically order layers
//create independent parameters layer clocks and procedural states
//(function advance) evaluate composition before resolving hierarchy once
//(function request) explicitly select a lightweight animation state

package yugen.graphics.animation;

import java.util.HashMap;
import java.util.Map;

public final class AnimationController{
    static final AnimationProperty[] properties=AnimationProperty.values();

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

        public Definition(String id,AnimationAssembly assembly,AnimationParameters.Definition parameters,
                          AnimationLayer.Definition[] layers,State[] states,String initialState){
            if(id==null||!id.matches("[A-Za-z][A-Za-z0-9_-]*")||layers.length>64||states.length>128)throw new IllegalArgumentException("invalid controller "+id);
            this.id=id;this.assembly=assembly;this.parameters=parameters;this.layers=layers.clone();
            java.util.Arrays.sort(this.layers,(a,b)->a.blend!=b.blend?Integer.compare(a.blend.ordinal(),b.blend.ordinal()):Integer.compare(a.priority,b.priority));
            for(int i=0;i<this.layers.length;i++){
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
        String old=state;
        layer(next.layer).transition(next.clip,next.transitionTicks,next.easing);
        state=id;
        if(listener!=null)listener.changed(old,state);
    }

    public String state(){return state;}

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
