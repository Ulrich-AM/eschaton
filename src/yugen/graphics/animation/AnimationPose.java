package yugen.graphics.animation;

//--- STUFF ---
//hold independent mutable transforms for each animated instance
//sample a shared immutable clip at arbitrary normalized positions
//(function transformPoint) resolve hierarchical transforms and pivots

public final class AnimationPose{
    private final AnimationRig rig;
    private final float[][] values;

    public AnimationPose(AnimationRig rig){
        this.rig = rig;
        this.values = new float[rig.parts.length][AnimationProperty.values().length];
        reset();
    }

    public void reset(){
        AnimationProperty[] properties = AnimationProperty.values();
        for(float[] row : values){
            for(int j = 0; j < row.length; j++) row[j] = properties[j].initial;
        }
    }

    public void sample(AnimationClip clip, float normalized){
        reset();
        float frame = Math.max(0f, Math.min(1f, normalized)) * clip.durationFrames;
        for(AnimationClip.Track track : clip.tracks){
            values[track.part][track.property.ordinal()] = track.evaluate(frame);
        }
    }

    public float get(int part, AnimationProperty property){
        return values[part][property.ordinal()];
    }

    public void transformPoint(int partIndex, float x, float y, float z, float[] out){
        float px = x, py = y, pz = z;
        AnimationProperty[] properties = AnimationProperty.values();

        //walk outward from the child through its parents
        //each level contributes its local pivot, mirror, scale and rotation
        for(int index = partIndex; index >= 0; index = rig.parts[index].parent){
            AnimationRig.Part part = rig.parts[index];
            float[] transform = values[index];

            float vx = px * transform[AnimationProperty.scaleX.ordinal()] * (part.mirrorX ? -1f : 1f);
            float vy = py * transform[AnimationProperty.scaleY.ordinal()];
            float vz = pz * transform[AnimationProperty.scaleZ.ordinal()];

            float rx = (float)Math.toRadians(transform[AnimationProperty.rotationX.ordinal()]);
            float ry = (float)Math.toRadians(transform[AnimationProperty.rotationY.ordinal()]);
            float rz = (float)Math.toRadians(transform[AnimationProperty.rotationZ.ordinal()]);

            float cy = (float)Math.cos(rx), sy = (float)Math.sin(rx);
            float ty = vy * cy - vz * sy, tz = vy * sy + vz * cy;
            vy = ty; vz = tz;

            float cx = (float)Math.cos(ry), sx = (float)Math.sin(ry);
            float tx = vx * cx + vz * sx;
            tz = -vx * sx + vz * cx;
            vx = tx; vz = tz;

            float cz = (float)Math.cos(rz), sz = (float)Math.sin(rz);
            tx = vx * cz - vy * sz;
            ty = vx * sz + vy * cz;

            px = tx + part.x + transform[AnimationProperty.x.ordinal()];
            py = ty + part.y + transform[AnimationProperty.y.ordinal()];
            pz = vz + part.z + transform[AnimationProperty.z.ordinal()];
        }

        out[0] = px;
        out[1] = py;
        out[2] = pz;
    }
}
