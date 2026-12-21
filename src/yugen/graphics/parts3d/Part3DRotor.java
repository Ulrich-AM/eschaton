package yugen.graphics.parts3d;

public final class Part3DRotor{
    private double angle,rpm;
    public Part3DRotor(double initialAngle){Part3DDefinition.finite(initialAngle,"angle");angle=wrap(initialAngle);}
    public void setRpm(double value){Part3DDefinition.finite(value,"rpm");rpm=value;}
    public double angle(){return angle;}
    public double rpm(){return rpm;}
    public void advance(double ticks,boolean paused){
        Part3DDefinition.nonnegative(ticks,"ticks");
        if(!paused&&rpm!=0)angle=wrap(angle+wrap(rpm*ticks/10));
    }
    private static double wrap(double value){
        Part3DDefinition.finite(value,"angle");
        double r=value%360;return r<0?r+360:r;
    }
}
