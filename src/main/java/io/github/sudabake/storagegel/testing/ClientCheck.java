package io.github.sudabake.storagegel.testing;

import io.github.sudabake.storagegel.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="storagegel",value=Dist.CLIENT)
public class ClientCheck {
    private static int ticks,watch;
    private static boolean started;
    private static final BlockPos POS=new BlockPos(0,80,0);
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("storagegel.smoke")) return;
        var mc=Minecraft.getInstance();
        if(++watch>1900) { System.err.println("GEL_SMOKE_TIMEOUT"); mc.stop(); return; }
        if(!started && mc.getOverlay()==null) {
            started=true;
            mc.options.pauseOnLostFocus=false;
            mc.options.renderDistance().set(5);
            mc.setScreen(new TitleScreen());
            mc.createWorldOpenFlows().createFreshLevel("GelCheck-"+System.currentTimeMillis(),
                new LevelSettings("GelCheck", GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                new WorldOptions(222L,false,false), a->a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
        var server=mc.getSingleplayerServer();
        if(mc.level==null||mc.player==null||server==null||mc.getOverlay()!=null) return;
        ticks++;
        if(ticks==10) {
            mc.options.hideGui=true;
            server.execute(()->{
                var l=server.overworld();
                var player=server.getPlayerList().getPlayers().getFirst();
                l.setDayTime(4000);
                for(BlockPos p:BlockPos.betweenClosed(POS.offset(-12,-1,-12),POS.offset(12,-1,12)))
                    l.setBlockAndUpdate(p,Blocks.SMOOTH_STONE.defaultBlockState());
                player.connection.teleport(1.26,80,2.07,154,32);
                l.setBlockAndUpdate(POS,StorageGel.BLOCK.get().defaultBlockState());
                var g=(GelEntity)l.getBlockEntity(POS);
                g.insertItem(0,new ItemStack(Items.AMETHYST_SHARD),false);
                g.insertItem(0,new ItemStack(Items.IRON_INGOT),false);
                g.insertItem(0,new ItemStack(Items.EMERALD),false);
            });
        }
        if(ticks==90 || ticks==145 || ticks==181) {
            var g=(GelEntity)mc.level.getBlockEntity(POS);
            if(g==null || g.display.size()!=3 || (ticks==145 && g.outlet()!=Direction.SOUTH))
                throw new AssertionError("Missing client inventory or aperture");
            Screenshot.grab(mc.gameDirectory,"check-"+ticks+".png",mc.getMainRenderTarget(),msg->{});
        }
        if(ticks==102) server.execute(()->((GelEntity)server.overworld().getBlockEntity(POS)).toggle(Direction.SOUTH));
        if(ticks==178) server.execute(()->server.overworld().blockEvent(POS,StorageGel.BLOCK.get(),1,0));
        if(ticks==205) { org.slf4j.LoggerFactory.getLogger("StorageGelChecks").info("GEL_CLIENT_PASSED"); mc.stop(); }
    }
}
