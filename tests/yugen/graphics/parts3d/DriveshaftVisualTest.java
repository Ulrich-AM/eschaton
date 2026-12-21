package yugen.graphics.parts3d;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import static yugen.graphics.parts3d.Part3DDefinition.*;

class DriveshaftVisualTest{
    @Test void authoredMappingAndCardinalRotation() throws Exception{
        var d=Part3DAssetLoader.parse(Files.readString(Path.of("demo/driveshaft-visual/parts3d/driveshaft.json")));
        assertEquals(new Vec(14,14,14),d.dimensions);
        assertEquals(4,d.pixelsPerWorldUnit,0);
        assertFalse(d.outline.enabled());assertTrue(d.shading.enabled());
        for(Side side:Side.values()){
            boolean end=side==Side.positiveX||side==Side.negativeX;
            for(int i=0;i<4;i++){
                UV uv=d.face(side).uv().get(i);
                assertTrue(uv.u()>=(end?0:16)&&uv.u()<=(end?16:32));
                assertTrue(uv.v()>=0&&uv.v()<=16);
                if(!end)assertEquals(d.vertex(side.vertex(i)).x()<0?16:32,uv.u(),0);
            }
        }
        var p=new Part3DInstance(d);var m=new Part3DMath();
        for(int dir=0;dir<4;dir++){
            m.transform(p,0,0,dir*90);
            assertEquals(3.5,Math.hypot(m.x(1)-m.x(0),m.y(1)-m.y(0)),1e-8);
        }
    }
    @Test void continuousCosmeticRpm(){
        var r=new Part3DRotor(0);r.setRpm(30);
        r.advance(30,false);assertEquals(90,r.angle(),1e-8);
        r.advance(30,true);assertEquals(90,r.angle(),1e-8);
        r.advance(90,false);assertEquals(0,r.angle(),1e-8);
    }
}
