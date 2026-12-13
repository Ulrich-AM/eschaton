//--- STUFF ---
//register a sandbox block with a configurable hatch state
//load a shared timeline clip and shared procedural renderer
//(class AnimatedHatchBuild) maintain a distinct animation player per building
//render the 2d block and the extruded hinged panel

package yugen.world.blocks.animation;

import arc.Core;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import mindustry.content.Blocks;
import mindustry.gen.Building;
import mindustry.ui.Styles;
import mindustry.world.Block;
import yugen.graphics.animation.AnimationAssetLoader;
import yugen.graphics.animation.AnimationPlayer;
import yugen.graphics.animation.HatchRenderer;

public class AnimatedHatchBlock extends Block{
    private AnimationAssetLoader.Asset animation;
    private HatchRenderer hatchRenderer;

    public AnimatedHatchBlock(String name){
        super(name);
        update = true;
        solid = true;
        configurable = true;
        saveConfig = true;
        canOverdrive = false;
        config(Boolean.class, (AnimatedHatchBuild build, Boolean open) -> build.setOpen(open));
    }

    @Override
    public void load(){
        super.load();
        region = Blocks.siliconCrucible.region;
    }

    @Override
    public void init(){
        super.init();
        //the animation is read once per block definition rather than per building
        animation = AnimationAssetLoader.load("animations/test-hatch.json");
        hatchRenderer = new HatchRenderer(animation.rig(), "hatch");
        clipSize = Math.max(clipSize, 100f);
    }

    public class AnimatedHatchBuild extends Building{
        private AnimationPlayer player;
        private boolean open;

        @Override
        public void created(){
            super.created();
            ensurePlayer();
        }

        private void ensurePlayer(){
            if(player != null) return;
            player = new AnimationPlayer(animation.rig(), animation.clip());
            player.seek(open ? 1f : 0f);
        }

        public void setOpen(boolean value){
            ensurePlayer();
            open = value;
            player.play(!open, false);
        }

        @Override
        public void updateTile(){
            ensurePlayer();
            player.advance(Time.delta);
        }

        @Override
        public void draw(){
            super.draw();
            ensurePlayer();
            hatchRenderer.draw(this, player.pose);
        }

        @Override
        public void buildConfiguration(Table table){
            table.background(Styles.black8);
            table.margin(8f);
            table.button(open ? "Close hatch" : "Open hatch", () -> {
                configure(!open);
                deselect();
            }).width(160f).height(48f);
        }

        @Override
        public Boolean config(){
            return open;
        }
    }
}
