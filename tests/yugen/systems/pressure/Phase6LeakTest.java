package yugen.systems.pressure;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import yugen.systems.mechanical.MechanicalTopology.*;
import yugen.systems.pressure.PressureChamber.*;

public class Phase6LeakTest{
    @Test void conservativeLeakAndTransfer(){
        Fluid f=new Fluid("water",false);
        var d=new PressureChamber.Definition(0,10,30,1,2,.1,1,.5,8,Set.of(f),List.of(new Port(0,0,0,Direction.output),new Port(0,0,2,Direction.input)));
        var a=new PressureChamber(d);var b=new PressureChamber(d);a.restore(f,14);
        assertSame(d.law(f),d.law(f));assertEquals(.5,PressureProperties.of(f).sourcePressure());
        PressureNetwork net=new PressureNetwork();
        net.rebuild(List.of(new PressureNetwork.Node(new Key(1,0,0,0),1,1,0,1,a),new PressureNetwork.Node(new Key(1,1,0,0),1,1,0,1,b)));
        net.updateOutlets(node->node.chamber()==a?1:0);
        double leak=0;
        for(int i=0;i<100;i++){
            assertTrue(net.step(.1,16,()->true,()->{}));
            leak+=net.leaks().stream().mapToDouble(PressureNetwork.Leak::amount).sum();
            assertEquals(14,a.quantity()+b.quantity()+leak,1e-9);
        }
        assertTrue(leak>0);assertTrue(b.quantity()>0);
    }
}
