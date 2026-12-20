package yugen.world.blocks.demo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static yugen.world.blocks.demo.TransportVisuals.*;
import yugen.world.blocks.demo.TransportVisuals.Kind;
import yugen.world.blocks.demo.TransportVisuals.Sprite;

class TransportVisualsTest{
    @Test void straightAndFallback(){
        for(int d=0;d<4;d++){
            Sprite expected=new Sprite(0,d*90,false);
            assertEquals(expected,shaft(d,1<<d));
            assertEquals(expected,shaft(d,0));
            assertEquals(expected,shaft(d,15));
            assertEquals(expected,shaft(d,1<<((d+2)&3)));
        }
    }
    @Test void corners(){
        int[] cw={1,4,3,2};
        int[] ccw={1,2,3,4};
        for(int input=0;input<4;input++){
            assertEquals(new Sprite(cw[input],0,false),shaft((input+3)&3,1<<input));
            assertEquals(new Sprite(ccw[input],0,true),shaft((input+1)&3,1<<input));
        }
    }
    @Test void splitterAndJunction(){
        int[] suffix={0,3,2,1};
        for(int d=0;d<4;d++){
            assertEquals(new Sprite(suffix[d],0,false),select(Kind.splitter,d,15));
            assertEquals(new Sprite(0,0,false),select(Kind.junction,d,15));
            for(int face=0;face<4;face++){
                assertEquals(d==face,outputs(Kind.shaft,d,face));
                assertEquals(((d+2)&3)!=face,outputs(Kind.splitter,d,face));
                assertTrue(outputs(Kind.junction,d,face));
            }
        }
    }
}
