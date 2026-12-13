//--- STUFF ---
//project procedural hatch corners using orthographic coordinates
//shade the top and sides as a thick hinged mechanical panel
//draw silhouettes using mindustry arc rendering primitives

package yugen.graphics.animation;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import mindustry.gen.Building;
import mindustry.graphics.Layer;

public final class HatchRenderer{
    private static final Color top = Color.valueOf("a4a8b3");
    private static final Color front = Color.valueOf("5c6273");
    private static final Color side = Color.valueOf("777b8b");
    private static final Color outline = Color.valueOf("2a2830");

    private final AnimationRig rig;
    private final int part;
    private final float[][] v = new float[8][3];
    private final float[] tmp = new float[3];
    private final float[] screen = new float[16];

    public HatchRenderer(AnimationRig rig, String partId){
        this.rig = rig;
        this.part = rig.index(partId);
    }

    public void draw(Building building, AnimationPose pose){
        //front hinge lies on the near edge of the block
        //the box stays rigid as the entire geometry rotates around that hinge
        float width = 15f, length = 14f, thickness = 1.7f;
        for(int i = 0; i < 8; i++){
            float x = (i & 1) == 0 ? -width / 2f : width / 2f;
            float y = (i & 2) == 0 ? 0f : length;
            float z = (i & 4) == 0 ? 0f : thickness;
            pose.transformPoint(part, x, y, z, tmp);
            v[i][0] = tmp[0];
            v[i][1] = tmp[1];
            v[i][2] = tmp[2];

            //a fixed oblique orthographic projection makes panel thickness visible
            //world scale remains 1:1 with nearby mindustry sprite pixels
            screen[i * 2] = building.x + tmp[0] + tmp[2] * 0.34f;
            screen[i * 2 + 1] = building.y + tmp[1] + tmp[2] * 0.55f;
        }

        float previousLayer = Draw.z();
        Draw.z(Layer.blockOver);
        face(0, 1, 3, 2, front);
        face(0, 2, 6, 4, side);
        face(1, 5, 7, 3, side);
        face(2, 3, 7, 6, front);
        face(4, 5, 7, 6, top);
        Draw.z(previousLayer);
        Draw.reset();
    }

    private void face(int a, int b, int c, int d, Color color){
        Draw.color(color);
        Fill.quad(screen[2*a], screen[2*a+1],
            screen[2*b], screen[2*b+1],
            screen[2*c], screen[2*c+1],
            screen[2*d], screen[2*d+1]);

        Draw.color(outline);
        Lines.stroke(0.85f);
        Lines.line(screen[2*a], screen[2*a+1], screen[2*b], screen[2*b+1]);
        Lines.line(screen[2*b], screen[2*b+1], screen[2*c], screen[2*c+1]);
        Lines.line(screen[2*c], screen[2*c+1], screen[2*d], screen[2*d+1]);
        Lines.line(screen[2*d], screen[2*d+1], screen[2*a], screen[2*a+1]);
    }
}
