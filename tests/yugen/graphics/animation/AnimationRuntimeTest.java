package yugen.graphics.animation;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

public class AnimationRuntimeTest{
    private String asset(String name) throws Exception{
        return Files.readString(Path.of("tests", "fixtures", "animations", name));
    }

    private AnimationAssembly assembly() throws Exception{
        return AnimationAssetLoader.parseAssembly(asset("test-hatch.assembly.json"), "test-hatch.assembly.json");
    }

    private AnimationClip clip(AnimationAssembly assembly, String filename) throws Exception{
        return AnimationAssetLoader.parseClip(asset(filename), filename, assembly);
    }

    @Test
    void parsesPackagedAnimationAndInterpolates() throws Exception{
        AnimationAssembly rig = assembly();
        AnimationClip open = clip(rig, "test-hatch-open.clip.json");
        AnimationPose pose = new AnimationPose(rig);
        int hatch = rig.index("hatch");

        pose.sample(open, 0f);
        assertEquals(0f, pose.get(hatch, AnimationProperty.rotation), 0.0001f);
        pose.sample(open, 18f);
        assertEquals(55f, pose.get(hatch, AnimationProperty.rotation), 0.0001f);
        pose.sample(open, 36f);
        assertEquals(110f, pose.get(hatch, AnimationProperty.rotation), 0.0001f);
        assertEquals(36f, open.durationTicks(), 0.0001f);
    }

    @Test
    void stepAndLinearInterpolationWork(){
        AnimationClip.Track stepped = new AnimationClip.Track(0, AnimationProperty.x,
            AnimationClip.Interpolation.step, new float[]{0f, 10f}, new float[]{0f, 100f});
        AnimationClip.Track linear = new AnimationClip.Track(0, AnimationProperty.x,
            AnimationClip.Interpolation.linear, new float[]{0f, 10f}, new float[]{0f, 100f});
        assertEquals(0f, stepped.sample(5f));
        assertEquals(50f, linear.sample(5f));
        assertEquals(100f, stepped.sample(10f));
    }

    @Test
    void hierarchicalTransformsAndHingeStayStable() throws Exception{
        AnimationAssembly rig = assembly();
        AnimationClip open = clip(rig, "test-hatch-open.clip.json");
        AnimationPose pose = new AnimationPose(rig);
        int hatch = rig.index("hatch");
        float[] hinge = new float[2];
        float[] corner = new float[2];

        pose.sample(open, 0f);
        pose.transformPoint(hatch, 0f, 0f, hinge);
        assertEquals(-10f, hinge[0], 0.0001f);
        assertEquals(0f, hinge[1], 0.0001f);

        pose.transformPoint(hatch, 20f, 0f, corner);
        assertEquals(10f, corner[0], 0.0001f);

        pose.sample(open, 36f);
        float[] after = new float[2];
        pose.transformPoint(hatch, 0f, 0f, after);
        assertArrayEquals(hinge, after, 0.0001f);
        pose.transformPoint(hatch, 20f, 0f, corner);
        assertTrue(Math.abs(corner[1]) > 15f);
    }

    @Test
    void parentingAndMirroringComposeCorrectly(){
        AnimationAssembly.Part root = new AnimationAssembly.Part("root","root", -1, 0,
            0f,0f,0f,0f,90f,1f,1f,1f,10f,10f,false);
        AnimationAssembly.Part child = new AnimationAssembly.Part("child","child",0,1,
            4f,0f,0f,0f,0f,1f,1f,1f,10f,10f,true);
        AnimationAssembly rig = new AnimationAssembly("rig",new AnimationAssembly.Part[]{root, child});
        AnimationPose pose = new AnimationPose(rig);
        float[] out = new float[2];
        pose.transformPoint(1, 0f, 0f, out);
        assertEquals(0f,out[0],0.0001f);
        assertEquals(4f,out[1],0.0001f);
        pose.transformPoint(1, 2f, 0f, out);
        assertEquals(0f,out[0],0.0001f);
        assertEquals(2f,out[1],0.0001f);
    }

    @Test
    void playerIsIndependentAndReverseDoesNotSnap() throws Exception{
        AnimationAssembly rig = assembly();
        AnimationClip open = clip(rig, "test-hatch-open.clip.json");
        AnimationPlayer a = new AnimationPlayer(rig), b = new AnimationPlayer(rig);
        a.play(open,0f,true);
        b.play(open,0f,true);
        a.advance(12f);
        assertNotEquals(a.progress(), b.progress());
        float before = a.pose.get(rig.index("hatch"), AnimationProperty.rotation);
        a.reverse();
        assertEquals(before, a.pose.get(rig.index("hatch"),AnimationProperty.rotation), 0.0001f);
        a.advance(12f);
        assertEquals(0f, a.progress(), 0.0001f);
        assertFalse(a.playing());
        b.advance(36f);
        assertEquals(1f,b.progress(),0.0001f);
        assertFalse(b.playing());
        a.replay();
        assertTrue(a.playing());
    }

