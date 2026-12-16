package yugen.systems.mechanical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class DrillProgressTest{
    @Test void efficiencyAppliedOnce(){
        var r=DrillProgress.plan(0,300,1,9,60,120,20);
        assertEquals(0,r.items());assertEquals(270,r.progress());
    }
    @Test void fullInventoryAndStopped(){
        assertEquals(new DrillProgress(25,0),DrillProgress.plan(25,300,1,9,120,120,0));
        assertEquals(new DrillProgress(25,0),DrillProgress.plan(25,300,1,9,0,120,20));
    }
    @Test void capacityAndRemainder(){
        assertEquals(new DrillProgress(0,1),DrillProgress.plan(290,300,1,9,120,120,1));
        assertEquals(new DrillProgress(230,2),DrillProgress.plan(290,300,1,9,120,120,20));
        assertEquals(new DrillProgress(240,1),DrillProgress.plan(0,300,1,9,240,120,20));
    }
}
