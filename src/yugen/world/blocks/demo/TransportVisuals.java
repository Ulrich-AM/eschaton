package yugen.world.blocks.demo;

//native directions are east north west south
public final class TransportVisuals{
    private TransportVisuals(){}
    public enum Kind{shaft, splitter, junction}
    public record Sprite(int suffix, int degrees, boolean flipY){}
    private static final Sprite[] straight={new Sprite(0,0,false),new Sprite(0,90,false),new Sprite(0,180,false),new Sprite(0,270,false)};
    private static final Sprite[] clockwise={new Sprite(1,0,false),new Sprite(4,0,false),new Sprite(3,0,false),new Sprite(2,0,false)};
    private static final Sprite[] counterclockwise={new Sprite(1,0,true),new Sprite(2,0,true),new Sprite(3,0,true),new Sprite(4,0,true)};
    private static final Sprite[] splitter={new Sprite(0,0,false),new Sprite(3,0,false),new Sprite(2,0,false),new Sprite(1,0,false)};

    public static boolean outputs(Kind kind,int rotation,int direction){
        return switch(kind){
            case shaft -> rotation==direction;
            case splitter -> ((rotation+2)&3)!=direction;
            case junction -> true;
        };
    }
    //mask bits describe incoming travel rather than the side of the shaft
    public static Sprite shaft(int output,int inputMask){
        inputMask &= 15 & ~(1<<((output+2)&3));
        if(Integer.bitCount(inputMask)!=1)return straight[output];
        int input=Integer.numberOfTrailingZeros(inputMask);
        if(input==output)return straight[output];
        return output==((input+3)&3)?clockwise[input]:counterclockwise[input];
    }
    public static Sprite select(Kind kind,int rotation,int inputMask){
        return switch(kind){
            case shaft -> shaft(rotation,inputMask);
            case splitter -> splitter[rotation];
            case junction -> straight[0];
        };
    }
}
