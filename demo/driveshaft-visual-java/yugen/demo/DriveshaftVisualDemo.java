package yugen.demo;

import arc.Core;
import arc.Events;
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
            @Override public void updateTile(){
                if(Vars.headless||Vars.state.isPaused())return;
                animator.advance(Time.delta);
            }
            @Override public void draw(){
                if(renderer==null||!renderer.ready()){super.draw();return;}
                renderer.draw(animator.pose,x,y,rotdeg(),Layer.block);
            }
        }
    }
}
