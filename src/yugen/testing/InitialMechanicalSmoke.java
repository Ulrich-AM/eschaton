package yugen.testing;

import arc.Core;
import arc.Events;
import arc.files.Fi;
import arc.graphics.PixmapIO;
import arc.graphics.g2d.Draw;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import arc.util.ScreenUtils;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.EventType.*;
import mindustry.game.Team;
import mindustry.world.blocks.environment.Floor;
import yugen.content.YugenBlocks;
import yugen.world.blocks.mechanical.DirectMechanicalBlock.DirectBuild;

public final class InitialMechanicalSmoke{
    private static final String mode=System.getProperty("eschaton.initial.smoke","");
    private static boolean done,configured,invalidSent;
    private static int frames,invalidFrames;
    private InitialMechanicalSmoke(){}
    public static void install(){
        if(mode.equals("server")&&Vars.headless)Events.on(ServerLoadEvent.class,e->Core.app.post(()->{
            world();
            Vars.netServer.openServer();
            Log.info("ESCHATON DIRECT HOST READY");
            Events.run(Trigger.update,()->{
                var source=at(16,16);
                if(source!=null&&source.directRPM()==-40.5&&source.directTorque()==25.5&&at(17,16).displayRPM()<-40.49&&!done){
                    done=true;Log.info("ESCHATON DIRECT SERVER CONFIG PASSED");
                }
            });
        }));
        if(!Vars.headless&&!mode.isEmpty())Events.on(ClientLoadEvent.class,e->Core.app.post(()->{
            if(mode.equals("client")){
                Vars.player.name="ESCHATON mechanical smoke";
                Vars.ui.join.connect("127.0.0.1",6567);
            }else if(mode.equals("local"))world();
            Events.run(Trigger.postDraw,InitialMechanicalSmoke::verify);
        }));
    }
    private static DirectBuild at(int x,int y){
        if(Vars.world.tile(x,y)!=null&&Vars.world.tile(x,y).build instanceof DirectBuild b)return b;
        return null;
    }
    private static void world(){
        Vars.logic.reset();
        Vars.state.rules.waves=false;Vars.state.rules.infiniteResources=true;Vars.state.rules.damageExplosions=false;
        Vars.world.loadGenerator(32,32,tiles->{
            tiles.fill();
            for(var tile:tiles)tile.setFloor((Floor)Blocks.stone);
            tiles.get(16,10).setBlock(Blocks.coreShard,Team.sharded,0);
            tiles.get(16,16).setBlock(YugenBlocks.mechanicalTestSource,Team.sharded,0);
            for(int i=1;i<=2;i++){
                tiles.get(16+i,16).setBlock(YugenBlocks.crudeDriveshaft,Team.sharded,2);
                tiles.get(16-i,16).setBlock(YugenBlocks.crudeDriveshaft,Team.sharded,0);
                tiles.get(16,16+i).setBlock(YugenBlocks.crudeDriveshaft,Team.sharded,3);
                tiles.get(16,16-i).setBlock(YugenBlocks.crudeDriveshaft,Team.sharded,1);
            }
            tiles.get(20,16).setBlock(YugenBlocks.crudeDriveshaft,Team.sharded,0);
            tiles.get(12,18).setBlock(YugenBlocks.mechanicalTestSource,Team.sharded,0);
            tiles.get(13,18).setBlock(YugenBlocks.crudeDriveshaft,Team.sharded,0);
            tiles.get(20,18).setBlock(YugenBlocks.crudeDriveshaft,Team.crux,0);
        });
        at(16,16).apply("30,20");
        at(12,18).directChannel(0).attach(45);
        Vars.logic.play();
        if(!Vars.headless){Vars.player.set(16*8,16*8);Core.camera.position.set(16*8,16*8);}
    }
    private static void verify(){
        if(done||!Vars.state.isGame()||Vars.world.isGenerating())return;
        DirectBuild source=at(16,16),first=at(17,16),second=at(18,16),stopped=at(13,18);
        if(source==null||first==null||second==null||stopped==null)return;
        if(mode.equals("client")&&!Vars.net.client())return;
        if(!Double.isFinite(first.displayPhase())||first.displayPhase()!=second.displayPhase()||Math.abs(stopped.displayPhase()-45)>1e-6)return;
        if(!configured){
            if(first.displayRPM()<29.99||Math.abs(first.displayTorque()-20)>1e-4)return;
            if(mode.equals("client")&&(!Double.isNaN(at(20,18).displayPhase())||Vars.player.dead()))return;
            if(mode.equals("client")){
                if(!invalidSent){source.configure("NaN,5");invalidSent=true;return;}
                if(++invalidFrames<30)return;
                if(source.directRPM()!=30||source.directTorque()!=20)throw new IllegalStateException("invalid configuration changed source");
                source.configure("-40.5,25.5");configured=true;return;
            }
        }else if(first.displayRPM()>-40.49||Math.abs(first.displayTorque()-25.5)>1e-4)return;
        int[][] positions={{17,16},{18,16},{15,16},{14,16},{16,17},{16,18},{16,15},{16,14},{20,16},{13,18}};
        for(int[] pos:positions){
            var b=at(pos[0],pos[1]);
            if(b==null||!Double.isFinite(b.renderedPhase()))return;
            if(Math.abs(b.renderedPhase()-b.displayPhase())>1e-6)return;
        }
        if(++frames<5)return;
        int bars=0;for(var bar:YugenBlocks.crudeDriveshaft.listBars()){if(bar.get(first)==null)throw new IllegalStateException("missing shaft bar");bars++;}
        if(bars!=4)throw new IllegalStateException("expected exactly four shaft bars");
        Table table=new Table();source.buildConfiguration(table);
        int fields=0;for(var child:table.getChildren())if(child instanceof TextField)fields++;
        if(fields!=2)throw new IllegalStateException("expected two native source text fields");
        String capture=System.getProperty("eschaton.initial.capture");
        if(capture!=null){
            Draw.flush();
            var pix=ScreenUtils.getFrameBufferPixmap(0,0,Core.graphics.getWidth(),Core.graphics.getHeight(),true);
            try{PixmapIO.writePng(new Fi(capture),pix);}finally{pix.dispose();}
        }
        done=true;Log.info(mode.equals("client")?"ESCHATON DIRECT MULTIPLAYER PASSED":"ESCHATON DIRECT GRAPHICAL PASSED");
    }
}
