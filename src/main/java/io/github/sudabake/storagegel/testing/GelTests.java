package io.github.sudabake.storagegel.testing;

import io.github.sudabake.storagegel.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.fan.*;
import com.simibubi.create.content.kinetics.fan.processing.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.capabilities.Capabilities;

@EventBusSubscriber(modid="storagegel")
@PrefixGameTestTemplate(false)
public class GelTests {
    @SubscribeEvent public static void register(RegisterGameTestsEvent e) {
        if(Boolean.getBoolean("storagegel.tests")) {
            e.register(GelTests.class);
            if(net.neoforged.fml.ModList.get().isLoaded("ae2")) e.register(CompatChecks.class);
        }
    }
    static final BlockPos P=new BlockPos(3,2,3);
    static GelEntity setup(GameTestHelper h) {
        h.setBlock(P,StorageGel.BLOCK.get());
        return h.getBlockEntity(P);
    }
    static void input(GelEntity g,Item item,int n) {
        if(!g.insertItem(0,new ItemStack(item,n),false).isEmpty()) throw new AssertionError("input rejected");
    }
    static void fire(GelEntity g) {
        g.process(AllFanProcessingTypes.BLASTING,1);
        g.process(AllFanProcessingTypes.BLASTING,100000);
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void outputs(GameTestHelper h) {
        var g=setup(h);
        input(g,Items.DIAMOND,1); input(g,Items.SAND,64); fire(g);
        h.assertTrue(g.inputs()==1 && g.products()==64,"blasting protected diamond and made glass");
        for(Direction side:Direction.values()) {
            var pipe=h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,g.getBlockPos(),side);
            h.assertTrue(pipe!=null && pipe.insertItem(0,new ItemStack(Items.SAND),true).isEmpty(),"input "+side);
            h.assertTrue(pipe.extractItem(0,1,false).isEmpty() && pipe.extractItem(1,10,true).is(Items.GLASS),"output "+side);
        }
        h.assertTrue(g.inputs()==1 && g.products()==64,"simulation changed contents");
        h.assertTrue(g.extractItem(1,7,false).getCount()==7,"partial extract");
        h.setBlock(P.east(),Blocks.CHEST);
        g.toggle(Direction.WEST);
        h.assertTrue(g.products()==57,"blocked output lost items");
        g.toggle(Direction.EAST);
        h.assertTrue(g.products()==0 && g.inputs()==1 && g.outlet()==Direction.EAST,"switch output");
        var chest=h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,g.getBlockPos().east(),Direction.WEST);
        h.assertTrue(chest.getStackInSlot(0).getCount()==57,"chest missing partial output");
        g.toggle(Direction.EAST);
        h.assertTrue(g.outlet()==null,"close hole");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void saveAndTake(GameTestHelper h) {
        var g=setup(h); input(g,Items.SAND,20); fire(g); input(g,Items.DIAMOND,1);
        var l=h.getLevel(); var tag=g.saveWithoutMetadata(l.registryAccess());
        g.loadWithComponents(tag,l.registryAccess());
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var bag=player.getInventory();
        for(int i=0;i<36;i++) bag.setItem(i,new ItemStack(Items.DIRT,64));
        bag.setItem(0,new ItemStack(Items.GLASS,56));
        g.take(player);
        h.assertTrue(g.products()==12 && g.inputs()==1,"partial pickup");
        g.take(player);
        h.assertTrue(g.products()==12 && g.inputs()==1,"full bag");
        bag.clearContent(); g.take(player);
        h.assertTrue(g.products()==0 && g.inputs()==1,"product priority");
        g.take(player); h.assertTrue(g.inputs()==0 && bag.countItem(Items.DIAMOND)==1,"retrieve inputs");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void dropNow(GameTestHelper h) {
        var g=setup(h);
        for(int i=0;i<20;i++) input(g,Items.SAND,64);
        h.assertTrue(g.groups()==20,"20 stacks");
        input(g,Items.DIAMOND,1);
        h.assertTrue(g.groups()==21,"21 stacks");
        h.getLevel().destroyBlock(g.getBlockPos(),true);
        var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(g.getBlockPos()).inflate(.6));
        h.assertTrue(drops.stream().mapToInt(d->d.getItem().getCount()).sum()==1282,"all items dropped in same tick including block");
        h.assertTrue(drops.stream().anyMatch(d->ItemStack.isSameItemSameComponents(d.getItem(),StorageGel.ITEM.toStack())),"clean block");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel",timeoutTicks=100)
    public static void realAirCurrent(GameTestHelper h) {
        var g=setup(h); input(g,Items.SAND,1);
        var pos=P.west(2);
        h.setBlock(pos,AllBlocks.ENCASED_FAN.getDefaultState().setValue(DirectionalBlock.FACING,Direction.EAST));
        h.setBlock(P.west(),Blocks.LAVA);
        EncasedFanBlockEntity fan=h.getBlockEntity(pos);
        fan.setSpeed(256);
        var air=fan.getAirCurrent();
        air.rebuild();
        h.assertTrue(air.bounds.contains(g.getBlockPos().east().getCenter()),"wind must pass through gel "+air.bounds);
        h.assertTrue(air.getTypeAt(1.5f)==AllFanProcessingTypes.BLASTING,"lava segment");
        for(int i=0;i<150;i++) air.tick();
        h.assertTrue(g.inputs()==1,"finished early");
        air.tick();
        h.assertTrue(g.products()==1,"real fan did not process gel "+g.saveWithoutMetadata(h.getLevel().registryAccess())+" ticking="+h.getLevel().shouldTickBlocksAt(g.getBlockPos()));
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void componentsSurvive(GameTestHelper h) {
        var g=setup(h);
        var gem=new ItemStack(Items.DIAMOND,3);
        gem.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("kept"));
        input(g,Items.DIAMOND,1); g.insertItem(0,gem,false);
        h.assertTrue(g.groups()==2,"different components merged");
        var reg=h.getLevel().registryAccess();
        g.loadWithComponents(g.saveWithoutMetadata(reg),reg);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        g.take(player);
        h.assertTrue(player.getInventory().countItem(Items.DIAMOND)==4 &&
            player.getInventory().items.stream().anyMatch(s->s.getCount()==3 && ItemStack.isSameItemSameComponents(gem,s)),"metadata changed");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void washEquivalence(GameTestHelper h) {
        var g=setup(h);
        long a=0,b=0;
        var level=h.getLevel();
        var wind=AllFanProcessingTypes.SPLASHING;
        // Run both implementations against the same random stream in this disposable world.
        level.random.setSeed(985327L);
        for(int i=0;i<64;i++) for(ItemStack out:wind.process(new ItemStack(Items.GRAVEL,64),level)) {
            if(out.is(Items.FLINT)) a+=out.getCount();
            if(out.is(Items.IRON_NUGGET)) b+=out.getCount();
        }
        for(int i=0;i<64;i++) input(g,Items.GRAVEL,64);
        g.process(wind,1);
        level.random.setSeed(985327L);
        g.process(wind,1000);
        while(g.products()>0) {
            var s=g.extractItem(1,64,false);
            if(s.is(Items.FLINT)) a-=s.getCount();
            if(s.is(Items.IRON_NUGGET)) b-=s.getCount();
        }
        h.assertTrue(a==0 && b==0 && g.inputs()==0,"bulk RNG diverged "+a+", "+b);
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void groundComparison(GameTestHelper h) {
        var g=setup(h);
        for(int count:new int[]{1,16,17,64}) {
            var ground=new ItemEntity(h.getLevel(),0,0,0,new ItemStack(Items.SAND,count));
            input(g,Items.SAND,count);
            int calls=0;
            while(ground.getItem().is(Items.SAND) && calls++<1000) {
                h.assertTrue(g.inputs()==count,"gel completed before ground items "+count);
                FanProcessing.applyProcessing(ground,AllFanProcessingTypes.BLASTING);
                g.process(AllFanProcessingTypes.BLASTING,1);
            }
            h.assertTrue(ground.getItem().is(Items.GLASS) && g.inputs()==0 && g.products()==count,"timing "+count);
            g.extractItem(1,64,false);
        }
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void parallelWash(GameTestHelper h) {
        var g=setup(h);
        for(int i=0;i<10;i++) input(g,Items.GRAVEL,64);
        input(g,Items.DIAMOND,1);
        for(int i=0;i<600;i++) g.process(AllFanProcessingTypes.SPLASHING,1);
        h.assertTrue(g.inputs()==641,"early completion");
        g.process(AllFanProcessingTypes.SPLASHING,1);
        h.assertTrue(g.inputs()==1 && g.products()>0,"10 batches in parallel");
        for(int i=1;i<g.getSlots();i++) h.assertTrue(g.getStackInSlot(i).is(Items.IRON_NUGGET)||g.getStackInSlot(i).is(Items.FLINT),"gravel output");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void timedReload(GameTestHelper h) {
        var g=setup(h);
        input(g,Items.SAND,16);
        g.process(AllFanProcessingTypes.BLASTING,1);
        input(g,Items.SAND,1);
        var provider=h.getLevel().registryAccess();
        g.loadWithComponents(g.saveWithoutMetadata(provider),provider);
        for(int i=0;i<150;i++) g.process(AllFanProcessingTypes.BLASTING,1);
        h.assertTrue(g.products()==17 && g.inputs()==0,"surviving stack lost progress");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void warning(GameTestHelper h) {
        var g=setup(h);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        for(int i=0;i<20;i++) input(g,Items.ENDER_PEARL,16);
        for(int i=0;i<3;i++) {
            if(i==1) input(g,Items.ENDER_PEARL,1);
            player.setShiftKeyDown(i==2);
            var e=new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(h.getLevel(),g.getBlockPos(),g.getBlockState(),player);
            GelBlock.finishBreak(e);
            h.assertTrue(e.isCanceled()==(i==1),"guard failed at "+i);
        }
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void bulk(GameTestHelper h) {
        var g=setup(h);
        long start=System.nanoTime();
        for(int i=0;i<10000;i++) input(g,Items.GRAVEL,64);
        var tag=g.saveWithoutMetadata(h.getLevel().registryAccess());
        long mid=System.nanoTime();
        for(int i=0;i<600;i++) g.process(AllFanProcessingTypes.SPLASHING,1);
        long last=System.nanoTime();
        g.process(AllFanProcessingTypes.SPLASHING,1);
        long finish=System.nanoTime();
        h.assertTrue(g.inputs()==0 && g.products()>0 && tag.getList("Items",10).size()==1,"bulk failed");
        System.out.printf("GEL_BULK inputs=640000 outputs=%d insert=%.2fms advance600=%.2fms last=%.2fms%n",g.products(),(mid-start)/1e6,(last-mid)/1e6,(finish-last)/1e6);
        var player=h.makeMockPlayer(GameType.CREATIVE);
        for(int i=0;i<36;i++) player.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        long n=g.products(); g.take(player); h.assertTrue(n==g.products(),"creative full deleted contents");
        while(g.products()>0) g.extractItem(1,64,false);
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void blockedReceiver(GameTestHelper h) {
        var g=setup(h);
        h.setBlock(P.east(),Blocks.CHEST);
        var chest=h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,g.getBlockPos().east(),Direction.WEST);
        for(int i=0;i<chest.getSlots();i++) chest.insertItem(i,new ItemStack(Items.GLASS,i==0?60:64),false);
        g.toggle(Direction.EAST); input(g,Items.SAND,64); fire(g);
        h.assertTrue(g.products()==60,"receiver accepted only 4");
        h.assertTrue(g.extractItem(1,10,false).getCount()==10,"pipe should still extract");
        chest.extractItem(0,64,false);
        h.succeedWhen(()->h.assertTrue(g.products()==0 && chest.getStackInSlot(0).getCount()==50,"blocked output did not resume"));
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void crossedFans(GameTestHelper h) {
        var g=setup(h);
        input(g,Items.BEEF,1);
        for(int i=0;i<151;i++) {
            g.process(AllFanProcessingTypes.SMOKING,1);
            g.process(AllFanProcessingTypes.BLASTING,1);
        }
        h.assertTrue(g.extractItem(1,1,false).is(Items.COOKED_BEEF),"destruction-only fan interfered");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void otherWind(GameTestHelper h) {
        var g=setup(h);
        input(g,Items.BEEF,1); input(g,Items.SAND,1);
        g.process(AllFanProcessingTypes.SMOKING,1); g.process(AllFanProcessingTypes.SMOKING,1000);
        h.assertTrue(g.extractItem(1,64,false).is(Items.COOKED_BEEF),"smoking");
        g.process(AllFanProcessingTypes.HAUNTING,1); g.process(AllFanProcessingTypes.HAUNTING,1000);
        h.assertTrue(g.extractItem(1,64,false).is(Items.SOUL_SAND),"haunting");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="storagegel")
    public static void captures(GameTestHelper h) {
        var g=setup(h);
        var drop=h.spawnItem(Items.DIAMOND,P.getCenter().toVector3f().x,P.getY()+.5f,P.getZ()+.5f);
        h.succeedWhen(()->h.assertTrue(!drop.isAlive() && g.inputs()==1,"drop was not captured"));
    }
}
