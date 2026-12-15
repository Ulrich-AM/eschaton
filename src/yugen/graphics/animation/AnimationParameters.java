//--- STUFF ---
//(class Definition) register allowed gameplay parameter names and defaults
//store instance parameter values by compiled index rather than string lookup

package yugen.graphics.animation;

import java.util.HashMap;
import java.util.Map;

public final class AnimationParameters{
    public static final class Definition{
        private final String[] names;
        private final float[] defaults;
        private final Map<String,Integer> indices=new HashMap<>();

        public Definition(String[] names,float[] defaults){
            if(names.length!=defaults.length || names.length>128) throw new IllegalArgumentException("invalid parameter definitions");
            this.names=names.clone();
            this.defaults=defaults.clone();
            for(int i=0;i<names.length;i++){
                if(names[i]==null || !names[i].matches("[A-Za-z][A-Za-z0-9_-]*") || !Float.isFinite(defaults[i]) || indices.putIfAbsent(names[i],i)!=null){
                    throw new IllegalArgumentException("invalid or duplicate parameter "+names[i]);
                }
            }
        }

        public int index(String name){
            Integer i=indices.get(name);
            if(i==null) throw new IllegalArgumentException("unknown gameplay parameter "+name);
            return i;
        }

        public int size(){return names.length;}
    }

    public final Definition definition;
    private final float[] values;

    public AnimationParameters(Definition definition){
        this.definition=definition;
        values=definition.defaults.clone();
    }

    public void set(int index,float value){
        if(!Float.isFinite(value)) throw new IllegalArgumentException("nonfinite gameplay parameter");
        values[index]=value;
    }

    public void set(String name,float value){set(definition.index(name),value);}
    public float get(int index){return values[index];}
}
