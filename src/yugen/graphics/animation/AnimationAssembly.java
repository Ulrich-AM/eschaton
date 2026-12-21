//--- STUFF ---
//(class Part) define one immutable part and its attachment transform
//validate stable ids parent indices and sprite dimensions
//sort hierarchy for parent-first transform evaluation
//prepare stable draw ordering independently from parent order

package yugen.graphics.animation;

import java.util.HashMap;
import java.util.Map;

public final class AnimationAssembly{
    public static final class Part{
        public final String id, sprite, textureTarget;
        public final yugen.graphics.parts3d.Part3DDefinition prism;
        public final float pivotZ;
        private final float[] restValues;
        public final int parent, drawOrder;
        public final float x, y, pivotX, pivotY, rotation, scaleX, scaleY, opacity, width, height;
        public final boolean mirrorX;

        public Part(String id, String sprite, int parent, int drawOrder,
                    float x, float y, float pivotX, float pivotY, float rotation,
                    float scaleX, float scaleY, float opacity, float width, float height, boolean mirrorX){
            this(id,sprite,parent,drawOrder,x,y,pivotX,pivotY,rotation,scaleX,scaleY,opacity,width,height,mirrorX,null,null);
        }

        public Part(String id,String sprite,int parent,int drawOrder,float x,float y,float pivotX,float pivotY,float rotation,
                    float scaleX,float scaleY,float opacity,float width,float height,boolean mirrorX,String textureTarget,float[] restValues){
            this(id,sprite,parent,drawOrder,x,y,pivotX,pivotY,rotation,scaleX,scaleY,opacity,width,height,mirrorX,textureTarget,restValues,null,0);
        }

        public Part(String id,String sprite,int parent,int drawOrder,float x,float y,float pivotX,float pivotY,float rotation,
                    float scaleX,float scaleY,float opacity,float width,float height,boolean mirrorX,String textureTarget,float[] restValues,
                    yugen.graphics.parts3d.Part3DDefinition prism,float pivotZ){
            this.prism=prism;this.pivotZ=pivotZ;
            if(!Float.isFinite(pivotZ))throw new IllegalArgumentException(id+": invalid pivotZ");
            if(prism!=null&&textureTarget!=null)throw new IllegalArgumentException(id+": prism texture targets unsupported");
            this.textureTarget=textureTarget;
            this.restValues=restValues==null?null:restValues.clone();
            if(textureTarget!=null&&textureTarget.trim().isEmpty())throw new IllegalArgumentException(id+": empty texture target");
            if(restValues!=null){
                AnimationProperty[] properties=AnimationProperty.freeze();
                if(restValues.length!=properties.length&&restValues.length!=11)throw new IllegalArgumentException(id+": invalid rest channels");
                for(int i=6;i<restValues.length;i++)properties[i].validate(restValues[i]);
            }
            this.id = id;
            this.sprite = sprite;
            this.parent = parent;
            this.drawOrder = drawOrder;
            this.x = x;
            this.y = y;
            this.pivotX = pivotX;
            this.pivotY = pivotY;
            this.rotation = rotation;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.opacity = opacity;
            this.width = width;
            this.height = height;
            this.mirrorX = mirrorX;

            if(id == null || !id.matches("[A-Za-z][A-Za-z0-9_-]*")){
                throw new IllegalArgumentException("invalid part id: " + id);
            }
            if(prism==null && (sprite == null || sprite.trim().isEmpty())) throw new IllegalArgumentException(id + ": missing sprite");
            for(float v : new float[]{x, y, pivotX, pivotY, rotation, scaleX, scaleY, opacity, width, height}){
                if(!Float.isFinite(v)) throw new IllegalArgumentException(id + ": nonfinite transform");
            }
            if(width <= 0f || height <= 0f || scaleX < 0f || scaleY < 0f || opacity < 0f || opacity > 1f){
                throw new IllegalArgumentException(id + ": invalid size scale or opacity");
            }
        }

        public boolean supports(AnimationProperty property){return prism==null||property!=AnimationProperty.textureBlend;}

        public float rest(AnimationProperty property){
            if(property==AnimationProperty.x)return x;
            if(property==AnimationProperty.y)return y;
            if(property==AnimationProperty.rotation)return rotation;
            if(property==AnimationProperty.scaleX)return scaleX;
            if(property==AnimationProperty.scaleY)return scaleY;
            if(property==AnimationProperty.opacity)return opacity;
            return restValues==null||property.ordinal()>=restValues.length ? property.defaultValue : restValues[property.ordinal()];
        }
    }

    public final String id;
    private final Part[] parts;
    private final int[] transformOrder, renderOrder;
    private final boolean[] inheritRootRotation;
    private final Map<String, Integer> ids = new HashMap<>();

    public AnimationAssembly(String id, Part[] source){
        if(id == null || !id.matches("[A-Za-z][A-Za-z0-9_-]*")){
            throw new IllegalArgumentException("invalid assembly id: " + id);
        }
        if(source == null || source.length == 0 || source.length > 128){
            throw new IllegalArgumentException("assembly must have 1 to 128 parts");
        }
        AnimationProperty.freeze();
        this.id = id;
        this.parts = source.clone();

        for(int i = 0; i < parts.length; i++){
            Part part = parts[i];
            if(part.parent < -1 || part.parent >= parts.length || part.parent == i){
                throw new IllegalArgumentException(part.id + ": invalid parent reference");
            }
            if(ids.putIfAbsent(part.id, i) != null){
                throw new IllegalArgumentException("duplicate part id: " + part.id);
            }
        }

        transformOrder = new int[parts.length];
        int[] state = new int[parts.length], cursor = {0};
        for(int i = 0; i < parts.length; i++) visit(i, state, cursor);

        inheritRootRotation=new boolean[parts.length];
        for(int i:transformOrder){
            Part part=parts[i];
            inheritRootRotation[i]=part.parent>=0?inheritRootRotation[part.parent]:part.prism==null||part.prism.inheritBuildingRotation;
        }
        renderOrder = new int[parts.length];
        for(int i = 0; i < parts.length; i++) renderOrder[i] = i;

        //insertion sort runs only during asset loading and preserves file order on ties
        for(int i = 1; i < renderOrder.length; i++){
            int current = renderOrder[i], j = i - 1;
            while(j >= 0 && parts[renderOrder[j]].drawOrder > parts[current].drawOrder){
                renderOrder[j + 1] = renderOrder[j];
                j--;
            }
            renderOrder[j + 1] = current;
        }
    }

    private void visit(int index, int[] state, int[] cursor){
        if(state[index] == 2) return;
        if(state[index] == 1) throw new IllegalArgumentException("cyclic part hierarchy at " + parts[index].id);
        state[index] = 1;
        if(parts[index].parent >= 0) visit(parts[index].parent, state, cursor);
        state[index] = 2;
        transformOrder[cursor[0]++] = index;
    }

    public int size(){
        return parts.length;
    }

    public Part part(int index){
        return parts[index];
    }

    public int index(String partId){
        Integer i = ids.get(partId);
        if(i == null) throw new IllegalArgumentException("unknown part id: " + partId);
        return i;
    }

    public int transformIndex(int order){
        return transformOrder[order];
    }

    public boolean inheritsRootRotation(int part){return inheritRootRotation[part];}

    public int renderIndex(int order){
        return renderOrder[order];
    }
}
