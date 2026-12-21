package yugen.graphics.animation;

import arc.util.io.Reads;
import arc.util.io.Writes;
import org.junit.jupiter.api.Test;
import yugen.graphics.parts3d.*;
import yugen.graphics.parts3d.Part3DDefinition.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;
import static yugen.graphics.animation.AnimationProperty.*;

class UnifiedAnimationTest{
    private static final double eps=1e-5;
    private static final Path demo=Path.of("demo/driveshaft-visual");
    private static String asset(String path) throws IOException{return Files.readString(demo.resolve(path));}
    private static Part3DDefinition prism() throws IOException{return Part3DAssetLoader.parse(asset("parts3d/driveshaft.json"));}
    private static AnimationAssembly assembly(Part3DDefinition d,String parts){
        return AnimationAssetLoader.parseAssembly("{\"schemaVersion\":3,\"type\":\"assembly\",\"id\":\"mixed\",\"parts\":["+parts+"]}",
            "mixed",id->id.equals(d.id)?d:null);
    }
    private static AnimationAssembly driveshaft(Part3DDefinition d) throws IOException{
        return AnimationAssetLoader.parseAssembly(asset("animations/driveshaft.assembly.json"),"drive",id->id.equals(d.id)?d:null);
    }
    private static AnimationController.Definition controller(AnimationAssembly a) throws IOException{
        return ControllerAssetLoader.parse(asset("animations/driveshaft.controller.json"),"drive",a,
            new AnimationParameters.Definition(new String[]{"rpm"},new float[]{30}),name->{throw new IllegalArgumentException(name);});
    }
    private static float[] affine(AnimationPose pose,int i,double degrees){
        float c=(float)Math.cos(Math.toRadians(degrees)),s=(float)Math.sin(Math.toRadians(degrees));
        float[] m=new float[12];
        for(int k=0;k<4;k++){
            m[k]=c*pose.matrix(i,0,k)-s*pose.matrix(i,1,k);
            m[4+k]=s*pose.matrix(i,0,k)+c*pose.matrix(i,1,k);
            m[8+k]=pose.matrix(i,2,k);
        }
        return m;
    }
    private static void near(double a,double b){assertEquals(a,b,eps);}
    private static void point(AnimationPose pose,int i,float x,float y,float z,float... expected){
        float[] p=new float[3];pose.transformPoint(i,x,y,z,p);assertArrayEquals(expected,p,(float)eps);
    }
    @Test void legacyOrdinalsAndMirroredHierarchy(){
        String[] names={"x","y","rotation","scaleX","scaleY","opacity","visibility","tintR","tintG","tintB","textureBlend"};
        for(int i=0;i<names.length;i++)assertEquals(i,AnimationProperty.parse(names[i]).ordinal());
        var root=new AnimationAssembly.Part("root","root",-1,0,2,3,1,2,90,2,3,.5f,8,8,true);
        var child=new AnimationAssembly.Part("child","child",0,1,1,2,0,0,0,1,1,.5f,2,2,false);
        var pose=new AnimationPose(new AnimationAssembly("legacy",new AnimationAssembly.Part[]{root,child}));
        point(pose,1,1,1,0,-7,-1,0);
        near(.25,pose.opacity(1));near(0,pose.a(1));near(-3,pose.b(1));near(-2,pose.c(1));
    }
    @Test void mixedHierarchyAndSharedDefinitions() throws Exception{
        var d=prism();
        var a=assembly(d,"""
            {"id":"root","sprite":"root","width":8,"height":8,"x":2,"y":3,"z":4,"rotationZ":90,"scaleX":2,"scaleY":3,"scaleZ":4,"mirrorX":true,"opacity":0.5},
            {"id":"shaft","kind":"prism","definition":"driveshaft-prism","parent":"root","x":1,"y":2,"z":3,"rotationX":90,"opacity":0.5},
            {"id":"child","sprite":"child","width":2,"height":2,"parent":"shaft","y":1},
            {"id":"other","kind":"prism","definition":"driveshaft-prism","parent":"shaft","y":2}
            """);
        assertSame(d,a.part(1).prism);assertSame(a.part(1).prism,a.part(3).prism);
        var p=new AnimationPose(a);
        point(p,1,0,0,0,-4,1,16);point(p,1,0,1,0,-4,1,20);
        point(p,2,0,0,0,-4,1,20);point(p,3,0,0,0,-4,1,24);
        near(.25,p.opacity(3));
        var math=new Part3DMath();
        assertTrue(math.transformAffine(d,affine(p,1,0)));assertTrue(math.reflected());
        assertTrue(math.visible(Side.positiveY));
        p.set(0,visibility,0);p.resolve();near(0,p.opacity(3));
        p.set(0,scaleZ,0);p.resolve();assertFalse(math.transformAffine(d,affine(p,1,0)));
    }
    @Test void definitionRestPivotAndWorldConversion() throws Exception{
        var old=prism();var faces=new ArrayList<Face>();for(Side side:Side.values())faces.add(old.face(side));
        var d=new Part3DDefinition(old.id,4,old.dimensions,new Vec(4,8,12),new Vec(45,25,80),
            new Vec(2,3,4),new Vec(2,.5,1.2),true,.01,.8,old.outline,old.shading,faces);
        var a=assembly(d,"{\"id\":\"shaft\",\"kind\":\"prism\",\"definition\":\"driveshaft-prism\"}");
        var p=new AnimationPose(a);var original=new Part3DMath();var unified=new Part3DMath();
        for(int rotation=0;rotation<360;rotation+=90){
            original.transform(new Part3DInstance(d),0,0,rotation);
            assertTrue(unified.transformAffine(d,affine(p,0,rotation)));
            for(int i=0;i<8;i++){near(original.x(i),unified.x(i));near(original.y(i),unified.y(i));near(original.z(i),unified.z(i));}
            for(Side side:Side.values()){near(original.facing(side),unified.facing(side));assertEquals(original.visible(side),unified.visible(side));}
        }
        near(.8,p.opacity(0));near(.01,p.get(0,layerOffset));
    }
    @Test void generalAffineNormalsAndReflection() throws Exception{
        var d=prism();var m=new Part3DMath();
        float[] a={-2,0,1,0,0,3,0,0,0,0,1,0};
        assertTrue(m.transformAffine(d,a));assertTrue(m.reflected());
        near(1/Math.sqrt(2),m.facing(Side.positiveX));near(1,m.facing(Side.positiveZ));
        assertFalse(m.visible(Side.negativeX));assertTrue(m.visible(Side.positiveZ));
        a[10]=0;assertFalse(m.transformAffine(d,a));assertFalse(m.visible(Side.positiveZ));
    }
    @Test void driveshaftMatchesStandaloneAllOrientations() throws Exception{
        var d=prism();var a=driveshaft(d);var c=new AnimationController(controller(a));
        assertEquals(new Vec(28,28,28),d.dimensions);
        assertEquals(-1,a.part(0).parent);assertEquals(-1,a.part(1).parent);
        near(.01,c.pose.get(0,layerOffset));near(.02,c.pose.get(1,layerOffset));near(8,a.part(1).width);
        var standalone=new Part3DInstance(d);var m=new Part3DMath();var n=new Part3DMath();
        for(int frame=0;frame<120;frame+=7){
            double angle=c.pose.rotation(0,rotationX);standalone.setRotationX(angle);
            for(int rotation=0;rotation<360;rotation+=90){
                m.transform(standalone,0,0,rotation);assertTrue(n.transformAffine(d,affine(c.pose,0,rotation)));
                for(int i=0;i<8;i++){near(m.x(i),n.x(i));near(m.y(i),n.y(i));near(m.z(i),n.z(i));}
                for(Side side:Side.values())near(m.facing(side),n.facing(side));
                near(0,c.pose.rotation(1,rotationX));
            }
            c.advance(7);
        }
    }
    @Test void rpmModesAndIndependentInstances() throws Exception{
        var def=controller(driveshaft(prism()));var a=new AnimationController(def);var b=new AnimationController(def);
        a.advance(60);near(180,a.pose.rotation(0,rotationX));near(0,b.pose.rotation(0,rotationX));
        b.parameters.set("rpm",60);b.advance(60);near(360,b.pose.rotation(0,rotationX));
        a.parameters.set("rpm",-30);a.advance(30);near(90,a.pose.rotation(0,rotationX));
        a.parameters.set("rpm",0);a.advance(50);near(90,a.pose.rotation(0,rotationX));
        a.parameters.set("rpm",30);a.advance(10);near(120,a.pose.rotation(0,rotationX));
        double phase=1_000_000_000_000.25;
        assertTrue(a.setExternalPhase("spin",0,phase));assertTrue(b.setExternalPhase("spin",0,phase));
        a.advance(60);b.advance(0);assertEquals(phase,a.pose.rotation(0,rotationX),0);
        assertEquals(a.pose.matrix(0,1,1),b.pose.matrix(0,1,1),0);
        assertFalse(a.setExternalPhase("spin",0,Double.NaN));assertEquals(phase,a.pose.rotation(0,rotationX),0);
        a.resumeIntegrated("spin",0);a.advance(1);assertEquals(phase+3,a.pose.rotation(0,rotationX),0);
        var c=new AnimationController(def);var d=new AnimationController(def);
        c.advance(60);for(int i=0;i<60;i++)d.advance(1);near(c.pose.rotation(0,rotationX),d.pose.rotation(0,rotationX));
        d.advance(0);near(180,d.pose.rotation(0,rotationX));
    }
    @Test void timelineAliasesAndDoublePrecision() throws Exception{
        var a=driveshaft(prism());
        String clip="""
            {"schemaVersion":3,"type":"clip","id":"spin","assembly":"driveshaft-assembly","durationFrames":10,"fps":60,"tracks":[
            {"part":"shaft","property":"rotationX","keys":[[0,1000000000000],[10,1000000000010]]},
            {"part":"shaft","property":"rotationY","keys":[[0,0],[10,90]]},
            {"part":"shaft","property":"rotationZ","keys":[[0,0],[10,720]]}]}
            """;
        var p=new AnimationPose(a);p.sample(AnimationAssetLoader.parseClip(clip,"spin",a),5);
        assertEquals(1000000000005d,p.rotation(0,rotationX),0);near(45,p.rotation(0,rotationY));near(360,p.rotation(0));
        assertSame(rotation,AnimationProperty.parse("rotationZ"));
        String dupe=clip.replace("\"rotationY\"","\"rotation\"");
        assertThrows(IllegalArgumentException.class,()->AnimationAssetLoader.parseClip(dupe,"duplicate",a));
        assertThrows(IllegalArgumentException.class,()->AnimationAssetLoader.parseClip(clip.replace("rotationY","textureBlend"),"invalid",a));
    }
    @Test void spatialLayerTransitionWithIndependentMotion() throws Exception{
        var a=driveshaft(prism());
        var motion=new ProceduralMotion.Definition(0,rotationX,ProceduralMotion.Kind.rotation,null,1,1,0,0,180,0,0,0,1);
        var t1=new AnimationClip.Track(0,rotationY,AnimationClip.Interpolation.linear,new float[]{0,10},new float[]{0,0});
        var t2=new AnimationClip.Track(0,rotationY,AnimationClip.Interpolation.linear,new float[]{0,10},new float[]{720,720});
        var tx=new AnimationClip.Track(0,x,AnimationClip.Interpolation.linear,new float[]{0,10},new float[]{0,10});
        var z=new AnimationClip.Track(0,scaleZ,AnimationClip.Interpolation.linear,new float[]{0,10},new float[]{2,2});
        var first=new AnimationClip("first",a.id,10,60,1,false,new AnimationClip.Track[]{t1,tx});
        var second=new AnimationClip("second",a.id,10,60,1,false,new AnimationClip.Track[]{t2,tx});
        var additive=new AnimationClip("scale",a.id,10,60,1,false,new AnimationClip.Track[]{z});
        boolean[] mask=new boolean[a.size()*AnimationPose.stride];Arrays.fill(mask,true);
        var l=new AnimationLayer.Definition(a,"timeline",0,AnimationLayer.Blend.override,1,true,mask,new AnimationClip[]{first,second},"first",null,new ProceduralMotion.Definition[0]);
        var spin=new AnimationLayer.Definition(a,"spin",1,AnimationLayer.Blend.override,1,true,mask,new AnimationClip[0],null,null,new ProceduralMotion.Definition[]{motion});
        var add=new AnimationLayer.Definition(a,"add",2,AnimationLayer.Blend.additive,.5f,true,mask,new AnimationClip[]{additive},"scale",null,new ProceduralMotion.Definition[0]);
        var c=new AnimationController(new AnimationController.Definition("mixed-controller",a,new AnimationParameters.Definition(new String[0],new float[0]),
            new AnimationLayer.Definition[]{l,spin,add},new AnimationController.State[0],null));
        c.advance(2);c.layer("timeline").transition("second",10,new AnimationCurve(AnimationClip.Interpolation.linear));c.advance(5);
        near(360,c.pose.rotation(0,rotationY));near(21,c.pose.rotation(0,rotationX));near(3.5,c.pose.get(0,x));near(1.5,c.pose.get(0,scaleZ));
    }
    @Test void persistenceVersionAndExternalMode() throws Exception{
        var def=controller(driveshaft(prism()));var c=new AnimationController(def);
        c.setExternalPhase("spin",0,1000000000000.25);
        var bytes=new ByteArrayOutputStream();var out=new Writes(new DataOutputStream(bytes));c.write(out);out.i(12345);
        var in=new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var restored=AnimationController.read(def,in);assertEquals(12345,in.i());
        restored.advance(60);assertEquals(1000000000000.25,restored.pose.rotation(0,rotationX),0);assertTrue(restored.layer("spin").motion(0).external());
        bytes.reset();
        var oldBytes=new ByteArrayOutputStream();var old=new Writes(new DataOutputStream(oldBytes));
        old.i(1);old.str(def.id);old.str(def.assembly.id);old.i(0);old.str("");old.i(1);old.str("spin");
        old.f(1);old.bool(true);old.str("");old.f(0);old.b(1);old.f(1);old.bool(false);
        old.bool(false);old.i(1);old.d(180);old.d(0);old.f(180);old.f(180);old.bool(true);
        byte[] payload=oldBytes.toByteArray();out.i(payload.length);out.b(payload);out.i(6789);
        in=new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var fallback=AnimationController.read(def,in);near(0,fallback.pose.rotation(0,rotationX));assertEquals(6789,in.i());
    }
    @Test void invalidMixedDefinitions() throws Exception{
        var d=prism();
        assertThrows(IllegalArgumentException.class,()->assembly(d,"{\"id\":\"p\",\"kind\":\"prism\",\"definition\":\"missing\"}"));
        assertThrows(IllegalArgumentException.class,()->assembly(d,"{\"id\":\"p\",\"kind\":\"prism\",\"definition\":\"driveshaft-prism\",\"parent\":\"p\"}"));
        assertThrows(IllegalArgumentException.class,()->assembly(d,"{\"id\":\"p\",\"kind\":\"prism\",\"definition\":\"driveshaft-prism\",\"textureTarget\":\"invalid\"}"));
    }
    @Test void representativeCpuWorkloads() throws Exception{
        var d=prism();var def=controller(driveshaft(d));var m=new Part3DMath();
        Side[] sides=Side.values();
        for(int count:new int[]{100,500,1000,5000}){
            var instances=new AnimationController[count];
            for(int i=0;i<count;i++){
                instances[i]=new AnimationController(def);
                instances[i].setExternalPhase("spin",0,(i*17)%360);
                instances[i].resumeIntegrated("spin",0);
            }
            for(int warm=0;warm<10;warm++)for(var c:instances)c.advance(1);
            long start=System.nanoTime();
            for(int round=0;round<20;round++)for(var c:instances)c.advance(1);
            long advance=System.nanoTime()-start;
            float[] matrix=new float[12];start=System.nanoTime();
            int faces=0;
            for(int round=0;round<20;round++)for(var c:instances){
                for(int row=0;row<3;row++)for(int col=0;col<4;col++)matrix[row*4+col]=c.pose.matrix(0,row,col);
                assertTrue(m.transformAffine(d,matrix));
                for(Side side:sides)if(m.visible(side))faces++;
            }
            long geometry=System.nanoTime()-start;
            var standalone=new Part3DInstance[count];
            for(int i=0;i<count;i++){
                standalone[i]=new Part3DInstance(d);
                standalone[i].setRotationX(instances[i].pose.rotation(0,rotationX));
            }
            start=System.nanoTime();int standaloneFaces=0;
            for(int round=0;round<20;round++)for(var part:standalone){
                m.transform(part,0,0,0);
                for(Side side:sides)if(m.visible(side))standaloneFaces++;
            }
            long oldGeometry=System.nanoTime()-start;
            assertEquals(standaloneFaces,faces);
            System.out.printf(java.util.Locale.ROOT,"PARTS3D CPU %d instances: controller %.3f ms/frame, affine geometry %.3f ms/frame, standalone geometry %.3f ms/frame, %d visible faces/frame%n",
                count,advance/20e6,geometry/20e6,oldGeometry/20e6,faces/20);
        }
    }
}
