package yugen.world.blocks.electricity;

import arc.math.geom.Point2;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.content.Blocks;
import mindustry.gen.Building;
import mindustry.ui.Bar;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.meta.Env;
import mindustry.graphics.Pal;
import yugen.systems.electricity.ElectricalDevice;
import yugen.systems.electricity.ElectricalNetworkManager;

public class YugenPowerSource extends Block{
    public static final int maxPower = 100000;
    public static final int maxImpelles = 1000;

    public YugenPowerSource(String name){
        super(name);
        update = true;
        solid = true;
        configurable = true;
        saveConfig = true;
        sync = true;
        noUpdateDisabled = true;
        canOverdrive = false;
        envEnabled = Env.any;

        //point2 is a built-in pair of network-safe integer values
        config(Point2.class, (YugenPowerSourceBuild build, Point2 value) -> {
            if(value.x < 0 || value.x > maxPower || value.y < 0 || value.y > maxImpelles) return;
            build.powerPerSecond = value.x;
            build.impelles = value.y;
            ElectricalNetworkManager.invalidate();
        });
    }

    @Override
    public void load(){
        super.load();
        region = Blocks.powerSource.region;
    }

    @Override
    public void setBars(){
        super.setBars();
        addBar("yugen-output", building -> new Bar(
            () -> "Power: " + ((YugenPowerSourceBuild)building).powerPerSecond + "/s",
            () -> Pal.powerBar,
            () -> ((YugenPowerSourceBuild)building).enabled ?
                (float)((YugenPowerSourceBuild)building).powerPerSecond / maxPower : 0f
        ));
        addBar("yugen-impelles", building -> new Bar(
            () -> "Impelles: " + ((YugenPowerSourceBuild)building).impelles + " Imp",
            () -> Pal.accent,
            () -> (float)((YugenPowerSourceBuild)building).impelles / maxImpelles
        ));
    }

    public class YugenPowerSourceBuild extends Building implements ElectricalDevice{
        public int powerPerSecond = 1000;
        public int impelles = 12;

        @Override
        public boolean isElectricalSource(){
            return true;
        }

        @Override
        public long electricalProduction(){
            return enabled ? powerPerSecond : 0L;
        }

        @Override
        public int electricalImpelles(){
            return impelles;
        }

        @Override
        public void created(){
            super.created();
            ElectricalNetworkManager.invalidate();
        }

        @Override
        public void onProximityUpdate(){
            super.onProximityUpdate();
            ElectricalNetworkManager.invalidate();
        }

        @Override
        public void onRemoved(){
            super.onRemoved();
            ElectricalNetworkManager.disconnectRemoved(pos());
        }

        @Override
        public void buildConfiguration(Table table){
            //match the background of native building configuration panels
            table.background(Styles.black8);
            table.margin(8f);

            TextField powerField = new TextField(Integer.toString(powerPerSecond));
            TextField impellesField = new TextField(Integer.toString(impelles));

            powerField.setMaxLength(6);
            impellesField.setMaxLength(4);
            powerField.setFilter((field, character) -> character >= '0' && character <= '9');
            impellesField.setFilter((field, character) -> character >= '0' && character <= '9');

            table.defaults().pad(4f);
            table.add("Power/s").left();
            table.add(powerField).width(145f);
            table.row();
            table.add("Impelles").left();
            table.add(impellesField).width(145f);
            table.row();
            table.button("Apply", () -> {
                try{
                    int power = Integer.parseInt(powerField.getText().trim());
                    int imp = Integer.parseInt(impellesField.getText().trim());

                    //invalid values do not create network traffic or alter the source
                    if(power < 0 || power > maxPower || imp < 0 || imp > maxImpelles) return;
                    configure(new Point2(power, imp));
                    deselect();
                }catch(NumberFormatException ignored){
                    //keep the previous configuration when either field is malformed
                }
            }).colspan(2).width(170f);
        }

        @Override
        public Point2 config(){
            return new Point2(powerPerSecond, impelles);
        }

        @Override
        public void write(Writes write){
            super.write(write);
            write.i(powerPerSecond);
            write.i(impelles);
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);
            powerPerSecond = Math.max(0, Math.min(maxPower, read.i()));
            impelles = Math.max(0, Math.min(maxImpelles, read.i()));
            ElectricalNetworkManager.invalidate();
        }
    }
}
