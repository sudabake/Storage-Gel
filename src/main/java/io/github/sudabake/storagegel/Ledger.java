package io.github.sudabake.storagegel;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.core.HolderLookup;

/** A batch represents identical ground stacks at exactly the same stage. Never merge components by item ID alone. */
final class Ledger {
    static final class Key {
        final ItemStack one;
        final int hash;
        Key(ItemStack stack) { one=stack.copyWithCount(1); hash=ItemStack.hashItemAndComponents(one); }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object o) {
            return o instanceof Key k && ItemStack.isSameItemSameComponents(one,k.one);
        }
    }
    static final class Batch {
        final Key key;
        int size;
        long copies;
        String wind;
        int remaining;
        Batch(Key key,int size,long copies,String wind,int remaining) {
            this.key=key; this.size=size; this.copies=copies; this.wind=wind; this.remaining=remaining;
        }
        ItemStack stack() { return key.one.copyWithCount(size); }
        long total() { return Math.multiplyExact(copies,size); }
    }
    final Map<Key,List<Batch>> raw=new LinkedHashMap<>();
    final Map<Key,Long> ready=new LinkedHashMap<>();
    private final ArrayList<Key> slots=new ArrayList<>();
    long rawCount, readyCount;

    void add(ItemStack stack,String wind,int remaining) {
        if (stack.isEmpty()) return;
        Key k=new Key(stack);
        int n=stack.getCount(), max=stack.getMaxStackSize();
        if(n>=max) batch(k,max,n/max,wind,remaining);
        if(n%max!=0) batch(k,n%max,1,wind,remaining);
    }
    private void batch(Key key,int size,long copies,String wind,int remaining) {
        var list=raw.computeIfAbsent(key,k->new ArrayList<>());
        rawCount=Math.addExact(rawCount,Math.multiplyExact(copies,size));
        for (Batch b:list) {
            if(b.size==size && b.remaining==remaining && b.wind.equals(wind) && size==key.one.getMaxStackSize()) {
                b.copies+=copies;
                return;
            }
            // Ground entities combine only when the whole smaller stack fits. The survivor keeps its timer.
            if (copies==1 && b.copies==1 && b.size+size<=Math.min(64,key.one.getMaxStackSize())) {
                if(size>b.size) { b.wind=wind; b.remaining=remaining; }
                b.size+=size;
                return;
            }
        }
        list.add(new Batch(key,size,copies,wind,remaining));
    }
    void product(Key k,long n) {
        if(n<=0) return;
        readyCount=Math.addExact(readyCount,n);
        if(!ready.containsKey(k)) slots.add(k);
        ready.merge(k,n,Math::addExact);
    }
    int slots() { return slots.size()+1; }
    ItemStack output(int slot,int limit,boolean consume) {
        if(slot<1 || slot>slots.size() || limit<=0) return ItemStack.EMPTY;
        Key k=slots.get(slot-1);
        int n=(int)Math.min(Math.min(limit,k.one.getMaxStackSize()),ready.get(k));
        if(consume) debit(k,n);
        return k.one.copyWithCount(n);
    }
    void debit(Key k,long n) {
        long left=ready.get(k)-n;
        if(left<0) throw new IllegalStateException("Product overdraft");
        if(left==0) {ready.remove(k);slots.remove(k);} else ready.put(k,left);
        readyCount-=n;
    }
    Map<Key,Long> combined() {
        Map<Key,Long> amounts=new LinkedHashMap<>(ready);
        raw.forEach((key,batches)->{for(Batch b:batches) amounts.merge(key,b.total(),Math::addExact);});
        return amounts;
    }
    long groups() {
        long result=0;
        for(var entry:combined().entrySet()) result+=StackCounts.stacks(entry.getValue(),entry.getKey().one.getMaxStackSize());
        return result;
    }
    void save(CompoundTag tag,HolderLookup.Provider provider) {
        var items=new ListTag();
        for(var entry:combined().keySet()) {
            var t=new CompoundTag();
            t.put("Item",entry.one.save(provider));
            t.putLong("Output",ready.getOrDefault(entry,0L));
            ListTag batches=new ListTag();
            for(Batch b:raw.getOrDefault(entry,List.of())) {
                CompoundTag row=new CompoundTag();
                row.putInt("Size",b.size); row.putLong("Copies",b.copies);
                row.putString("Wind",b.wind); row.putInt("Time",b.remaining);
                batches.add(row);
            }
            t.put("Raw",batches);
            items.add(t);
        }
        tag.put("Items",items);
    }
    static Ledger load(CompoundTag tag,HolderLookup.Provider provider) {
        Ledger data=new Ledger();
        for(Tag x:tag.getList("Items",Tag.TAG_COMPOUND)) {
            CompoundTag t=(CompoundTag)x;
            Key k=new Key(ItemStack.parse(provider,t.getCompound("Item")).orElseThrow());
            data.product(k,t.getLong("Output"));
            for(Tag y:t.getList("Raw",Tag.TAG_COMPOUND)) {
                CompoundTag row=(CompoundTag)y;
                int n=row.getInt("Size");
                long copies=row.getLong("Copies");
                if(n<=0 || copies<=0) throw new IllegalStateException("Corrupt gel batch");
                data.raw.computeIfAbsent(k,key->new ArrayList<>()).add(new Batch(k,n,copies,row.getString("Wind"),row.getInt("Time")));
                data.rawCount=Math.addExact(data.rawCount,Math.multiplyExact(n,copies));
            }
        }
        return data;
    }
}
