package yugen.systems;

import arc.Events;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType.Trigger;
import yugen.systems.mechanical.MechanicalManager;
import yugen.systems.pressure.PressureManager;
import yugen.systems.industrial.PumpInteraction;
import yugen.systems.industrial.IndustrialTelemetry;

public final class IndustrialSimulation{
    private static boolean installed;
    private IndustrialSimulation(){}
    public static void install(){
        if(installed)return;installed=true;
        MechanicalManager.instance.install();yugen.systems.mechanical.DirectMechanicalTelemetry.install();PressureManager.instance.install();PumpInteraction.install();IndustrialTelemetry.install();
        Events.run(Trigger.afterGameUpdate,IndustrialSimulation::update);
    }
    public static void step(double seconds){
        if(Vars.net.client()||!Vars.state.isGame()||Vars.state.isPaused()||Vars.state.isEditor()||Vars.world.isGenerating()||
            !Double.isFinite(seconds)||seconds<=0)return;
        PumpInteraction.advance(seconds);
        PressureManager.instance.prepare();
        MechanicalManager.instance.step(seconds);
        PressureManager.instance.step(seconds);
    }
    private static void update(){
        if(Vars.net.client()||!Vars.state.isGame()||Vars.state.isPaused()||Vars.state.isEditor()||
            Vars.world.isGenerating()||!Float.isFinite(Time.delta)||Time.delta<=0)return;
        int steps=Math.max(1,Math.min(16,(int)Math.ceil(Time.delta)));
        double seconds=Time.delta/60d/steps;
        for(int i=0;i<steps;i++){
            step(seconds);
        }
    }
}
