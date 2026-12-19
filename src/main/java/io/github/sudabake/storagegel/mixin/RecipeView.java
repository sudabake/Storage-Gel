package io.github.sudabake.storagegel.mixin;

import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=ProcessingRecipe.class, remap=false)
public interface RecipeView {
    @Accessor("forcedResult") Supplier<ItemStack> storagegel$forced();
}
