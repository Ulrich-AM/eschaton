package yugen.world.blocks.industrial;

import arc.graphics.g2d.TextureRegion;
import arc.util.Eachable;
import mindustry.entities.units.BuildPlan;
import mindustry.world.blocks.distribution.Conveyor;
import yugen.graphics.IndustrialVisuals;

public class CrudeConveyor extends Conveyor{
    public CrudeConveyor(String name){
        super(name);speed=.03f;displayedSpeed=4.2f;buildType=CrudeConveyorBuild::new;
    }
    public class CrudeConveyorBuild extends ConveyorBuild{
        @Override public void draw(){
            float z=arc.graphics.g2d.Draw.z();
            IndustrialVisuals.draw(this,true);
            super.draw();
            arc.graphics.g2d.Draw.z(mindustry.graphics.Layer.block-.15f);
            arc.graphics.g2d.Draw.rect(IndustrialVisuals.arrow(),x,y,rotation*90f);
            arc.graphics.g2d.Draw.z(z);
        }
    }
    @Override public void load(){
        super.load();IndustrialVisuals.load(this);
        for(TextureRegion[] frames:regions)java.util.Arrays.fill(frames,region);
    }
    @Override public void loadIcon(){super.loadIcon();IndustrialVisuals.icon(this);}
    @Override public TextureRegion[] icons(){return IndustrialVisuals.icons(this,true);}
    @Override public void drawPlanRegion(BuildPlan plan,Eachable<BuildPlan> list){
        IndustrialVisuals.draw(this,plan.drawx(),plan.drawy(),plan.rotation,true);
    }
}
