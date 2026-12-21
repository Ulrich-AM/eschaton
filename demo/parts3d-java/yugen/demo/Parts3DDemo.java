package yugen.demo;

import arc.Core;
import arc.Events;
import arc.graphics.g2d.Draw;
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
import yugen.graphics.parts3d.Part3DDefinition.*;

public class Parts3DDemo extends Mod{
    private Part3DDefinition definition;
    private Part3DRenderer renderer;
    @Override public void loadContent(){
        var mod=Vars.mods.getMod(getClass());
        definition=Part3DAssetLoader.load(mod.root.child("parts3d").child("diagnostic-prism.json"));
        renderer=new Part3DRenderer(definition);
        new DiagnosticBlock("parts3d-diagnostic");
    }
    @Override public void init(){
        Log.info("ESCHATON PARTS3D STRUCTURE PASSED");
        if(!Vars.headless)Events.on(ClientLoadEvent.class,e->{
            renderer.prepare();
            Log.info("ESCHATON PARTS3D ATLAS PASSED");
        });
    }
    public class DiagnosticBlock extends Block{
        public DiagnosticBlock(String name){
            super(name);
            size=2;health=100;update=true;rotate=true;destructible=true;
            requirements(Category.distribution,ItemStack.with(Items.copper,1),true);
            buildType=DiagnosticBuild::new;
        }
        @Override public void load(){super.load();region=Core.atlas.find("yugen-placeholder-2x2");}
        @Override public void loadIcon(){super.loadIcon();fullIcon=uiIcon=Core.atlas.find("yugen-placeholder-2x2");}
        @Override public arc.graphics.g2d.TextureRegion[] icons(){return new arc.graphics.g2d.TextureRegion[]{Core.atlas.find("yugen-placeholder-2x2")};}
        public class DiagnosticBuild extends Building{
            final Part3DInstance a=new Part3DInstance(definition),b=new Part3DInstance(definition);
            final Part3DRotor first=new Part3DRotor(0),second=new Part3DRotor(45);
            public DiagnosticBuild(){
                a.setPosition(0,-10,0);a.setScale(1.4,1,1);
                b.setPosition(0,10,0);b.setPivot(0,3,0);b.setRotation(45,20,15);
                b.setShading(new Shading(true,.65,1));b.setOutlineEnabled(false);b.setLayerOffset(.03);
                first.setRpm(12);second.setRpm(-8);
            }
            @Override public void updateTile(){
                if(Vars.headless)return;
                first.advance(Time.delta,Vars.state.isPaused());second.advance(Time.delta,Vars.state.isPaused());
                a.setRotationX(first.angle());b.setRotationX(second.angle());
            }
            @Override public void draw(){
                super.draw();
                renderer.draw(a,x,y,rotdeg(),Layer.block);
                renderer.draw(b,x,y,rotdeg(),Layer.block);
                float z=Draw.z();
                try{
                    Draw.z(Layer.block+.04f);
                    Draw.rect(Core.atlas.find("yugen-crude-splitter-0"),x,y,3,3,rotdeg());
                }finally{Draw.z(z);}
            }
        }
    }
}
