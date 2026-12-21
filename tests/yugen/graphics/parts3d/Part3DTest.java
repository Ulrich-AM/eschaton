package yugen.graphics.parts3d;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import static yugen.graphics.parts3d.Part3DDefinition.*;

class Part3DTest{
    private String json() throws Exception{return Files.readString(Path.of("demo/parts3d/parts3d/diagnostic-prism.json"));}
    private Part3DDefinition def() throws Exception{return Part3DAssetLoader.parse(json());}
    private static void near(double a,double b){assertEquals(a,b,1e-8);}
    @Test void geometryAndWinding() throws Exception{
        var d=def();
        for(Side s:Side.values()){
            Vec a=d.vertex(s.vertex(0)),b=d.vertex(s.vertex(1)),c=d.vertex(s.vertex(2));
            double ux=b.x()-a.x(),uy=b.y()-a.y(),uz=b.z()-a.z(),vx=c.x()-a.x(),vy=c.y()-a.y(),vz=c.z()-a.z();
            double dot=(uy*vz-uz*vy)*s.normal.x()+(uz*vx-ux*vz)*s.normal.y()+(ux*vy-uy*vx)*s.normal.z();
            assertTrue(dot>0);assertEquals(4,d.face(s).uv().size());
        }
        near(-12,d.vertex(0).x());near(12,d.vertex(6).x());
        near(3,d.vertex(6).y());near(3,d.vertex(6).z());
    }
    @Test void identityPivotAndParent() throws Exception{
        var p=new Part3DInstance(def());var m=new Part3DMath();
        m.transform(p,10,20,0);near(7,m.x(0));near(19.25,m.y(0));
        p.setPivot(9,4,2);m.transform(p,10,20,0);near(7,m.x(0));near(19.25,m.y(0));
        p.setPivot(0,0,0);p.setPosition(4,0,10);m.transform(p,10,20,90);
        near(10.75,m.x(0));near(18,m.y(0));
        p.setInheritBuildingRotation(false);m.transform(p,10,20,90);near(8,m.x(0));near(19.25,m.y(0));
    }
    @Test void rotationsAndVisibility() throws Exception{
        var p=new Part3DInstance(def());var m=new Part3DMath();
        m.transform(p,0,0,0);assertTrue(m.visible(Side.positiveZ));
        p.setRotationX(90);m.transform(p,0,0,0);assertTrue(m.visible(Side.positiveY));assertFalse(m.visible(Side.positiveZ));
        p.setRotation(0,90,0);m.transform(p,0,0,0);assertTrue(m.visible(Side.negativeX));
        for(int a=0;a<360;a+=7){
            p.setRotation(a,a*1.3,a*.9);m.transform(p,0,0,0);
            int count=0;for(Side s:Side.values())if(m.visible(s))count++;
            assertTrue(count>=1&&count<=3);
            assertTrue(m.buildHull()>=4&&m.hullSize()<=6);
        }
    }
    @Test void independentScaleAndOffsetPivot() throws Exception{
        var d=def();var p=new Part3DInstance(d);var other=new Part3DInstance(d);var m=new Part3DMath();
        p.setScale(2,3,4);p.setPivot(12,0,0);p.setRotationZ(180);m.transform(p,0,0,0);
        near(15,m.x(0));near(2.25,m.y(0));near(-3,m.z(0));
        assertSame(d,other.definition);near(1,other.scale().x());near(0,other.rotation().z());
        assertThrows(IllegalArgumentException.class,()->p.setScale(-1,1,1));
    }
    @Test void hullUvAndShading() throws Exception{
        var p=new Part3DInstance(def());var m=new Part3DMath();m.transform(p,0,0,0);
        assertEquals(4,m.buildHull());
        for(int i=0;i<4;i++)near(1,Math.hypot(m.edgeNormalX(i),m.edgeNormalY(i)));
        near(.25,Part3DMath.atlasCoordinate(0,32,.25f,.5f));near(.5,Part3DMath.atlasCoordinate(32,32,.25f,.5f));
        near(.375,Part3DMath.atlasCoordinate(16,32,.25f,.5f));
        assertThrows(IllegalArgumentException.class,()->Part3DMath.atlasCoordinate(33,32,0,1));
        near(1,Part3DMath.brightness(1,new Shading(true,1,1)));
        near(.25,Part3DMath.brightness(.25,new Shading(true,1,1)));
        near(.875,Part3DMath.brightness(.5,new Shading(true,.5,2)));
        near(1,Part3DMath.brightness(0,new Shading(false,1,1)));
    }
    @Test void rotationContinuity(){
        var r=new Part3DRotor(0);r.setRpm(60);r.advance(10,false);near(60,r.angle());
        r.setRpm(0);r.advance(100,false);near(60,r.angle());
        r.setRpm(-60);r.advance(5,true);near(60,r.angle());r.advance(5,false);near(30,r.angle());
        r.advance(10,false);near(330,r.angle());
    }
    @Test void packagedZipAsset() throws Exception{
        Path zip=Files.createTempFile("parts3d-fixture",".jar");
        try{
            try(var out=new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))){
                out.putNextEntry(new java.util.zip.ZipEntry("parts3d/diagnostic-prism.json"));
                out.write(json().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
            var root=new arc.files.ZipFi(new arc.files.Fi(zip.toFile()));
            try{
                assertEquals("diagnostic-prism",Part3DAssetLoader.load(root.child("parts3d").child("diagnostic-prism.json")).id);
            }finally{root.delete();}
        }finally{Files.deleteIfExists(zip);}
    }
    @Test void invalidAssets() throws Exception{
        String j=json();
        assertThrows(IllegalArgumentException.class,()->Part3DAssetLoader.parse(j.replace("\"version\": 1","\"version\": 2")));
        assertThrows(IllegalArgumentException.class,()->Part3DAssetLoader.parse(j.replace("rectangularPrism","sphere")));
        assertThrows(IllegalArgumentException.class,()->Part3DAssetLoader.parse(j.replace("\"length\": 24","\"length\": 0")));
        assertThrows(IllegalArgumentException.class,()->Part3DAssetLoader.parse(j.replace("positiveX","wrongFace")));
        assertThrows(IllegalArgumentException.class,()->Part3DAssetLoader.parse(j.replace("\"strength\": 0.5","\"strength\": 2")));
        assertThrows(IllegalArgumentException.class,()->Part3DAssetLoader.parse(j.replace("\"thickness\": 1","\"thickness\": -1")));
    }
}
