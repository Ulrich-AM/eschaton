//--- STUFF ---
//register native straight shaft and sandbox source content
//prepare the shared mixed assembly and axis-aligned preview
//expose mechanical ratings and native configuration
//(class DirectBuild) bind native lifecycle and saves to direct chain state

package yugen.world.blocks.mechanical;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.scene.ui.layout.Table;
import arc.util.Eachable;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.meta.*;
import yugen.graphics.IndustrialVisuals;
import yugen.graphics.animation.*;
import yugen.systems.mechanical.*;
import java.util.List;
import static yugen.systems.mechanical.MechanicalTopology.*;

public final class DirectMechanicalBlock extends Block{
    private static final StatCat mechanical=new StatCat("eschaton-mechanical");
    private static final Stat stressRating=new Stat("eschaton-maxstress",mechanical),rpmRating=new Stat("eschaton-maxrpm",mechanical),torqueRating=new Stat("eschaton-maxtorque",mechanical),buildup=new Stat("eschaton-buildup",mechanical);
    public static final int maxRPM=70,maxTorque=50,maxStress=65;
    public final boolean source;
    //world-facing masks, indexed by straight axes then original corner sprite suffixes
    private static final int[] masks={5,10,3,9,12,6};
    private static final List<List<Definition>> layouts=java.util.Arrays.stream(masks).mapToObj(mask->List.of(new Definition(0,Role.transmission,java.util.stream.IntStream.range(0,4).filter(i->(mask&(1<<i))!=0).mapToObj(i->port(i,Direction.both)).toList(),1,1,maxTorque,maxRPM,maxStress,1))).toList();
    private final TextureRegion[] corners=new TextureRegion[4];
    private final List<Definition> channels;
    private AnimationAssembly assembly;
    private AnimationController.Definition controller;
    private SpriteAnimationRenderer renderer;
    public DirectMechanicalBlock(String name,boolean source){
        super(name);this.source=source;
        size=1;health=source?40:70;solid=false;destructible=true;update=true;rotate=!source;quickRotate=!source;
        conveyorPlacement=!source;canOverdrive=false;canPickup=false;updateInUnits=false;alwaysUnlocked=true;
        clipSize=12;configurable=source;saveConfig=source;
        if(source){
            requirements(Category.distribution,BuildVisibility.sandboxOnly,ItemStack.with());
            channels=List.of(sourceChannel(0),sourceChannel(1),sourceChannel(2),sourceChannel(3));
            config(String.class,(DirectBuild b,String value)->b.apply(value));
        }else{
            requirements(Category.distribution,ItemStack.with(Items.copper,1));
            buildTime=2.4f;buildCostMultiplier=1;
            channels=List.of(new Definition(0,Role.transmission,List.of(port(0,Direction.both),port(2,Direction.both)),1,1,maxTorque,maxRPM,maxStress,1));
        }
        fullOverride=source?"yugen-placeholder-1x1":"yugen-driveshaft-preview";
        buildType=DirectBuild::new;
    }
    private static Port port(int face,Direction direction){return new Port(0,0,face,direction);}
    private static Definition sourceChannel(int face){
        return new Definition(face,Role.source,List.of(port(face,Direction.output)),0,1,DirectChainState.limit,DirectChainState.limit,maxStress,0);
    }
    public void loadAssembly(){
        if(source)return;
        assembly=AnimationAssetLoader.loadAssembly("crude-driveshaft.assembly.json");
        controller=ControllerAssetLoader.load("crude-driveshaft.controller.json",assembly,
            new AnimationParameters.Definition(new String[]{"rpm"},new float[]{0}));
    }
    public void prepareRenderer(){
        if(source||Vars.headless)return;
        renderer=new SpriteAnimationRenderer(assembly);
        for(int i=0;i<4;i++){
            corners[i]=Core.atlas.find("yugen-driveshaft-"+(i+1));
            if(!corners[i].found())throw new IllegalStateException("missing corner sprite "+(i+1));
        }
    }
    public static float visualRotation(int rotation){return (rotation&1)==0?0:-90;}
    private static int canonicalRotation(int rotation){return (rotation&1)==0?0:3;}
    @Override public void onNewPlan(BuildPlan plan){if(!source)plan.rotation=canonicalRotation(plan.rotation);}
    @Override public void placeBegan(mindustry.world.Tile tile,Block previous,mindustry.gen.Unit builder){
        //the native construct shader uses the temporary building rotation
        if(!source&&tile.build instanceof mindustry.world.blocks.ConstructBlock.ConstructBuild c&&c.current==this)c.rotation=canonicalRotation(c.rotation);
        super.placeBegan(tile,previous,builder);
    }
    @Override public void load(){super.load();region=Core.atlas.find(fullOverride);}
    @Override public void loadIcon(){super.loadIcon();fullIcon=uiIcon=Core.atlas.find(fullOverride);}
    @Override public TextureRegion[] icons(){return new TextureRegion[]{Core.atlas.find(fullOverride)};}
    @Override public void drawPlanRegion(BuildPlan plan,Eachable<BuildPlan> list){
        Draw.rect(region,plan.drawx(),plan.drawy(),source?0:visualRotation(plan.rotation));drawPlanConfig(plan,list);
    }
    @Override public void setStats(){
        super.setStats();
        if(!source){
            stats.useCategories=true;
            stats.add(stressRating,maxStress,StatUnit.none);stats.add(rpmRating,maxRPM,StatUnit.none);
            stats.add(torqueRating,maxTorque,StatUnit.none);stats.add(buildup,2,StatUnit.seconds);
        }
    }
    @Override public void setBars(){
        super.setBars();
        if(source)return;
        addBar("stress",(DirectBuild b)->new Bar(()->"Stress",()->Color.orange,()->fraction(b.displayStress(),maxStress)));
        addBar("rpm",(DirectBuild b)->new Bar(()->"RPM: "+IndustrialVisuals.number(b.displayRPM()),()->Color.sky,()->fraction(Math.abs(b.displayRPM()),maxRPM)));
        addBar("torque",(DirectBuild b)->new Bar(()->"Torque: "+IndustrialVisuals.number(b.displayTorque()),()->Color.sky,()->fraction(b.displayTorque(),maxTorque)));
    }
    private static float fraction(double v,double maximum){return Double.isFinite(v)?(float)Math.max(0,Math.min(1,v/maximum)):0;}
    public class DirectBuild extends Building implements DirectMechanicalProvider{
        private double targetRPM,targetTorque;
        private final DirectChainState[] channels=source?new DirectChainState[]{new DirectChainState(),new DirectChainState(),new DirectChainState(),new DirectChainState()}:null;
        private DirectChainState state=new DirectChainState();
        private boolean supplied;
        private int stress;
        private AnimationController animator;
        private double drawnPhase=Double.NaN;
        @Override public boolean directSource(){return source;}
        @Override public double directRPM(){return targetRPM;}
        @Override public double directTorque(){return targetTorque;}
        @Override public DirectChainState directChannel(int i){return channels[i];}
        @Override public DirectChainState directFallback(){return state;}
        @Override public DirectChainState directState(){return state;}
        @Override public boolean directSupplied(){return supplied;}
        @Override public int directStress(){return stress;}
        @Override public void directBind(DirectChainState state,int stress,boolean supplied){this.state=state;this.stress=stress;this.supplied=supplied;}
        @Override public List<Definition> mechanicalChannels(){return source?DirectMechanicalBlock.this.channels:layouts.get(shape());}
        @Override public int mechanicalRotation(){return 0;}
        @Override public int topologyShape(){return source?0:shape();}
        //prefer a straight route if present; otherwise join two perpendicular facing neighbors
        public int shape(){
            int straight=rotation&1,mask=0;
            if(tile==null||source)return straight;
            for(int i=0;i<4;i++){
                Building b=Vars.world.build(tileX()+arc.math.geom.Geometry.d4x(i),tileY()+arc.math.geom.Geometry.d4y(i));
                if(b instanceof DirectBuild other&&other.team==team&&(other.directSource()||((other.rotation&1)==(i&1))))mask|=1<<i;
            }
            if((mask&masks[straight])==masks[straight])return straight;
            for(int i=2;i<masks.length;i++)if(mask==masks[i])return i;
            return straight;
        }
        @Override public void created(){super.created();MechanicalManager.instance.changed(this);}
        @Override public void onProximityUpdate(){super.onProximityUpdate();MechanicalManager.instance.changed(this);}
        @Override public void onRemoved(){MechanicalManager.instance.removed(this);DirectMechanicalTelemetry.removed(this);super.onRemoved();}
        public double displayRPM(){return Vars.net.client()?DirectMechanicalTelemetry.rpm(this):state.rpm();}
        public double displayTorque(){return Vars.net.client()?DirectMechanicalTelemetry.torque(this):supplied?state.torque():0;}
        public double displayStress(){return Vars.net.client()?DirectMechanicalTelemetry.stress(this):stress;}
        public double renderedPhase(){return drawnPhase;}
        public double displayPhase(){return Vars.net.client()?DirectMechanicalTelemetry.phase(this):state.phase();}
        @Override public void draw(){
            if(source){Draw.rect(region,x,y);return;}
            if(renderer==null||!renderer.ready()){Draw.rect(region,x,y,visualRotation(rotation));return;}
            if(animator==null)animator=new AnimationController(controller);
            double phase=displayPhase();
            if(Double.isFinite(phase)&&phase!=drawnPhase){animator.setExternalPhase("spin",0,phase);drawnPhase=phase;}
            int shape=shape();
            if(shape<2)renderer.draw(animator.pose,x,y,visualRotation(rotation),Layer.block);
            else{
                renderer.drawPrisms(animator.pose,x,y,visualRotation(rotation),Layer.block);
                float z=Draw.z();
                try{Draw.z(Layer.block+.02f);Draw.rect(corners[shape-2],x,y);}
                finally{Draw.z(z);}
            }
        }
        public boolean apply(String value){
            if(!source||value==null||value.length()>80)return false;
            String[] fields=value.split(",",-1);
            if(fields.length!=2)return false;
            try{
                double rpm=Double.parseDouble(fields[0]),torque=Double.parseDouble(fields[1]);
                if(!DirectChainState.valid(rpm,torque))return false;
                targetRPM=rpm;targetTorque=torque;return true;
            }catch(NumberFormatException ignored){return false;}
        }
        @Override public Object config(){return source?targetRPM+","+targetTorque:null;}
        @Override public void buildConfiguration(Table table){
            if(!source)return;
            table.background(mindustry.gen.Tex.black);
            table.add("RPM");var rpm=table.field(Double.toString(targetRPM),s->{}).width(110).get();table.row();
            table.add("Torque");var torque=table.field(Double.toString(targetTorque),s->{}).width(110).get();table.row();
            table.button("Apply",()->configure(rpm.getText()+","+torque.getText())).colspan(2);
        }
        @Override public byte version(){return 3;}
        @Override public void write(Writes w){
            super.write(w);
            if(source){w.d(targetRPM);w.d(targetTorque);for(var c:channels)c.write(w);}
            else{
                w.bool(supplied);
                if(supplied){w.d(state.rpm());w.d(state.phase());}
                else state.write(w);
            }
        }
        @Override public void read(Reads r,byte revision){
            super.read(r,revision);
            if(source){
                if(revision>=3){
                    double rpm=r.d(),torque=r.d();if(DirectChainState.valid(rpm,torque)){targetRPM=rpm;targetTorque=torque;}
                    for(int i=0;i<4;i++)channels[i]=DirectChainState.read(r);
                }else if(revision>=1){int rpm=r.i(),torque=r.i();r.i();if(DirectChainState.valid(rpm,torque)){targetRPM=rpm;targetTorque=torque;}}
            }else if(revision>=3){
                if(r.bool()){
                    double rpm=r.d(),phase=r.d();state=DirectChainState.residual(DirectChainState.valid(rpm,0)?rpm:0,phase);
                }else state=DirectChainState.read(r);
                supplied=false;stress=0;
            }
        }
    }
}
