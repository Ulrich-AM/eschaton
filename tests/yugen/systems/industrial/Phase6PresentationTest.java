package yugen.systems.industrial;

import org.junit.jupiter.api.Test;
import java.util.*;
import yugen.graphics.IndustrialVisuals;
import yugen.systems.pressure.*;
import static org.junit.jupiter.api.Assertions.*;

public class Phase6PresentationTest{
    @Test void numbers(){
        assertEquals("12",IndustrialVisuals.number(12));
        assertEquals("12.3",IndustrialVisuals.number(12.34));
        assertEquals("?",IndustrialVisuals.number(Double.NaN));
        assertEquals("0",IndustrialVisuals.number(-0d));
    }
    @Test void defaultsAndOverrides(){
        var gas=new PressureChamber.Fluid("steam",true);
        var liquid=new PressureChamber.Fluid("water",false);
        assertEquals(100,PressureProperties.defaultTarget(gas,4));
        assertEquals(50,PressureProperties.defaultTarget(liquid,4));
        var d=new PressureChamber.Definition(0,10,80,4,5,1,0,0,0,Set.of(gas,liquid),List.of());
        assertEquals(1,d.law(gas).pressure(10));assertEquals(.5,d.law(liquid).pressure(10));
        var override=new PressureChamber.Definition(0,10,80,4,5,1,2,1,4,Set.of(gas,liquid),List.of());
        assertEquals(2,override.law(gas).pressure(10));assertEquals(1,override.law(liquid).pressure(10));
    }
    @Test void telemetryFrameBounds(){
        var f=new TelemetryFrame(7,8,123,1,1,0,9,77,Collections.nCopies(12,2d));
        assertEquals(f,TelemetryFrame.decode(f.encode()));
        assertTrue(f.matches(7,8,123,1,1,0));
        assertFalse(f.matches(6,8,123,1,1,0));assertFalse(f.matches(7,9,123,1,1,0));assertFalse(f.matches(7,8,124,1,1,0));
        assertThrows(IllegalArgumentException.class,()->TelemetryFrame.decode("x".repeat(513)));
        assertThrows(IllegalArgumentException.class,()->TelemetryFrame.decode(f.encode().replace("2.0","NaN")));
    }
}