    @Test
    void reversibleClipsHandleRapidInterruptionsAndRestore() throws Exception{
        AnimationAssembly rig = assembly();
        AnimationClip open = clip(rig, "test-hatch-open.clip.json");
        AnimationClip close = clip(rig, "test-hatch-close.clip.json");
        ReversibleAnimation controller = new ReversibleAnimation(rig,open,close);

        controller.setTarget(true);
        controller.advance(13f);
        float initialAngle = controller.pose().get(rig.index("hatch"),AnimationProperty.rotation);
        float progress = controller.fraction();

        controller.setTarget(false);
        assertEquals(initialAngle, controller.pose().get(rig.index("hatch"),AnimationProperty.rotation),0.0001f);
        controller.advance(5f);
        controller.setTarget(true);
        float interrupted = controller.pose().get(rig.index("hatch"),AnimationProperty.rotation);
        controller.setTarget(false);
        controller.setTarget(true);
        assertEquals(interrupted,controller.pose().get(rig.index("hatch"),AnimationProperty.rotation),0.0001f);

        ReversibleAnimation restored = new ReversibleAnimation(rig,open,close);
        restored.restore(true,progress,true);
        assertEquals(initialAngle,restored.pose().get(rig.index("hatch"),AnimationProperty.rotation),0.0001f);
        assertTrue(restored.playing());
    }

    @Test
    void loopingSeekAndStopWork() throws Exception{
        AnimationAssembly rig = assembly();
        AnimationClip.Track track = new AnimationClip.Track(rig.index("hatch"),AnimationProperty.x,
            AnimationClip.Interpolation.linear,new float[]{0f,30f},new float[]{-10f,10f});
        AnimationClip looping = new AnimationClip("loop",rig.id,30f,30f,1f,true,
            new AnimationClip.Track[]{track});
        AnimationPlayer player = new AnimationPlayer(rig);
        player.play(looping,0f,true);
        player.advance(90f);
        assertEquals(0.5f,player.progress(),0.0001f);
        player.seek(0.25f);
        assertEquals(0.25f,player.progress(),0.0001f);
        player.stop();
        player.advance(10f);
        assertEquals(0.25f,player.progress(),0.0001f);
    }

    @Test
    void rejectsMalformedAndIncompatibleAssets() throws Exception{
        String source = asset("test-hatch.assembly.json");
        String clipSource = asset("test-hatch-open.clip.json");
        assertThrows(IllegalArgumentException.class,
            () -> AnimationAssetLoader.parseAssembly(source.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99"),"unsupported.json"));
        assertThrows(IllegalArgumentException.class,
            () -> AnimationAssetLoader.parseAssembly(source.replace("\"id\": \"hatch\"", "\"id\": \"base\""),"duplicate.json"));
        assertThrows(IllegalArgumentException.class,
            () -> AnimationAssetLoader.parseAssembly(source.replace("\"id\": \"base\"", "\"id\": \"base\", \"parent\": \"hatch\""),"cycle.json"));
        assertThrows(IllegalArgumentException.class,
            () -> AnimationAssetLoader.parseAssembly(source.replace("\"parent\": \"base\"", "\"parent\": \"missing\""),"orphan.json"));
        assertThrows(IllegalArgumentException.class,
            () -> AnimationAssetLoader.parseAssembly(source.replace("\"sprite\": \"yugen-test-hatch-door\"", "\"sprite\": \"\""),"missing-sprite.json"));
        assertThrows(IllegalArgumentException.class,
            () -> AnimationAssetLoader.parseClip(clipSource.replace("\"part\": \"hatch\"", "\"part\": \"missing\""),"orphan-track.json",assembly()));
        assertThrows(IllegalArgumentException.class,
            () -> AnimationAssetLoader.parseClip(clipSource.replace("\"keys\": [[0, 0], [36, 110]]", "\"keys\": [[36, 0], [12, 110]]"),"unordered.json",assembly()));
    }

    @Test
    void rejectsMismatchedReverseAnimations() throws Exception{
        AnimationAssembly rig = assembly();
        AnimationClip forward = clip(rig, "test-hatch-open.clip.json");
        String mismatch = asset("test-hatch-close.clip.json").replace("[[0, 110], [36, 0]]", "[[0, 100], [36, 0]]");
        AnimationClip backward = AnimationAssetLoader.parseClip(mismatch,"mismatch.json",rig);
        assertThrows(IllegalArgumentException.class,
            () -> ReversibleAnimation.validatePair(rig,forward,backward));
    }

    @Test
    void multipleInstancesDoNotSharePlaybackState() throws Exception{
        AnimationAssembly rig = assembly();
        AnimationClip clip = clip(rig,"test-hatch-open.clip.json");
        AnimationPlayer[] players = new AnimationPlayer[128];
        for(int i = 0; i < players.length; i++){
            players[i] = new AnimationPlayer(rig);
            players[i].play(clip,0f,true);
        }

        for(int tick = 0; tick < 36; tick++){
            for(int i = 0; i < players.length; i++){
                if(i % 2 == 0) players[i].advance(1f);
            }
        }
        assertEquals(1f,players[0].progress(),0.0001f);
        assertEquals(0f,players[1].progress(),0.0001f);
        assertSame(players[0].clip(),players[1].clip());
        assertNotSame(players[0].pose,players[1].pose);
    }
}
