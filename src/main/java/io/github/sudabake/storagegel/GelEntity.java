package io.github.sudabake.storagegel;

import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.*;
import java.util.*;

public final class GelEntity extends BlockEntity implements IItemHandler {
    static int recipeVersion;
    private Ledger contents=new Ledger();
    private final WindWork work=new WindWork();
    private final Map<UUID,Long> warned=new HashMap<>();
    private Direction outlet;
    private boolean busy, removed, update;
    private long nextPush;
    // Client presentation is bounded independently of inventory size.
    public final List<ItemStack> display=new ArrayList<>();
    public Direction previous;
    public long flashUntil, transition=-100, windUntil=-100;
    private long lastWind=-100;

    public GelEntity(BlockPos pos, BlockState state) { super(StorageGel.TYPE.get(),pos,state); }
    public Direction outlet() { return outlet; }
    public long groups() { return contents.groups(); }
    public long inputs() { return contents.rawCount; }
    public long products() { return contents.readyCount; }
    private boolean blocked() { return busy || removed || isRemoved() || level==null || level.isClientSide; }

    @Override public void onLoad() { super.onLoad(); FanBridge.track(this,true); }
    @Override public void setRemoved() { FanBridge.track(this,false); super.setRemoved(); }
    @Override public void onChunkUnloaded() { FanBridge.track(this,false); super.onChunkUnloaded(); }
    private void changed() { setChanged(); update=true; }
    private void sync() {
        update=false;
        level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
    }
    boolean warn(Player player) {
        long now=level.getGameTime();
        warned.values().removeIf(t -> t<=now);
        return warned.putIfAbsent(player.getUUID(),now+40)==null;
    }
    @Override public boolean triggerEvent(int id,int param) {
        if(id==1) { flashUntil=level.getGameTime()+10; return true; }
        if(id==2) { windUntil=level.getGameTime()+24; return true; }
        return super.triggerEvent(id,param);
    }
    public void toggle(Direction side) {
        if(blocked()) return;
        outlet=outlet==side ? null : side;
        level.playSound(null,worldPosition,SoundEvents.SLIME_BLOCK_BREAK,SoundSource.BLOCKS,.52f,outlet==null?.76f:1.26f);
        changed(); sync(); push();
    }
    @Override public int getSlots() { return contents.slots(); }
    @Override public int getSlotLimit(int slot) { return slot==0?Integer.MAX_VALUE:Math.max(64,getStackInSlot(slot).getMaxStackSize()); }
    @Override public ItemStack getStackInSlot(int slot) {
        return removed ? ItemStack.EMPTY : contents.output(slot,Integer.MAX_VALUE,false);
    }
    @Override public boolean isItemValid(int slot, ItemStack stack) { return slot==0 && !stack.isEmpty(); }
    private boolean fits(ItemStack stack) {
        return stack.getCount()<=Long.MAX_VALUE-contents.rawCount-contents.readyCount;
    }
    @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
        if(blocked() || !isItemValid(slot,stack) || !fits(stack)) return stack;
        if(!simulate) { FanBridge.track(this,true); contents.add(stack,"",0); changed(); }
        return ItemStack.EMPTY;
    }
    @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
        if(blocked()) return ItemStack.EMPTY;
        ItemStack taken=contents.output(slot,amount,!simulate);
        if(!simulate && !taken.isEmpty()) changed();
        return taken;
    }
    void capture(ItemEntity drop) {
        if(blocked() || !drop.isAlive() || drop.getItem().isEmpty() || !fits(drop.getItem())) return;
        CompoundTag current=drop.getPersistentData().getCompound("CreateData").getCompound("Processing");
        FanBridge.track(this,true);
        contents.add(drop.getItem(), current.getString("Type"), Math.max(0,current.getInt("Time")));
        drop.discard();
        changed();
    }
    public void process(FanProcessingType type,int speed) {
        if(blocked() || inputs()==0) return;
        long before=inputs();
        busy=true;
        try {
            if(!work.advance(level,contents,type,speed)) return;
            setChanged();
            if(level.getGameTime()-lastWind>=20) {
                lastWind=level.getGameTime();
                level.blockEvent(worldPosition,getBlockState().getBlock(),2,0);
            }
        } finally { busy=false; }
        if(inputs()!=before) { changed(); push(); }
    }
    void tick() {
        if(outlet!=null && products()>0 && level.getGameTime()>=nextPush) push();
        if(update) sync();
    }
    private void push() {
        if(blocked() || outlet==null || products()==0) return;
        nextPush=level.getGameTime()+8;
        var targetPos=worldPosition.relative(outlet);
        if(!level.hasChunkAt(targetPos)) return;
        busy=true;
        try {
            var dest=level.getCapability(Capabilities.ItemHandler.BLOCK,targetPos,outlet.getOpposite());
            if(dest==null || dest==this) return;
            for(var key:List.copyOf(contents.ready.keySet())) {
                while(contents.ready.containsKey(key)) {
                    int n=(int)Math.min(key.one.getMaxStackSize(),contents.ready.get(key));
                    var remainder=ItemHandlerHelper.insertItem(dest,key.one.copyWithCount(n),false);
                    int accepted=n-remainder.getCount();
                    if(accepted<=0 || accepted>n) break;
                    contents.debit(key,accepted);
                    changed();
                    if(accepted<n) break;
                }
            }
        } finally { busy=false; }
    }
    private static int give(Player player,ItemStack stack) {
        // Inventory.add discards excess in creative. Only commit slots with real room.
        var inv=player.getInventory();
        int n=stack.getCount();
        while(!stack.isEmpty()) {
            int i=inv.getSlotWithRemainingSpace(stack);
            if(i<0) i=inv.getFreeSlot();
            if(i<0) break;
            ItemStack existing=inv.getItem(i);
            int amount=Math.min(stack.getCount(),Math.min(inv.getMaxStackSize(),stack.getMaxStackSize())-existing.getCount());
            if(amount<=0) break;
            inv.setItem(i,stack.copyWithCount(existing.getCount()+amount));
            stack.shrink(amount);
        }
        if(n!=stack.getCount()) inv.setChanged();
        return n-stack.getCount();
    }
    public void take(Player player) {
        if(blocked()) return;
        busy=true;
        try {
            if(products()!=0) {
                for(var key:List.copyOf(contents.ready.keySet())) {
                    while(contents.ready.containsKey(key)) {
                        int n=(int)Math.min(key.one.getMaxStackSize(),contents.ready.get(key));
                        int given=give(player,key.one.copyWithCount(n));
                        if(given>0) { contents.debit(key,given); changed(); }
                        if(given<n) break;
                    }
                }
            } else {
                for(var list:contents.raw.values()) {
                    var extra=new ArrayList<Ledger.Batch>();
                    for(var b:list) {
                        while(b.copies>0) {
                            int given=give(player,b.stack());
                            if(given==0) break;
                            contents.rawCount-=given;
                            changed();
                            b.copies--;
                            if(given<b.size) {
                                extra.add(new Ledger.Batch(b.key,b.size-given,1,b.wind,b.remaining));
                                break;
                            }
                        }
                    }
                    list.removeIf(b->b.copies==0);
                    list.addAll(extra);
                }
                contents.raw.values().removeIf(List::isEmpty);
                work.reset();
            }
        } finally { busy=false; }
    }
    void spill() {
        if(removed) return;
        removed=true;
        FanBridge.track(this,false);
        var drops=contents.combined();
        contents=new Ledger();
        for(var pair:drops.entrySet()) {
            ItemStack stack=pair.getKey().one;
            long amount=pair.getValue();
            while(amount>0) {
                int n=(int)Math.min(stack.getMaxStackSize(),amount);
                var item=new ItemEntity(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,stack.copyWithCount(n));
                item.setDefaultPickUpDelay();
                level.addFreshEntity(item);
                amount-=n;
            }
        }
    }
    private void saveFace(CompoundTag t) { if(outlet!=null) t.putString("Outlet",outlet.getName()); }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);
        saveFace(tag); contents.save(tag,provider);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);
        Direction face=Direction.byName(tag.getString("Outlet"));
        if(tag.contains("View")) {
            if(outlet!=face && level!=null) { previous=outlet; transition=level.getGameTime(); }
            display.clear();
            for(Tag entry:tag.getList("View",Tag.TAG_COMPOUND))
                ItemStack.parse(provider,entry).ifPresent(display::add);
        } else {
            contents=Ledger.load(tag,provider);
            work.reset();
        }
        outlet=face;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var tag=new CompoundTag();
        saveFace(tag);
        ListTag view=new ListTag();
        for(var key:contents.ready.keySet()) { if(view.size()==3) break; view.add(key.one.save(provider)); }
        for(var key:contents.raw.keySet()) { if(view.size()>=7) break; view.add(key.one.save(provider)); }
        tag.put("View",view);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
