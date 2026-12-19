package io.github.sudabake.storagegel;

import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.AllRecipeTypes;
import net.minecraft.world.item.crafting.*;
import com.simibubi.create.content.kinetics.fan.processing.*;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.mojang.logging.LogUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import java.util.*;

final class WindWork {
    private final Map<FanProcessingType,Set<Ledger.Key>> inactive=new IdentityHashMap<>();
    private int version;
    void reset() { inactive.clear(); version=GelEntity.recipeVersion; }
    // Blasting.canProcess also returns true for flammable trash. Filter it before it can
    // reset another fan's valid timer; Create also destroys results matching the smoker.
    private static boolean valid(FanProcessingType type,ItemStack item,Level world) {
        if(type!=AllFanProcessingTypes.BLASTING) return type.canProcess(item,world);
        var input=new SingleRecipeInput(item);
        var recipes=world.getRecipeManager();
        var furnace=recipes.getRecipeFor(RecipeType.SMELTING,input,world).filter(AllRecipeTypes.CAN_BE_AUTOMATED);
        var output=furnace.isPresent()?furnace.get().value().getResultItem(world.registryAccess()):
            recipes.getRecipeFor(RecipeType.BLASTING,input,world).filter(AllRecipeTypes.CAN_BE_AUTOMATED)
                .map(r->r.value().getResultItem(world.registryAccess())).orElse(ItemStack.EMPTY);
        return !output.isEmpty() && recipes.getRecipeFor(RecipeType.SMOKING,input,world)
                .map(r->!ItemStack.isSameItem(output,r.value().getResultItem(world.registryAccess()))).orElse(true);
    }
    boolean advance(Level level,Ledger ledger,FanProcessingType type,int speed) {
        if(version!=GelEntity.recipeVersion) reset();
        var id=CreateBuiltInRegistries.FAN_PROCESSING_TYPE.getKey(type);
        if(id==null) return false;
        String wind=id.toString();
        boolean changed=false;
        var skipped=inactive.computeIfAbsent(type,t->new HashSet<>());
        if(skipped.size()==ledger.raw.size()) return false;
        var entries=ledger.raw.entrySet().iterator();
        while(entries.hasNext()) {
            var e=entries.next();
            if(skipped.contains(e.getKey())) continue;
            var it=e.getValue().iterator();
            while(it.hasNext()) {
                var b=it.next();
                try {
                    if(!wind.equals(b.wind) || b.remaining<=0) {
                        if(!valid(type,b.stack(),level)) { skipped.add(b.key); break; }
                        b.wind=wind;
                        b.remaining=Math.multiplyExact(AllConfigs.server().kinetics.fanProcessingTime.get(),1+(b.size-1)/16);
                        changed=true;
                        continue;
                    }
                    b.remaining=Math.max(0,b.remaining-speed);
                    changed=true;
                    if(b.remaining!=0) continue;
                    // Roll every original stack independently, staging results before any inventory mutation.
                    Map<Ledger.Key,Long> staged=new LinkedHashMap<>();
                    long rolled=type==AllFanProcessingTypes.SPLASHING?BulkWash.tryRoll(level,b,staged):-1;
                    long count=Math.max(0,rolled);
                    boolean rejected=false;
                    for(long n=0;rolled<0 && n<b.copies;n++) {
                        List<ItemStack> result=type.process(b.stack(),level);
                        // Blasting also accepts burnable junk. Its destruction path is never a recipe here.
                        if(result==null || (type==AllFanProcessingTypes.BLASTING && result.isEmpty())) {
                            rejected=true; break;
                        }
                        for(ItemStack item:result) if(!item.isEmpty()) {
                            count=Math.addExact(count,item.getCount());
                            staged.merge(new Ledger.Key(item),(long)item.getCount(),Math::addExact);
                        }
                    }
                    if(rejected) { skipped.add(b.key); break; }
                    Math.addExact(ledger.readyCount+ledger.rawCount-b.total(),count);
                    it.remove();
                    ledger.rawCount-=b.total();
                    staged.forEach(ledger::product);
                } catch(RuntimeException problem) {
                    skipped.add(b.key);
                    LogUtils.getLogger().warn("Gel kept input after failed {} processing for {}",wind,b.key.one,problem);
                    break;
                }
            }
            if(e.getValue().isEmpty()) {
                entries.remove();
                for(var set:inactive.values()) set.remove(e.getKey());
            }
        }
        return changed;
    }
}
