package yugen.content;

import arc.graphics.Color;
import mindustry.type.Liquid;

public final class YugenLiquids{
    public static Liquid steam;
    private YugenLiquids(){}
    public static void load(){steam=new Liquid("steam",Color.valueOf("d5dde5")){{gas=true;}};}
}
