package yugen.systems.mechanical;

public record DrillProgress(float progress,int items){
    public static DrillProgress plan(float previous,double delay,double seconds,int oreTiles,double rpm,double ratedRPM,int free){
        if(!Float.isFinite(previous)||previous<0||!Double.isFinite(delay)||delay<=0||
            !Double.isFinite(seconds)||seconds<0||oreTiles<0||!Double.isFinite(rpm)||rpm<0||
            !Double.isFinite(ratedRPM)||ratedRPM<=0||free<0)throw new IllegalArgumentException("drill progress");
        if(free==0||rpm==0||oreTiles==0)return new DrillProgress(previous,0);
        double total=previous+seconds*60*oreTiles*Math.min(1,rpm/ratedRPM);
        if(!Double.isFinite(total))throw new IllegalArgumentException("drill progress overflow");
        int produced=(int)Math.min(free,Math.floor(total/delay));
        float next=produced==free?0:(float)Math.min(Math.nextDown((float)delay),Math.max(0,total-produced*delay));
        return new DrillProgress(next,produced);
    }
}
