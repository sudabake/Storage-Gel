package io.github.sudabake.storagegel.testing;

import appeng.api.AECapabilities;
import appeng.api.stacks.AEItemKey;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import net.minecraft.world.level.block.*;
import static io.github.sudabake.storagegel.testing.GelTests.*;
@PrefixGameTestTemplate(false)
public class CompatChecks {
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void storageGate(GameTestHelper h) {
        var g=setup(h);
        input(g,Items.SAND,4); fire(g); input(g,Items.DIAMOND,1);
        for(var side:Direction.values()) {
            var store=h.getLevel().getCapability(AECapabilities.ME_STORAGE,g.getBlockPos(),side);
            h.assertTrue(store!=null && store.getAvailableStacks().isEmpty(),"AE lists gel");
            h.assertTrue(store.insert(AEItemKey.of(Items.DIAMOND),64,Actionable.MODULATE,IActionSource.empty())==0,"storage bus inserted");
            h.assertTrue(store.extract(AEItemKey.of(Items.GLASS),1,Actionable.MODULATE,IActionSource.empty())==0,"storage bus extracted");
        }
        h.assertTrue(g.inputs()==1 && g.products()==4,"unexpected inventory change");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void brassFan(GameTestHelper h) {
        if(!net.neoforged.fml.ModList.get().isLoaded("createmoremachines")) { h.succeed(); return; }
        var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.parse("createmoremachines:brass_encased_fan"));
        var g=setup(h); input(g,Items.SAND,1);
        h.setBlock(P.west(2),block.defaultBlockState().setValue(DirectionalBlock.FACING,Direction.EAST));
        h.setBlock(P.west(),Blocks.LAVA);
        EncasedFanBlockEntity fan=h.getBlockEntity(P.west(2));
        fan.setSpeed(256); var air=fan.getAirCurrent(); air.rebuild();
        for(int i=0;i<19;i++) air.tick();
        h.assertTrue(g.inputs()==1,"brass early");
        air.tick(); h.assertTrue(g.products()==1,"brass speed 8");
        h.succeed();
    }
}
