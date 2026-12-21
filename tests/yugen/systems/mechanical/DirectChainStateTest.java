package yugen.systems.mechanical;

import org.junit.jupiter.api.Test;
import arc.util.io.*;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class DirectChainStateTest{
    static final double eps=1e-8;
    @Test void analyticalStartupStopAndReversal(){
        var s=new DirectChainState();s.attach(0);s.retarget(100,80);
        s.advance(1);assertEquals(50,s.rpm(),eps);assertEquals(40,s.torque(),eps);assertEquals(112.5,s.phase(),eps);
        s.advance(1);assertEquals(100,s.rpm(),0);assertEquals(80,s.torque(),0);assertEquals(240,s.phase(),eps);
        s.retarget(-100,40);s.advance(2);assertEquals(-100,s.rpm(),0);assertEquals(240,s.phase(),eps);
        s.retarget(0,0);s.advance(2);assertEquals(0,s.rpm(),0);assertEquals(0,s.phase(),eps);
        s.advance(5);assertEquals(0,s.phase(),0);
        var stop=new DirectChainState();stop.attach(45);stop.retarget(100,0);stop.advance(2);
        stop.retarget(0,0);stop.advance(2);assertEquals(165,stop.phase(),eps);
    }
    @Test void retargetAndSubdivision(){
        var a=new DirectChainState();a.attach(23);a.retarget(73.5,25.3);var b=a.copy();
        a.advance(.7);for(int i=0;i<70;i++)b.advance(.01);
        assertEquals(a.phase(),b.phase(),eps);double rpm=a.rpm(),torque=a.torque(),phase=a.phase();
        a.retarget(-45.3,70.2);b.retarget(-45.3,70.2);
        assertEquals(rpm,a.rpm(),eps);assertEquals(torque,a.torque(),eps);assertEquals(phase,a.phase(),eps);
        a.advance(2.7);for(int i=0;i<270;i++)b.advance(.01);
        assertEquals(a.rpm(),b.rpm(),eps);assertEquals(a.torque(),b.torque(),eps);assertEquals(a.phase(),b.phase(),eps);
        a.advance(0);assertEquals(b.phase(),a.phase(),eps);
    }
    @Test void independentValuesAndResidual(){
        var s=new DirectChainState();s.attach(45);s.retarget(0,50);s.advance(2);
        assertEquals(50,s.torque(),0);assertEquals(45,s.phase(),0);
        s.retarget(-30,0);s.advance(2);assertEquals(-30,s.rpm(),0);assertEquals(225,s.phase(),eps);
        var residual=DirectChainState.residual(s.rpm(),s.phase());s.detach();
        assertFalse(residual.connected());assertEquals(0,residual.torque(),0);assertEquals(-30,residual.rpm(),0);
        residual.advance(2);assertEquals(0,residual.rpm(),0);assertEquals(45,residual.phase(),eps);
        s.attach(99);assertEquals(225,s.phase(),eps);
    }
    @Test void revisionSnapshotRoundTrip(){
        var s=new DirectChainState();s.attach(23);s.retarget(-73.5,62.5);s.advance(.8);
        var bytes=new ByteArrayOutputStream();s.write(new Writes(new DataOutputStream(bytes)));
        var copy=DirectChainState.readStrict(new Reads(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
        assertTrue(copy.connected());assertEquals(s.phase(),copy.phase(),0);assertEquals(s.rpm(),copy.rpm(),0);
        s.advance(1.5);copy.advance(1.5);assertEquals(s.phase(),copy.phase(),0);assertEquals(s.torque(),copy.torque(),0);
    }
    @Test void inputRanges(){
        assertTrue(DirectChainState.valid(-100000,100000));assertTrue(DirectChainState.valid(0,0));
        assertFalse(DirectChainState.valid(Double.NaN,0));assertFalse(DirectChainState.valid(0,-1));
        assertFalse(DirectChainState.valid(Double.POSITIVE_INFINITY,0));assertFalse(DirectChainState.valid(100001,0));
    }
}
