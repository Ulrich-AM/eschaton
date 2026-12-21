package yugen.demo;

import arc.Core;
import arc.Events;
import arc.files.Fi;
import arc.graphics.PixmapIO;
import arc.graphics.g2d.Draw;
import arc.util.ScreenUtils;
import mindustry.content.Blocks;
import mindustry.game.EventType.Trigger;
import mindustry.game.Team;
import mindustry.world.blocks.environment.Floor;
import arc.graphics.g2d.TextureRegion;
import arc.util.Log;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.gen.Building;
import mindustry.graphics.Layer;
import mindustry.mod.Mod;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import yugen.graphics.parts3d.*;
import yugen.graphics.animation.*;

public class DriveshaftVisualDemo extends Mod{
    private AnimationAssembly assembly;
    private AnimationController.Definition controller;
    private SpriteAnimationRenderer renderer;
    private ShaftBlock shaft;
    private boolean smokeActive;
    @Override public void loadContent(){
        var root=Vars.mods.getMod(getClass()).root;
        var definition=Part3DAssetLoader.load(root.child("parts3d").child("driveshaft.json"));
        assembly=AnimationAssetLoader.parseAssembly(root.child("animations").child("driveshaft.assembly.json").readString(),
            "driveshaft.assembly.json",id->id.equals(definition.id)?definition:null);
        controller=ControllerAssetLoader.parse(root.child("animations").child("driveshaft.controller.json").readString(),
            "driveshaft.controller.json",assembly,new AnimationParameters.Definition(new String[]{"rpm"},new float[]{30}),
            name->root.child("animations").child(name).readString());
        var diagnostic=new AnimationController(controller);
        diagnostic.advance(60);
        if(Math.abs(diagnostic.pose.rotation(assembly.index("shaft"),AnimationProperty.rotationX)-180)>1e-5)
            throw new IllegalStateException("unified driveshaft rotation validation failed");
        shaft=new ShaftBlock("driveshaft-visual");
    }
    @Override public void init(){
        Log.info("ESCHATON DRIVESHAFT STRUCTURE PASSED");
        if(!Vars.headless)Events.on(ClientLoadEvent.class,e->{
            renderer=new SpriteAnimationRenderer(assembly);
            var foreground=Core.atlas.find("yugen-driveshaft-0");
            var preview=Core.atlas.find("yugen-driveshaft-preview");
            if(!foreground.found()||!preview.found()||foreground.width!=32||foreground.height!=32)
                throw new IllegalStateException("missing or incorrectly sized driveshaft artwork");
            var front=assembly.part(assembly.index("foreground"));
            if(Math.abs(front.width-foreground.width*foreground.scl())>1e-5||
                Math.abs(front.height-foreground.height*foreground.scl())>1e-5)
                throw new IllegalStateException("foreground assembly size differs from native sprite size");
            Log.info("ESCHATON DRIVESHAFT ATLAS PASSED");
            String capture=System.getProperty("eschaton.driveshaft.smoke");
            if(capture!=null)Core.app.post(()->startVisualSmoke(capture));
        });
    }
    //the opt-in ci path creates a real world with four native building orientations
    private void startVisualSmoke(String capture){
        Vars.logic.reset();
        Vars.state.rules.waves=false;
        Vars.state.rules.infiniteResources=true;
        Vars.state.rules.damageExplosions=false;
        Vars.world.loadGenerator(32,32,tiles->{
            tiles.fill();
            for(var tile:tiles)tile.setFloor((Floor)Blocks.stone);
            tiles.get(16,12).setBlock(Blocks.coreShard,Team.sharded,0);
            for(int i=0;i<4;i++)tiles.get(13+i*2,16).setBlock(shaft,Team.sharded,i);
        });
        Vars.logic.play();
        Vars.player.set(16*8,16*8);
        Core.camera.position.set(16*8,16*8);
        var builds=new ShaftBlock.ShaftBuild[4];
        for(int i=0;i<4;i++){
            builds[i]=(ShaftBlock.ShaftBuild)Vars.world.tile(13+i*2,16).build;
            if(builds[i].rotation!=i)throw new IllegalStateException("unexpected native building rotation");
        }
        smokeActive=true;
        Events.run(Trigger.postDraw,()->{
            if(!smokeActive||!Vars.state.isGame())return;
            for(var build:builds)if(build.smokeDraws<5||build.animator.pose.rotation(0,AnimationProperty.rotationX)<35)return;
            smokeActive=false;
            var pix=ScreenUtils.getFrameBufferPixmap(0,0,Core.graphics.getWidth(),Core.graphics.getHeight(),true);
            try{PixmapIO.writePng(new Fi(capture),pix);}finally{pix.dispose();}
            Log.info("ESCHATON DRIVESHAFT WORLD DRAW PASSED");
        });
    }

    public class ShaftBlock extends Block{
        public ShaftBlock(String name){
            super(name);
            size=1;health=100;update=true;rotate=true;destructible=true;
            solid=false;clipSize=12;quickRotate=true;conveyorPlacement=true;
            requirements(Category.distribution,ItemStack.with(Items.copper,1),true);
            fullOverride="yugen-driveshaft-preview";
            buildType=ShaftBuild::new;
        }
        @Override public void load(){super.load();region=Core.atlas.find("yugen-driveshaft-preview");}
        @Override public void loadIcon(){super.loadIcon();fullIcon=uiIcon=Core.atlas.find("yugen-driveshaft-preview");}
        @Override public TextureRegion[] icons(){return new TextureRegion[]{Core.atlas.find("yugen-driveshaft-preview")};}
        public class ShaftBuild extends Building{
            final AnimationController animator=new AnimationController(controller);
            int smokeDraws;
            @Override public void updateTile(){
                if(Vars.headless||Vars.state.isPaused())return;
                animator.advance(Time.delta);
            }
            @Override public void draw(){
                if(renderer==null||!renderer.ready()){super.draw();return;}
                if(!smokeActive){renderer.draw(animator.pose,x,y,rotdeg(),Layer.block);return;}
                int color=Float.floatToRawIntBits(Draw.getColorPacked()),mix=Float.floatToRawIntBits(Draw.getMixColorPacked());
                float layer=Draw.z(),scale=Draw.scl;
                double phase=animator.pose.rotation(0,AnimationProperty.rotationX);
                renderer.draw(animator.pose,x,y,rotdeg(),Layer.block);
                if(color!=Float.floatToRawIntBits(Draw.getColorPacked())||mix!=Float.floatToRawIntBits(Draw.getMixColorPacked())||
                    layer!=Draw.z()||scale!=Draw.scl||phase!=animator.pose.rotation(0,AnimationProperty.rotationX))
                    throw new IllegalStateException("mixed renderer changed draw state or advanced its clock");
                smokeDraws++;
            }
        }
    }
}
