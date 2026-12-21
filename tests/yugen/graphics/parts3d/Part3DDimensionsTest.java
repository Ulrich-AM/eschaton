package yugen.graphics.parts3d;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static yugen.graphics.parts3d.Part3DDefinition.*;

class Part3DDimensionsTest{
    private static final int[] corners={0,1,3,2,4,5,7,6};
    private List<Face> faces(double x,double y,double z,int orientation){
        double[] size={x,y,z};
        var out=new ArrayList<Face>();
        for(Side side:Side.values()){
            int first=Integer.numberOfTrailingZeros(corners[side.vertex(0)]^corners[side.vertex(1)]);
            int second=Integer.numberOfTrailingZeros(corners[side.vertex(1)]^corners[side.vertex(2)]);
            double w=size[first],h=size[second];
            List<UV> points=switch(orientation){
                case 1 -> List.of(new UV(h,0),new UV(h,w),new UV(0,w),new UV(0,0));
                case 2 -> List.of(new UV(w,0),new UV(0,0),new UV(0,h),new UV(w,h));
                case 3 -> List.of(new UV(100,100),new UV(100+w*.6,100+w*.8),
                    new UV(100+w*.6-h*.8,100+w*.8+h*.6),new UV(100-h*.8,100+h*.6));
                default -> List.of(new UV(0,0),new UV(w,0),new UV(w,h),new UV(0,h));
            };
            out.add(new Face("shared-region",points));
        }
        return out;
    }
    private String fixture() throws Exception{
        return Files.readString(Path.of("demo/driveshaft-visual/parts3d/driveshaft.json")).replace("\"pixelsPerWorldUnit\": 4,","").replace(",\n    \"length\": 28,\n    \"width\": 28,\n    \"height\": 28","");
    }
    @Test void cubeSizesAndDefaultScale() throws Exception{
        var d=Part3DAssetLoader.parse(fixture());
        assertEquals(new Vec(16,16,16),d.dimensions);
        assertEquals(4,d.pixelsPerWorldUnit,0);
        var m=new Part3DMath();m.transform(new Part3DInstance(d),0,0,0);
        assertEquals(4,m.x(1)-m.x(0),1e-8);
        assertEquals(new Vec(32,32,32),Part3DDimensions.resolve(faces(32,32,32,0),null,null,null));
    }
    @Test void nonuniformRotatedMirroredAndReused(){
        for(int o=0;o<4;o++){
            Vec v=Part3DDimensions.resolve(faces(24,12,6,o),null,null,null);
            assertEquals(24,v.x(),1e-8);assertEquals(12,v.y(),1e-8);assertEquals(6,v.z(),1e-8);
        }
    }
    @Test void manualOverridesAndConflictingDimensions() throws Exception{
        var f=faces(24,12,6,0);
        f.set(Side.positiveZ.ordinal(),faces(30,12,6,0).get(Side.positiveZ.ordinal()));
        var ex=assertThrows(IllegalArgumentException.class,()->Part3DDimensions.resolve(f,null,null,null));
        assertTrue(ex.getMessage().contains("conflicting UV length"));
        assertEquals(new Vec(28,12,6),Part3DDimensions.resolve(f,28d,null,null));
        assertEquals(new Vec(1,2,3),Part3DDimensions.resolve(f,1d,2d,3d));
        var d=Part3DAssetLoader.parse(fixture().replace("\"type\": \"rectangularPrism\"","\"type\": \"rectangularPrism\", \"length\": 28"));
        assertEquals(new Vec(28,16,16),d.dimensions);
        assertEquals(Part3DAssetLoader.parse(fixture()).face(Side.positiveZ),d.face(Side.positiveZ));
    }
    @Test void ambiguousUvRequiresManualAxes(){
        var f=faces(24,12,6,0);
        f.set(Side.positiveZ.ordinal(),new Face("shared-region",List.of(new UV(0,0),new UV(24,0),new UV(22,12),new UV(0,12))));
        assertTrue(assertThrows(IllegalArgumentException.class,()->Part3DDimensions.resolve(f,null,null,null)).getMessage().contains("ambiguous"));
        assertEquals(new Vec(24,12,6),Part3DDimensions.resolve(f,24d,12d,null));
        f.set(Side.positiveZ.ordinal(),new Face("shared-region",List.of(new UV(0,0),new UV(0,0),new UV(0,0),new UV(0,0))));
        assertThrows(IllegalArgumentException.class,()->Part3DDimensions.resolve(f,null,null,null));
        assertEquals(new Vec(24,12,6),Part3DDimensions.resolve(f,24d,12d,6d));
    }
    @Test void customScaleAndLegacyManual() throws Exception{
        var d=Part3DAssetLoader.parse(fixture().replace("\"version\": 1","\"version\": 1, \"pixelsPerWorldUnit\": 8"));
        var m=new Part3DMath();m.transform(new Part3DInstance(d),0,0,0);
        assertEquals(2,m.x(1)-m.x(0),1e-8);
        var old=Part3DAssetLoader.parse(Files.readString(Path.of("demo/parts3d/parts3d/diagnostic-prism.json")));
        assertEquals(new Vec(24,6,6),old.dimensions);
        assertThrows(IllegalArgumentException.class,()->Part3DAssetLoader.parse(fixture().replace("\"version\": 1","\"version\": 1, \"pixelsPerWorldUnit\": 0")));
    }
}
