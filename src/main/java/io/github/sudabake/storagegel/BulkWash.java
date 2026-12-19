package io.github.sudabake.storagegel;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.fan.processing.SplashingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import io.github.sudabake.storagegel.mixin.RecipeView;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import java.util.Map;

/** Same roll order and float comparison as Create 6.0.10 ProcessingOutput.rollOutput.
 * For large synchronous batches avoid temporary stacks/lists per gravel. Only exact standard recipes qualify. */
final class BulkWash {
    static long tryRoll(Level level,Ledger.Batch b,Map<Ledger.Key,Long> result) {
        if(b.copies<16) return -1;
        var holder=AllRecipeTypes.SPLASHING.find(new SingleRecipeInput(b.stack()),level);
        if(holder.isEmpty() || holder.get().value().getClass()!=SplashingRecipe.class) return -1;
        var recipe=(SplashingRecipe)holder.get().value();
        if(((RecipeView)recipe).storagegel$forced()!=null) return -1;
        var outputs=recipe.getRollableResults();
        int n=outputs.size();
        if(n==0) return -1;
        long total=b.total();
        long[] amounts=new long[n];
        int[] copies=new int[n];
        float[] chance=new float[n];
        Ledger.Key[] keys=new Ledger.Key[n];
        for(int i=0;i<n;i++) {
            var out=outputs.get(i);
            if(out.getClass()!=ProcessingOutput.class) return -1;
            var item=out.getStack();
            if(item.isEmpty()) return -1;
            keys[i]=new Ledger.Key(item);
            chance[i]=out.getChance();
            if(chance[i]>=1) amounts[i]=Math.multiplyExact(total,item.getCount());
            else copies[i]=item.getCount();
        }
        for(long item=0;item<total;item++) {
            for(int i=0;i<n;i++) for(int j=0;j<copies[i];j++)
                if(level.random.nextFloat()<=chance[i]) amounts[i]++;
        }
        long sum=0;
        for(int i=0;i<n;i++) {
            if(amounts[i]>0) result.merge(keys[i],amounts[i],Math::addExact);
            sum=Math.addExact(sum,amounts[i]);
        }
        return sum;
    }
}
