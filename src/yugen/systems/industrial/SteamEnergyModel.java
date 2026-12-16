package yugen.systems.industrial;

public record SteamEnergyModel(double quantity,double slope,double efficiency,double coefficient,double minimumPressure,double intake,double seconds){
    public SteamEnergyModel{
        for(double v:new double[]{quantity,slope,efficiency,coefficient,minimumPressure,intake,seconds})
            if(!Double.isFinite(v)||v<0)throw new IllegalArgumentException("steam energy");
        if(slope<=0||coefficient<=0||efficiency>1||!Double.isFinite(efficiency*coefficient*slope*quantity*quantity))
            throw new IllegalArgumentException("steam energy range");
    }
    public double maximum(){
        double limit=Math.max(0,Math.min(quantity,Math.min(intake*seconds,quantity-minimumPressure/slope)));
        double next=quantity-limit;
        if(quantity-next>limit||slope*next<minimumPressure&&limit>0)next=Math.nextUp(next);
        return Math.max(0,quantity-next);
    }
    public double work(double x){
        if(!Double.isFinite(x)||x<0||x>quantity)throw new IllegalArgumentException("extraction");
        return efficiency*coefficient*slope*x*(quantity-x*.5);
    }
    public double budget(){return work(maximum());}
    public double power(){
        if(seconds==0)return 0;
        double available=budget(),p=available/seconds;
        if(!Double.isFinite(p))return 0;
        return p*seconds>available?Math.nextDown(p):p;
    }
    public double expenditure(double requested){
        if(!Double.isFinite(requested)||requested<0||requested>budget())throw new IllegalArgumentException("work budget");
        if(requested==0)return 0;
        double c=efficiency*coefficient*slope;
        double z=requested/c,disc=quantity*quantity-2*z;
        if(c<=0||disc<0||!Double.isFinite(z))throw new IllegalArgumentException("inverse");
        double x=2*z/(quantity+Math.sqrt(disc));
        double next=quantity-x;
        //round the debit upward by one storage ulp if needed to fund the work
        if(work(quantity-next)<requested)next=Math.nextDown(next);
        if(quantity-next>maximum())next=quantity-maximum();
        double actual=quantity-next;
        if(actual<=0||actual>maximum()||next<0||slope*next<minimumPressure||work(actual)<requested||work(actual)-requested>Math.max(requested*1e-8,Math.ulp(requested)*8))
            throw new IllegalArgumentException("unrepresentable work");
        return actual;
    }
}
