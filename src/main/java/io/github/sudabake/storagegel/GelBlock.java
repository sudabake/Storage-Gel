package io.github.sudabake.storagegel;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class GelBlock extends Block implements EntityBlock, IWrenchable {
    private static final TagKey<Item> WRENCH = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:tools/wrench"));
    public GelBlock() {
        super(Properties.of().strength(0.65f).sound(SoundType.SLIME_BLOCK).noCollission().noOcclusion()
            .pushReaction(PushReaction.BLOCK).isSuffocating((s,l,p)->false).isViewBlocking((s,l,p)->false));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new GelEntity(pos,state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide ? null : (world,pos,state,be) -> ((GelEntity)be).tick();
    }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext ctx) { return Shapes.block(); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext ctx) { return Shapes.empty(); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override protected void entityInside(BlockState state, Level level, BlockPos pos, Entity e) {
        if (!e.isAlive()) return;
        if (e instanceof ItemEntity drop) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof GelEntity gel) gel.capture(drop);
        } else if (e instanceof LivingEntity) {
            e.makeStuckInBlock(state, new Vec3(.54,.36,.54));
            e.resetFallDistance();
        }
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(WRENCH)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof GelEntity gel) gel.toggle(hit.getDirection());
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public InteractionResult onWrenched(BlockState s, UseOnContext ctx) {
        Level l=ctx.getLevel();
        if (!l.isClientSide && l.getBlockEntity(ctx.getClickedPos()) instanceof GelEntity gel) gel.toggle(ctx.getClickedFace());
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override public InteractionResult onSneakWrenched(BlockState s, UseOnContext ctx) { return onWrenched(s,ctx); }
    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!l.isClientSide && l.getBlockEntity(pos) instanceof GelEntity gel) gel.take(player);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected void onRemove(BlockState old, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!old.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof GelEntity gel)
            gel.spill();
        super.onRemove(old,level,pos,next,moving);
    }
    @Override protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        return level.getBlockEntity(pos) instanceof GelEntity gel && gel.triggerEvent(id,param);
    }
    public static void attack(PlayerInteractEvent.LeftClickBlock e) {
        if (e.getAction()!=PlayerInteractEvent.LeftClickBlock.Action.START || e.getLevel().isClientSide) return;
        if(e.getLevel().hasChunkAt(e.getPos()) && e.getLevel().getBlockState(e.getPos()).is(StorageGel.BLOCK.get())
                && guard(e.getEntity(),e.getPos())) {
            e.setCanceled(true);
            if(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) {
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(e.getLevel(),e.getPos()));
                if(e.getLevel().getBlockEntity(e.getPos()) instanceof GelEntity g) p.connection.send(g.getUpdatePacket());
            }
        }
    }
    public static void finishBreak(BlockEvent.BreakEvent e) {
        if (e.getState().is(StorageGel.BLOCK.get()) && guard(e.getPlayer(), e.getPos())) e.setCanceled(true);
    }
    private static boolean guard(Player player, BlockPos pos) {
        if (player==null || player.isShiftKeyDown() || player.level().isClientSide ||
                !(player.level().getBlockEntity(pos) instanceof GelEntity gel)) return false;
        long groups = gel.groups();
        if (groups<=20) return false;
        if (gel.warn(player)) {
            player.displayClientMessage(Component.translatable("message.storagegel.warning",groups), false);
            player.level().blockEvent(pos,StorageGel.BLOCK.get(),1,0);
        }
        return true;
    }
}
