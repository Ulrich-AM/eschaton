//--- STUFF ---
//register native item turret gameplay and shared animation assets
//load sprite regions only on graphical clients
//(class TestTurretBuild) expose real turret parameters to an independent controller
//advance visual layers after native turret gameplay has updated
//persist cosmetic state on world saves but synchronize only the requested deployment

package yugen.world.blocks.animation;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.scene.ui.layout.Table;
import arc.util.Eachable;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.graphics.Layer;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.draw.DrawBlock;
import yugen.graphics.animation.*;

public class TestTurretBlock extends ItemTurret{
    private final AnimationParameters.Definition parameters=new AnimationParameters.Definition(
        new String[]{"aim","reload","recoil","shooting"},new float[]{90f,0f,0f,0f});
    private final int aimParameter=parameters.index("aim"),reloadParameter=parameters.index("reload"),
        recoilParameter=parameters.index("recoil"),shootingParameter=parameters.index("shooting");
    private AnimationController.Definition animation;
    private SpriteAnimationRenderer spriteRenderer;

    public TestTurretBlock(String name){
        super(name);
        size=4;
        health=800;
        range=120f;
        reload=24f;
        recoilTime=18f;
        rotateSpeed=5f;
        shootY=20f;
        maxAmmo=40;
        configurable=true;
        saveConfig=true;
        sync=true;
        generateIcons=false;
        outlineIcon=false;
        fullOverride="yugen-test-turret";
        ammo(Items.copper,new BasicBulletType(3f,12f){{
            lifetime=40f;
            width=5f;
            height=8f;
            ammoMultiplier=2f;
        }});

        //placement and menu previews stay on the native draw block interface
        drawer=new DrawBlock(){
            @Override public void drawPlan(Block block,BuildPlan plan,Eachable<BuildPlan> list){
                Draw.rect(block.region,plan.drawx(),plan.drawy());
            }
            @Override public TextureRegion[] icons(Block block){return new TextureRegion[]{block.region};}
            @Override public void draw(Building build){
                ((TestTurretBuild)build).drawAssembly();
            }
        };

        config(Boolean.class,(TestTurretBuild build,Boolean deploy)->build.setDeployment(deploy));
    }

    private void loadDefinitions(){
        if(animation!=null)return;
        AnimationAssembly assembly=AnimationAssetLoader.loadAssembly("test-turret.assembly.json");
        animation=ControllerAssetLoader.load("test-turret.controller.json",assembly,parameters);
    }

    @Override public void init(){
        super.init();
        loadDefinitions();
        updateClipRadius(24f);
    }

    @Override public void load(){
        super.load();
        loadDefinitions();
        if(Vars.headless)return;
        spriteRenderer=new SpriteAnimationRenderer(animation.assembly);
        region=Core.atlas.find("yugen-test-turret");
    }

    public class TestTurretBuild extends ItemTurretBuild{
        private AnimationController controller;
        private boolean deployed;
        private boolean syncing;

        private void attachEvents(){
            if(!Vars.headless)controller.events(event->{
                if("deploySteam".equals(event.id))Fx.smoke.at(x,y);
            });
        }

        private void ensureController(){
            if(controller!=null)return;
            controller=new AnimationController(animation);
            if(deployed)controller.request("deployed");
            attachEvents();
            supplyParameters();
            controller.advance(0f);
        }

        public void setDeployment(boolean value){
            ensureController();
            if(deployed==value)return;
            deployed=value;
            controller.request(value?"deployed":"retracted");
        }

        private void supplyParameters(){
            controller.parameters.set(aimParameter,rotation);
            controller.parameters.set(reloadParameter,progress());
            controller.parameters.set(recoilParameter,curRecoil);
            controller.parameters.set(shootingParameter,isShooting()&&hasAmmo()?1f:0f);
        }

        @Override public void created(){
            super.created();
            ensureController();
        }

        @Override public void updateTile(){
            super.updateTile();
            ensureController();
            supplyParameters();
            controller.advance(Time.delta);
        }

        public void drawAssembly(){
            if(spriteRenderer==null)return;
            ensureController();
            float previous=Draw.z();
            try{
                Draw.z(Layer.turret);
                spriteRenderer.draw(controller.pose,x,y);
            }finally{Draw.z(previous);}
        }

        @Override public void buildConfiguration(Table table){
            table.background(Styles.black8);
            table.margin(8f);
            table.button("Deploy",()->configure(true)).size(100f,42f);
            table.button("Retract",()->configure(false)).size(100f,42f);
        }

        @Override public Boolean config(){return deployed;}

        @Override public byte version(){return 3;}

        @Override public void write(Writes out){
            super.write(out);
            out.bool(deployed);
            if(!syncing){
                ensureController();
                controller.write(out);
            }
        }

        @Override public void read(Reads in,byte revision){
            super.read(in,revision);
            if(revision<3)return;
            boolean desired=in.bool();
            if(syncing){
                setDeployment(desired);
            }else{
                deployed=desired;
                controller=AnimationController.read(animation,in);
                if(deployed&&!"deployed".equals(controller.state()))controller.request("deployed");
                if(!deployed&&"deployed".equals(controller.state()))controller.request("retracted");
                attachEvents();
                supplyParameters();
                controller.advance(0f);
            }
        }

        //ordinary turret sync must not transmit all visual tracks or transition buffers
        @Override public void writeSync(Writes out){
            syncing=true;
            try{super.writeSync(out);}finally{syncing=false;}
        }

        @Override public void readSync(Reads in,byte revision){
            syncing=true;
            try{super.readSync(in,revision);}finally{syncing=false;}
        }
    }
}
