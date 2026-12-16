//--- STUFF ---
//verify phase two asset parsing easing and clock boundaries
//verify sparse layer blending masks transitions and event delivery
//verify gameplay bindings procedural motion and controller persistence
//measure a headless many instance runtime workload

package yugen.graphics.animation;

import org.junit.jupiter.api.Test;
import arc.util.io.Reads;
import arc.util.io.Writes;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class AnimationPhase2Test{
    static final AnimationCurve linear=new AnimationCurve(AnimationClip.Interpolation.linear);
    static final float eps=0.0003f;

    private static String asset(String filename){
        try{return Files.readString(Path.of("tests", "fixtures", "animations",filename));}
        catch(IOException e){throw new RuntimeException(e);}
    }

    private static AnimationAssembly assembly(){
        return AnimationAssetLoader.parseAssembly(asset("test-turret.assembly.json"),"test-turret.assembly.json");
    }

    private static AnimationController.Definition definition(AnimationAssembly rig){
        return ControllerAssetLoader.parse(asset("test-turret.controller.json"),"test-turret.controller.json",rig,
            new AnimationParameters.Definition(new String[]{"aim","reload","recoil","shooting"},new float[]{90,0,0,0}),AnimationPhase2Test::asset);
    }

    private static AnimationClip simple(AnimationAssembly rig,String id,AnimationClip.LoopMode loop,
                                      AnimationClip.Track... tracks){
        return new AnimationClip(id,rig.id,10,60,1,loop,tracks,new AnimationClip.Event[0]);
    }

    private static AnimationClip.Track track(int part,AnimationProperty property,float from,float to){
        return new AnimationClip.Track(part,property,AnimationClip.Interpolation.linear,new float[]{0,10},new float[]{from,to});
    }

    private static AnimationLayer.Definition layer(AnimationAssembly rig,String id,int priority,AnimationLayer.Blend blend,
                                                   float weight,boolean[] mask,AnimationClip... clips){
        return new AnimationLayer.Definition(rig,id,priority,blend,weight,true,mask,clips,clips[0].id,null,new ProceduralMotion.Definition[0]);
    }

    private static boolean[] all(AnimationAssembly rig){
        boolean[] result=new boolean[rig.size()*AnimationPose.stride];Arrays.fill(result,true);return result;
    }

    private static AnimationController controller(AnimationAssembly rig,AnimationLayer.Definition... layers){
        return new AnimationController(new AnimationController.Definition("test",rig,
            new AnimationParameters.Definition(new String[0],new float[0]),layers,new AnimationController.State[0],null));
    }

    @Test void easeModesAndBezierTimeInversion(){
        assertEquals(0.25f,new AnimationCurve(AnimationClip.Interpolation.easeIn).evaluate(.5f),eps);
        assertEquals(0.75f,new AnimationCurve(AnimationClip.Interpolation.easeOut).evaluate(.5f),eps);
        assertEquals(.125f,new AnimationCurve(AnimationClip.Interpolation.easeInOut).evaluate(.25f),eps);
        AnimationCurve c=new AnimationCurve(AnimationClip.Interpolation.bezier,.1f,0f,.4f,1f);
        assertEquals(.5f,c.evaluate(.3125f),eps);
        assertThrows(IllegalArgumentException.class,()->new AnimationCurve(AnimationClip.Interpolation.bezier,.9f,0,.1f,1));
    }

    @Test void perSegmentCurvesAndUnwrappedRotation(){
        AnimationClip.Track segmented=new AnimationClip.Track(0,AnimationProperty.x,AnimationClip.Interpolation.linear,
            new float[]{0,10,20},new float[]{0,10,20},
            new AnimationCurve[]{new AnimationCurve(AnimationClip.Interpolation.step),new AnimationCurve(AnimationClip.Interpolation.easeIn)},AnimationClip.RotationMode.direct);
        assertEquals(0,segmented.sample(5),eps);
        assertEquals(12.5f,segmented.sample(15),eps);
        AnimationClip.Track shortest=new AnimationClip.Track(0,AnimationProperty.rotation,AnimationClip.Interpolation.linear,
            new float[]{0,10},new float[]{350,10},null,AnimationClip.RotationMode.shortest);
        assertEquals(360,shortest.sample(5),eps);
        assertEquals(370,shortest.sample(10),eps);
        AnimationClip.Track spin=new AnimationClip.Track(0,AnimationProperty.rotation,AnimationClip.Interpolation.linear,
            new float[]{0,10},new float[]{0,720},null,AnimationClip.RotationMode.continuous);
        assertEquals(360,spin.sample(5),eps);
        assertEquals(720,spin.sample(10),eps);
    }

    @Test void arbitrarySamplingPauseResumeAndSpeed(){
        AnimationAssembly rig=assembly();int p=rig.index("body");
        AnimationClip clip=simple(rig,"move",AnimationClip.LoopMode.once,track(p,AnimationProperty.rotation,0,90));
        AnimationPlayer player=new AnimationPlayer(rig);player.play(clip,0,true);
        player.speed(2);player.advance(2);
        assertEquals(.4f,player.progress(),eps);
        player.pause();player.advance(100);assertEquals(.4f,player.progress(),eps);
        AnimationPose sample=new AnimationPose(rig);player.sampleAt(8,sample);
        assertEquals(72,sample.get(p,AnimationProperty.rotation),eps);
        assertEquals(.4f,player.progress(),eps);
        player.resume();player.advance(3);assertEquals(1,player.progress(),eps);assertFalse(player.playing());
        player.reverse();player.advance(2);assertEquals(.6f,player.progress(),eps);
    }

    @Test void loopsPingPongAndLargeDelta(){
        AnimationAssembly rig=assembly();AnimationPlayer player=new AnimationPlayer(rig);
        player.play(simple(rig,"ping",AnimationClip.LoopMode.pingPong),0,true);
        player.advance(12);assertEquals(.8f,player.progress(),eps);assertEquals(-1,player.direction());
        player.advance(8);assertEquals(0f,player.progress(),eps);assertEquals(1,player.direction());
        player.advance(1000007);assertEquals(.7f,player.progress(),eps);assertEquals(1,player.direction());
        player.play(simple(rig,"loop",AnimationClip.LoopMode.loop),0,true);
        player.advance(1000004);assertEquals(.4f,player.progress(),eps);
        player.reverse();player.advance(14);assertEquals(1,player.progress(),eps);
    }

    @Test void crossingEventsForwardReverseWrapAndPause(){
        AnimationAssembly rig=assembly();
        AnimationClip.Event[] events={new AnimationClip.Event(0,"start",true),new AnimationClip.Event(5,"mid",true),
            new AnimationClip.Event(5,"forwardOnly",false),new AnimationClip.Event(10,"end",true)};
        AnimationClip clip=new AnimationClip("events",rig.id,10,60,1,AnimationClip.LoopMode.loop,new AnimationClip.Track[0],events);
        AnimationPlayer player=new AnimationPlayer(rig);List<String> seen=new ArrayList<>();player.events(e->seen.add(e.id));
        player.play(clip,0,true);player.advance(5);assertEquals(List.of("mid","forwardOnly"),seen);
        player.pause();player.advance(100);assertEquals(2,seen.size());
        player.resume();player.advance(5);assertEquals(List.of("mid","forwardOnly","end","start"),seen);
        player.seek(.8f);assertEquals(4,seen.size());
        player.reverse();player.advance(8);
        assertEquals(List.of("mid","forwardOnly","end","start","mid","start","end"),seen);
        seen.clear();player.advance(1000000);assertTrue(seen.size()<=256);assertEquals(1,player.skippedBoundaries());
    }

    @Test void pingPongEndpointEventsAreNotDuplicated(){
        AnimationAssembly rig=assembly();
        AnimationClip clip=new AnimationClip("ping",rig.id,10,60,1,AnimationClip.LoopMode.pingPong,new AnimationClip.Track[0],
            new AnimationClip.Event[]{new AnimationClip.Event(10,"top",true),new AnimationClip.Event(0,"bottom",true)});
        AnimationPlayer p=new AnimationPlayer(rig);List<String> events=new ArrayList<>();p.events(e->events.add(e.id));
        p.play(clip,0,true);p.advance(20);
        assertEquals(List.of("top","bottom"),events);
        p.advance(0);assertEquals(2,events.size());
    }

    @Test void overrideAdditiveMasksAndHierarchy(){
        AnimationAssembly rig=assembly();int body=rig.index("body"),barrel=rig.index("barrel");
        AnimationClip base=simple(rig,"base",AnimationClip.LoopMode.once,track(body,AnimationProperty.rotation,90,90),
            track(barrel,AnimationProperty.x,10,10),track(barrel,AnimationProperty.scaleX,2,2));
        AnimationClip high=simple(rig,"high",AnimationClip.LoopMode.once,track(barrel,AnimationProperty.x,20,20),
            track(body,AnimationProperty.rotation,0,0));
        AnimationClip add=simple(rig,"add",AnimationClip.LoopMode.once,track(barrel,AnimationProperty.x,7,7),
            track(barrel,AnimationProperty.scaleX,1.5f,1.5f));
        boolean[] mask=new boolean[rig.size()*AnimationPose.stride];mask[barrel*AnimationPose.stride+AnimationProperty.x.ordinal()]=true;
        AnimationController c=controller(rig,layer(rig,"add",0,AnimationLayer.Blend.additive,1,all(rig),add),
            layer(rig,"high",20,AnimationLayer.Blend.override,.5f,mask,high),layer(rig,"base",0,AnimationLayer.Blend.override,1,all(rig),base));
        assertEquals(17,c.pose.get(barrel,AnimationProperty.x),eps);
        assertEquals(3,c.pose.get(barrel,AnimationProperty.scaleX),eps);
        assertEquals(90,c.pose.get(body,AnimationProperty.rotation),eps);
        assertEquals(0,c.pose.x(barrel),eps);assertEquals(17,c.pose.y(barrel),eps);
        c.layer("high").weight(0);c.advance(0);assertEquals(12,c.pose.get(barrel,AnimationProperty.x),eps);
    }

    @Test void crossfadeMissingTracksAndRapidInterruptions(){
        AnimationAssembly rig=assembly();int body=rig.index("body"),barrel=rig.index("barrel");
        AnimationClip base=simple(rig,"base",AnimationClip.LoopMode.once,track(barrel,AnimationProperty.x,8,8));
        AnimationClip a=simple(rig,"a",AnimationClip.LoopMode.once,track(barrel,AnimationProperty.x,18,18));
        AnimationClip b=simple(rig,"b",AnimationClip.LoopMode.once,track(body,AnimationProperty.rotation,80,80));
        AnimationClip additive=simple(rig,"offset",AnimationClip.LoopMode.once,track(barrel,AnimationProperty.x,7,7));
        AnimationController c=controller(rig,layer(rig,"base",0,AnimationLayer.Blend.override,1,all(rig),base),
            layer(rig,"switch",1,AnimationLayer.Blend.override,1,all(rig),a,b),
            layer(rig,"add",0,AnimationLayer.Blend.additive,1,all(rig),additive));
        AnimationLayer l=c.layer("switch");
        l.transition("b",10,linear);c.advance(5);
        assertEquals(15,c.pose.get(barrel,AnimationProperty.x),eps);
        assertEquals(40,c.pose.get(body,AnimationProperty.rotation),eps);
        for(int i=0;i<30;i++){
            float before=c.pose.get(barrel,AnimationProperty.x);
            l.transition(i%2==0?"a":"b",10,linear);c.advance(0);
            assertEquals(before,c.pose.get(barrel,AnimationProperty.x),eps);
        }
        l.transition("b",10,linear);c.advance(10);
        assertEquals(10,c.pose.get(barrel,AnimationProperty.x),eps);
        l.transition("a",10,linear);l.cancelTransition();c.advance(0);
        assertEquals(20,c.pose.get(barrel,AnimationProperty.x),eps);
    }

    @Test void parameterMappingAndSmoothing(){
        AnimationParameters p=new AnimationParameters(new AnimationParameters.Definition(new String[]{"p"},new float[]{0}));
        ParameterMapping map=new ParameterMapping(0,0,10,0,100,true,true,2,3,linear);
        p.set(0,2.5f);assertEquals(153,map.map(p),eps);
        ProceduralMotion motion=new ProceduralMotion(new ProceduralMotion.Definition(0,AnimationProperty.x,ProceduralMotion.Kind.binding,
            new ParameterMapping(0,0,10,0,10,true,false,1,0,linear),1,1,0,0,0,0,0,2,1));
        p.set(0,0);motion.advance(p,0);p.set(0,10);
        assertEquals((float)(10*(1-Math.exp(-2))),motion.advance(p,60),eps);
        ProceduralMotion sine=new ProceduralMotion(new ProceduralMotion.Definition(0,AnimationProperty.x,ProceduralMotion.Kind.sine,
            null,3,1,0,2,0,0,0,0,1));
        assertEquals(5,sine.advance(p,15),eps);
    }

    @Test void turretSimultaneousLayersAndProgress(){
        AnimationAssembly rig=assembly();AnimationController c=new AnimationController(definition(rig));
        int body=rig.index("body"),barrel=rig.index("barrel"),indicator=rig.index("indicator"),rotor=rig.index("rotor"),left=rig.index("left");
        c.parameters.set("aim",45);c.parameters.set("reload",.5f);c.parameters.set("recoil",1);c.parameters.set("shooting",1);
        List<String> events=new ArrayList<>();c.events(e->events.add(e.id));
        c.request("deployed");c.advance(20);
        assertEquals(45,c.pose.get(body,AnimationProperty.rotation),eps);
        assertEquals(2,c.pose.get(barrel,AnimationProperty.x),eps);
        assertEquals(.525f,c.pose.get(indicator,AnimationProperty.scaleX),eps);
        assertTrue(c.pose.get(rotor,AnimationProperty.rotation)>0);
        float panel=c.pose.get(left,AnimationProperty.rotation);
        float angle=c.pose.get(rotor,AnimationProperty.rotation);
        c.request("retracted");c.advance(0);assertEquals(panel,c.pose.get(left,AnimationProperty.rotation),eps);
        assertEquals(angle,c.pose.get(rotor,AnimationProperty.rotation),eps);
        c.request("deployed");c.advance(20);c.advance(15);assertEquals(List.of("deploySteam"),events);
        c.parameters.set("shooting",0);float velocity=c.layer("rotor").motion(0).velocity();
        c.advance(10);assertTrue(c.layer("rotor").motion(0).velocity()<velocity);
        assertTrue(c.pose.get(rotor,AnimationProperty.rotation)>angle);
    }

    @Test void rotorAccelerationIsDeltaAwareAndIndependent(){
        AnimationAssembly rig=assembly();AnimationController.Definition d=definition(rig);
        AnimationController a=new AnimationController(d),b=new AnimationController(d),idle=new AnimationController(d);
        a.parameters.set("shooting",1);b.parameters.set("shooting",1);
        for(int i=0;i<60;i++)a.advance(1);
        b.advance(60);idle.advance(60);
        assertEquals(a.layer("rotor").motion(0).angle(),b.layer("rotor").motion(0).angle(),.001);
        assertEquals(0,idle.layer("rotor").motion(0).angle(),eps);
        assertEquals(540,a.layer("rotor").motion(0).velocity(),eps);
    }

    @Test void controllerSaveRestoresTransitionAndProceduralState(){
        AnimationAssembly rig=assembly();AnimationController.Definition d=definition(rig);
        AnimationController a=new AnimationController(d);a.parameters.set("shooting",1);a.parameters.set("aim",120);
        a.request("deployed");a.advance(18);a.request("retracted");a.advance(4);
        ByteArrayOutputStream out=new ByteArrayOutputStream();a.write(new Writes(new DataOutputStream(out)));
        AnimationController b=AnimationController.read(d,new Reads(new DataInputStream(new ByteArrayInputStream(out.toByteArray()))));
        b.parameters.set("shooting",1);b.parameters.set("aim",120);b.advance(0);
        assertEquals(a.state(),b.state());assertTrue(b.layer("deploy").transitioning());
        assertEquals(a.layer("deploy").player.progress(),b.layer("deploy").player.progress(),eps);
        assertEquals(a.layer("rotor").motion(0).angle(),b.layer("rotor").motion(0).angle(),eps);
        a.advance(15);b.advance(15);
        for(int i=0;i<rig.size();i++)for(AnimationProperty p:AnimationProperty.values())assertEquals(a.pose.get(i,p),b.pose.get(i,p),eps);
    }

    @Test void invalidControllerAndClipAssetsRejected(){
        AnimationAssembly rig=assembly();String source=asset("test-turret.controller.json");
        AnimationParameters.Definition params=definition(rig).parameters;
        assertThrows(IllegalArgumentException.class,()->ControllerAssetLoader.parse(source.replace("\"aim\"", "\"unknown\""),"bad.json",rig,params,AnimationPhase2Test::asset));
        assertThrows(IllegalArgumentException.class,()->ControllerAssetLoader.parse(source.replace("\"override\"", "\"bogus\""),"bad.json",rig,params,AnimationPhase2Test::asset));
        assertThrows(IllegalArgumentException.class,()->ControllerAssetLoader.parse(source.replace("\"initialState\": \"stowed\"", "\"initialState\": \"missing\""),"bad.json",rig,params,AnimationPhase2Test::asset));
        assertThrows(IllegalArgumentException.class,()->ControllerAssetLoader.parse(source.replace("\"weight\": 0.7", "\"weight\": 2"),"bad.json",rig,params,AnimationPhase2Test::asset));
        String clip=asset("test-turret-deploy.clip.json");
        assertThrows(IllegalArgumentException.class,()->AnimationAssetLoader.parseClip(clip.replace("\"schemaVersion\": 2", "\"schemaVersion\": 1"),"bad.json",rig));
        assertThrows(IllegalArgumentException.class,()->AnimationAssetLoader.parseClip(clip.replace("\"frame\": 30", "\"frame\": 1000"),"bad.json",rig));
    }

    @Test void visibilityInheritedThroughHierarchy(){
        AnimationAssembly rig=assembly();int body=rig.index("body"),barrel=rig.index("barrel");
        AnimationPose pose=new AnimationPose(rig);
        pose.sample(simple(rig,"hide",AnimationClip.LoopMode.once,track(body,AnimationProperty.visibility,1,0)),10);
        assertEquals(0,pose.opacity(body),eps);assertEquals(0,pose.opacity(barrel),eps);
    }

    @Test void manyControllerInstances(){
        AnimationAssembly rig=assembly();AnimationController.Definition d=definition(rig);
        AnimationController[] controllers=new AnimationController[256];
        for(int i=0;i<controllers.length;i++){controllers[i]=new AnimationController(d);controllers[i].request("deployed");controllers[i].parameters.set("shooting",i%2);}
        long start=System.nanoTime();
        for(int tick=0;tick<600;tick++)for(AnimationController c:controllers)c.advance(1);
        double ms=(System.nanoTime()-start)/1e6;
        System.out.printf("phase2 workload: %d controllers, 600 ticks, %.2f ms total, %.3f ms per tick%n",controllers.length,ms,ms/600);
        assertEquals(0,controllers[0].layer("rotor").motion(0).angle(),eps);
        assertTrue(controllers[1].layer("rotor").motion(0).angle()>1000);
        assertNotSame(controllers[0].pose,controllers[1].pose);
    }

    private static AnimationController eventController(AnimationAssembly rig,AnimationLayer.TransitionEvents policy){
        AnimationClip a=new AnimationClip("a",rig.id,20,60,1,AnimationClip.LoopMode.once,new AnimationClip.Track[0],
            new AnimationClip.Event[]{new AnimationClip.Event(1,"before",false),new AnimationClip.Event(8,"outgoing",false)});
        AnimationClip b=new AnimationClip("b",rig.id,20,60,1,AnimationClip.LoopMode.once,new AnimationClip.Track[0],
            new AnimationClip.Event[]{new AnimationClip.Event(2,"early",false),new AnimationClip.Event(5,"boundary",false),
                new AnimationClip.Event(6,"after",false),new AnimationClip.Event(19,"late",false)});
        return controller(rig,new AnimationLayer.Definition(rig,"events",0,AnimationLayer.Blend.override,1,true,
            all(rig),new AnimationClip[]{a,b},"a",null,new ProceduralMotion.Definition[0],policy));
    }

    @Test void transitionEventsAreSubdivisionIndependent(){
        AnimationAssembly rig=assembly();
        for(AnimationLayer.TransitionEvents policy:AnimationLayer.TransitionEvents.values()){
            List<String> coarse=new ArrayList<>(),fine=new ArrayList<>();
            for(int variant=0;variant<2;variant++){
                AnimationController c=eventController(rig,policy);
                List<String> seen=variant==0?coarse:fine;
                c.events(e->seen.add(e.id));
                c.advance(2);
                c.layer("events").transition("b",5,linear);
                if(variant==0)c.advance(1000);
                else for(int i=0;i<20;i++)c.advance(1);
                assertEquals(1,c.layer("events").player.progress(),eps);
            }
            assertEquals(coarse,fine);
            assertEquals(policy==AnimationLayer.TransitionEvents.deliver?
                List.of("before","early","boundary","after","late"):List.of("before","after","late"),coarse);
        }
    }

    @Test void interruptedTransitionDoesNotReplayOutgoingEvents(){
        AnimationAssembly rig=assembly();
        for(AnimationLayer.TransitionEvents policy:AnimationLayer.TransitionEvents.values()){
            AnimationController c=eventController(rig,policy);
            List<String> seen=new ArrayList<>();c.events(e->seen.add(e.id));
            c.layer("events").transition("b",5,linear);
            c.advance(3);
            c.layer("events").transition("a",2,linear);
            c.advance(20);
            assertEquals(policy==AnimationLayer.TransitionEvents.deliver?
                List.of("early","before","outgoing"):List.of("outgoing"),seen);
        }
    }

    @Test void longRunningRotationPreservesWeightedUnwrappedAngle(){
        AnimationAssembly rig=assembly();
        AnimationController c=new AnimationController(definition(rig));
        int rotor=rig.index("rotor");
        AnimationLayer layer=c.layer("rotor");
        layer.weight(.25f);
        ProceduralMotion motion=layer.motion(0);
        double initial=3600000000d+12d;
        motion.restore(initial,0,540,(float)initial,true);
        c.parameters.set("shooting",1);
        c.parameters.set("aim",0);
        c.advance(1);
        assertEquals(initial+9,motion.angle(),1e-6);
        assertEquals((initial+9)*.25,c.pose.rotation(rotor),1e-6);
        double theta=Math.toRadians(((initial+9)*.25)%360);
        assertEquals(Math.cos(theta),c.pose.a(rotor),eps);
        float previous=c.pose.a(rotor);
        c.advance(1);
        assertNotEquals(previous,c.pose.a(rotor));
        assertEquals(initial+18,motion.angle(),1e-6);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        c.write(new Writes(new DataOutputStream(bytes)));
        AnimationController restored=AnimationController.read(c.definition,new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
        assertEquals(c.pose.rotation(rotor),restored.pose.rotation(rotor),1e-6);
        assertEquals(c.pose.a(rotor),restored.pose.a(rotor),eps);
    }

    @Test void crossLayerStateRequestsRetainOutgoingClock(){
        AnimationAssembly rig=assembly();
        int body=rig.index("body"),barrel=rig.index("barrel");
        AnimationClip a=simple(rig,"a",AnimationClip.LoopMode.once,track(body,AnimationProperty.rotation,0,90));
        AnimationClip b=simple(rig,"b",AnimationClip.LoopMode.once,track(barrel,AnimationProperty.x,5,15));
        AnimationController c=new AnimationController(new AnimationController.Definition("states",rig,
            new AnimationParameters.Definition(new String[0],new float[0]),
            new AnimationLayer.Definition[]{layer(rig,"first",0,AnimationLayer.Blend.override,1,all(rig),a),
                layer(rig,"second",1,AnimationLayer.Blend.override,1,all(rig),b)},
            new AnimationController.State[]{new AnimationController.State("one","first","a",0,linear),
                new AnimationController.State("two","second","b",0,linear)},"one"));
        c.advance(3);c.request("two");c.advance(2);
        assertEquals("two",c.state());
        assertTrue(c.layer("first").enabled());
        assertEquals(.5f,c.layer("first").player.progress(),eps);
        assertEquals(45,c.pose.get(body,AnimationProperty.rotation),eps);
        assertEquals(7,c.pose.get(barrel,AnimationProperty.x),eps);
    }
}
