package yugen.graphics.animation;

import java.util.HashMap;
import java.util.Map;

//--- STUFF ---
//validate stable ids and ordered parent relationships
//(class Part) store the shared rest position of a renderable component
//resolve part ids without scanning the hierarchy

public final class AnimationRig{
    public static final class Part{
        public final String id;
        public final int parent;
        public final float x, y, z;
        public final boolean mirrorX;

        public Part(String id, int parent, float x, float y, float z, boolean mirrorX){
            this.id = id;
            this.parent = parent;
            this.x = x;
            this.y = y;
            this.z = z;
            this.mirrorX = mirrorX;
        }
    }

    public final Part[] parts;
    private final Map<String, Integer> indices = new HashMap<>();

    public AnimationRig(Part[] parts){
        if(parts.length == 0 || parts.length > 128){
            throw new IllegalArgumentException("rig must contain between 1 and 128 parts");
        }

        this.parts = parts.clone();
        for(int i = 0; i < parts.length; i++){
            Part part = parts[i];
            if(part.id == null || part.id.isEmpty() || indices.putIfAbsent(part.id, i) != null){
                throw new IllegalArgumentException("duplicate or empty part id: " + part.id);
            }

            //parents are declared before children to make transforms deterministic
            if(part.parent >= i || part.parent < -1){
                throw new IllegalArgumentException("invalid parent order for " + part.id);
            }
        }
    }

    public int index(String id){
        Integer index = indices.get(id);
        if(index == null) throw new IllegalArgumentException("unknown animation part: " + id);
        return index;
    }
}
