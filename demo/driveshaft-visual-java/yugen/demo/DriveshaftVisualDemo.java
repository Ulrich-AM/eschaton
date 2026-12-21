package yugen.demo;

import arc.Core;
import arc.Events;
import arc.graphics.g2d.Draw;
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

public class DriveshaftVisualDemo extends Mod{
    private Part3DDefinition definition;
    private Part3DRenderer renderer;
    private ShaftBlock shaft;
    @Override public void loadContent(){
        definition=Part3DAssetLoader.load(Vars.mods.getMod(getClass()).root.child("parts3d").child("driveshaft.json"));
        renderer=new Part3DRenderer(definition);
        shaft=new ShaftBlock("driveshaft-visual");
    }
    @Override public void init(){
        Log.info("ESCHATON DRIVESHAFT STRUCTURE PASSED");
        if(!Vars.headless)Events.on(ClientLoadEvent.class,e->{
            renderer.prepare();
            shaft.foreground=Core.atlas.find("yugen-driveshaft-0");
            var preview=Core.atlas.find("yugen-driveshaft-preview");
            if(!shaft.foreground.found()||!preview.found()||shaft.foreground.width!=32||shaft.foreground.height!=32)
                throw new IllegalStateException("missing or incorrectly sized driveshaft artwork");
            Log.info("ESCHATON DRIVESHAFT ATLAS PASSED");
        });
    }
    public class ShaftBlock extends Block{
        TextureRegion foreground;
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
            final Part3DInstance part=new Part3DInstance(definition);
            final Part3DRotor rotor=new Part3DRotor(0);
            public ShaftBuild(){rotor.setRpm(30);}
            @Override public void updateTile(){
                if(Vars.headless)return;
                rotor.advance(Time.delta,Vars.state.isPaused());
                part.setRotationX(rotor.angle());
            }
            @Override public void draw(){
                if(!renderer.ready()||foreground==null){super.draw();return;}
                renderer.draw(part,x,y,rotdeg(),Layer.block);
                float z=Draw.z();
                try{
                    Draw.z(Layer.block+.02f);
                    Draw.rect(foreground,x,y,rotdeg());
                }finally{Draw.z(z);}
            }
        }
    }
}
