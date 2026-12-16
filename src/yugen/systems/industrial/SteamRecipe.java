package yugen.systems.industrial;

public record SteamRecipe(int coal,double credit,double water,double steam){
    public static SteamRecipe plan(double credit,int coal,double batch,double ratio,double limit,double water,double headroom){
        for(double x:new double[]{credit,batch,ratio,limit,water,headroom})
            if(!Double.isFinite(x)||x<0)throw new IllegalArgumentException("recipe");
        if(batch<=0||ratio<=0||credit>batch||coal<0)throw new IllegalArgumentException("recipe");
        double x=Math.min(Math.min(limit,water/ratio),Math.min(headroom,credit+coal*batch));
        if(x<=0)return new SteamRecipe(0,credit,0,0);
        int n=(int)Math.ceil(Math.max(0,x-credit)/batch);
        n=Math.min(coal,n);
        x=Math.min(x,credit+n*batch);
        return new SteamRecipe(n,credit+n*batch-x,x*ratio,x);
    }
}
