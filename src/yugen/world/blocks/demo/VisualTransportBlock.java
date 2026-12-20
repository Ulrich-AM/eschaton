//--- STUFF ---
//load original sprite variants and immutable flipped copies
//resolve local world and queued plan connections
//draw plans and completed buildings with the same selector

package yugen.world.blocks.demo;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.geom.Geometry;
import arc.util.Eachable;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.blocks.ConstructBlock.ConstructBuild;
import yugen.world.blocks.demo.TransportVisuals.Kind;
import yugen.world.blocks.demo.TransportVisuals.Sprite;

public class VisualTransportBlock extends Block{
    public final Kind kind;
    private final TextureRegion[] sprites, flipped;

    public VisualTransportBlock(String name,Kind kind){
        super(name);
        this.kind=kind;
        int count=kind==Kind.shaft?5:kind==Kind.splitter?4:1;
        sprites=new TextureRegion[count];
        flipped=new TextureRegion[count];
        size=1;
        health=100;
        solid=false;
        destructible=true;
        update=false;
        rotate=kind!=Kind.junction;
        conveyorPlacement=kind==Kind.shaft;
        quickRotate=rotate;
        underBullets=true;
        requirements(Category.distribution,ItemStack.with(Items.copper,1),true);
        buildType=VisualBuild::new;
        fullOverride=spriteName(0);
    }

    private String spriteName(int suffix){
        return kind==Kind.junction?"yugen-crude-mechanical-junction":name+"-"+suffix;
    }

    @Override public void load(){
        super.load();
        for(int i=0;i<sprites.length;i++){
            sprites[i]=Core.atlas.find(spriteName(i));
            flipped[i]=new TextureRegion(sprites[i]);
            flipped[i].flip(false,true);
        }
        region=sprites[0];
    }

    @Override public void loadIcon(){
        super.loadIcon();
        fullIcon=uiIcon=Core.atlas.find(spriteName(0));
    }

    @Override public TextureRegion[] icons(){
        return new TextureRegion[]{Core.atlas.find(spriteName(0))};
    }

    public void verifyAtlas(){
        for(int i=0;i<sprites.length;i++){
            if(sprites[i]==null||!sprites[i].found())throw new IllegalStateException("missing demo sprite "+spriteName(i));
        }
        if(!fullIcon.found()||!uiIcon.found())throw new IllegalStateException("missing demo icon "+name);
    }

    private static boolean output(Block block,int rotation,int travel){
        return block instanceof VisualTransportBlock visual&&TransportVisuals.outputs(visual.kind,rotation,travel);
    }

    private static boolean worldOutput(int x,int y,int travel,mindustry.game.Team team){
        Building b=Vars.world.build(x,y);
        if(b==null||b.team!=team)return false;
        if(b instanceof ConstructBuild c)return output(c.current,b.rotation,travel);
        return output(b.block,b.rotation,travel);
    }

    private int worldMask(int x,int y,mindustry.game.Team team){
        int mask=0;
        for(int travel=0;travel<4;travel++){
            int nx=x-Geometry.d4x(travel),ny=y-Geometry.d4y(travel);
            if(worldOutput(nx,ny,travel,team))mask|=1<<travel;
        }
        return mask;
    }

    private int planMask(BuildPlan plan,Eachable<BuildPlan> list){
        int mask=0;
        for(int travel=0;travel<4;travel++){
            int nx=plan.x-Geometry.d4x(travel),ny=plan.y-Geometry.d4y(travel);
            BuildPlan other=Block.findPlan(list,nx,ny,p->p!=plan&&covers(p,nx,ny));
            //schematic and simple eachable lists may not provide spatial queries
            if(other==null){
                BuildPlan[] found={null};
                list.each(p->{if(p!=plan&&covers(p,nx,ny))found[0]=p;});
                other=found[0];
            }
            boolean connected=other!=null?!other.breaking&&output(other.block,other.rotation,travel):
                plan.worldContext&&Vars.player!=null&&worldOutput(nx,ny,travel,Vars.player.team());
            if(connected)mask|=1<<travel;
        }
        return mask;
    }

    private static boolean covers(BuildPlan p,int x,int y){
        if(p.block==null)return p.x==x&&p.y==y;
        int size=p.block.size;
        return x>=p.x-(size-1)/2&&x<=p.x+size/2&&y>=p.y-(size-1)/2&&y<=p.y+size/2;
    }

    private void drawSprite(float x,float y,int rotation,int mask){
        Sprite sprite=TransportVisuals.select(kind,rotation,mask);
        TextureRegion reg=(sprite.flipY()?flipped:sprites)[sprite.suffix()];
        Draw.rect(reg,x,y,sprite.degrees());
    }

    @Override public void drawPlanRegion(BuildPlan plan,Eachable<BuildPlan> list){
        drawSprite(plan.drawx(),plan.drawy(),plan.rotation,kind==Kind.shaft?planMask(plan,list):0);
    }

    public class VisualBuild extends Building{
        @Override public void draw(){
            //derive from four local tiles so rotation removal and loading cannot leave stale variants
            drawSprite(x,y,rotation,kind==Kind.shaft?worldMask(tile.x,tile.y,team):0);
        }
    }
}
