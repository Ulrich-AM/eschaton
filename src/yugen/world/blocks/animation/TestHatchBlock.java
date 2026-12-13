//--- STUFF ---
//(function loadDefinitions) initialize shared json definitions before sprite loading
//resolve the shared sprite renderer only on graphical clients
//(class TestHatchBuild) keep each hatch playback state independent
//persist gameplay target and animation position through block save data
//configure open close and replay through native mindustry networking

package yugen.world.blocks.animation;

import arc.Core;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.ui.Styles;
import mindustry.world.Block;
import yugen.graphics.animation.AnimationAssetLoader;
import yugen.graphics.animation.AnimationAssembly;
import yugen.graphics.animation.AnimationClip;
import yugen.graphics.animation.ReversibleAnimation;
import yugen.graphics.animation.SpriteAnimationRenderer;

public class TestHatchBlock extends Block{
    private AnimationAssembly assembly;
    private AnimationClip opening, closing;
    private SpriteAnimationRenderer spriteRenderer;

    public TestHatchBlock(String name){
        super(name);
        size = 3;
        solid = true;
        update = true;
        configurable = true;
        saveConfig = true;
        sync = true;
        noUpdateDisabled = true;
        canOverdrive = false;

        config(Integer.class, (TestHatchBuild build, Integer command) -> {
            if(command == 0) build.setTarget(false);
            else if(command == 1) build.setTarget(true);
            else if(command == 2) build.replay();
        });
    }

    private void loadDefinitions(){
        if(assembly != null) return;

        //mindustry calls load before init while preparing the mod sprite atlas
        //parse shared definitions before constructing a renderer that uses them
        AnimationAssembly parsed = AnimationAssetLoader.loadAssembly("test-hatch.assembly.json");
        AnimationClip openClip = AnimationAssetLoader.loadClip("test-hatch-open.clip.json", parsed);
        AnimationClip closeClip = AnimationAssetLoader.loadClip("test-hatch-close.clip.json", parsed);
        ReversibleAnimation.validatePair(parsed, openClip, closeClip);

        assembly = parsed;
        opening = openClip;
        closing = closeClip;
    }

    @Override
    public void init(){
        super.init();
        //headless hosts still need animation definitions to update building state
        loadDefinitions();
        updateClipRadius(12f);
    }

    @Override
    public void load(){
        super.load();
        loadDefinitions();
        if(Vars.headless) return;

        //regions are resolved after shared definitions exist
        spriteRenderer = new SpriteAnimationRenderer(assembly);
        region = Core.atlas.find("yugen-test-hatch-base");
    }

    public class TestHatchBuild extends Building{
        private ReversibleAnimation animator;
        private boolean openTarget;
        private float openness;
        private boolean wasPlaying;

        private void ensureAnimator(){
            if(animator != null) return;
            animator = new ReversibleAnimation(assembly, opening, closing);
            animator.restore(openTarget, openness, wasPlaying);
        }

        public void setTarget(boolean open){
            if(open == openTarget) return;
            ensureAnimator();
            animator.setTarget(open);
            openTarget = open;
            wasPlaying = animator.playing();
        }

        public void replay(){
            ensureAnimator();
            animator.replay();
            wasPlaying = animator.playing();
        }

        @Override
        public void updateTile(){
            ensureAnimator();
            animator.advance(Time.delta);
            openness = animator.fraction();
            wasPlaying = animator.playing();
        }

        @Override
        public void draw(){
            //drawing must never advance or sample the timeline
            ensureAnimator();
            if(spriteRenderer != null){
                spriteRenderer.draw(animator.pose(), x, y);
            }
        }

        @Override
        public void buildConfiguration(Table table){
            table.background(Styles.black8);
            table.margin(8f);
            table.defaults().pad(3f);
            table.button("Open", () -> configure(1)).size(90f, 42f);
            table.button("Close", () -> configure(0)).size(90f, 42f);
            table.row();
            table.button("Replay", () -> configure(2)).colspan(2).width(184f).height(36f);
        }

        @Override
        public Integer config(){
            return openTarget ? 1 : 0;
        }

        @Override
        public byte version(){
            return 1;
        }

        @Override
        public void write(Writes write){
            super.write(write);
            write.bool(openTarget);
            write.f(animator == null ? openness : animator.fraction());
            write.bool(animator == null ? wasPlaying : animator.playing());
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);
            if(revision >= 1){
                openTarget = read.bool();
                openness = read.f();
                wasPlaying = read.bool();
            }else{
                openTarget = false;
                openness = 0f;
                wasPlaying = false;
            }

            //the next update reconstructs this building's independent timeline state
            animator = null;
        }
    }
}
