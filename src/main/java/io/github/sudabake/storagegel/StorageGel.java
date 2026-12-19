package io.github.sudabake.storagegel;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.registries.*;

@Mod(StorageGel.ID)
public final class StorageGel {
    public static final String ID = "storagegel";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredBlock<GelBlock> BLOCK = BLOCKS.register("storage_gel", GelBlock::new);
    public static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GelEntity>> TYPE =
        TYPES.register("storage_gel", () -> BlockEntityType.Builder.of(GelEntity::new, BLOCK.get()).build(null));

    public StorageGel(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener(StorageGel::capabilities);
        bus.addListener(StorageGel::creative);
        NeoForge.EVENT_BUS.addListener(GelBlock::attack);
        NeoForge.EVENT_BUS.addListener(GelBlock::finishBreak);
        NeoForge.EVENT_BUS.addListener(StorageGel::reload);
    }
    private static void reload(OnDatapackSyncEvent e) {
        if (e.getPlayer() == null) GelEntity.recipeVersion++;
    }
    private static void creative(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) e.accept(ITEM.get());
    }
    private static void capabilities(RegisterCapabilitiesEvent e) {
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TYPE.get(), (gel, face) -> gel);
        if (ModList.get().isLoaded("ae2")) StorageShield.register(e);
    }
    // Keep optional AE classes out of common class loading.
    private static final class StorageShield {
        static void register(RegisterCapabilitiesEvent e) {
            appeng.api.storage.MEStorage empty = () -> BLOCK.get().getName();
            e.registerBlockEntity(appeng.api.AECapabilities.ME_STORAGE, TYPE.get(), (gel, side) -> empty);
        }
    }
}
