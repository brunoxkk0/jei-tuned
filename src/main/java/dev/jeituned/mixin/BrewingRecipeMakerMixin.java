package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jeituned.JeiTunedConfig;
import dev.jeituned.brewing.BrewingRecipeIndex;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import mezz.jei.library.util.BrewingRecipeMakerCommon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Stream;

/**
 * JEI checks every new potion recipe against all known ones with
 * {@code recipes.stream().filter(recipe::equals).findFirst()}, which is quadratic overall.
 * This swaps that scan for a hash lookup and keeps the lookup table in step with the
 * {@code add}/{@code remove} calls of the same method.
 */
@Mixin(value = BrewingRecipeMakerCommon.class, remap = false)
public abstract class BrewingRecipeMakerMixin {
	@WrapOperation(
		method = "getNewPotions",
		at = @At(value = "INVOKE", target = "Ljava/util/Collection;stream()Ljava/util/stream/Stream;")
	)
	private static Stream<?> jeituned$findExisting(
		Collection<?> recipes,
		Operation<Stream<?>> original,
		@Local(ordinal = 0) IJeiBrewingRecipe recipe
	) {
		if (!JeiTunedConfig.BREWING_INDEX.getAsBoolean()) {
			return original.call(recipes);
		}
		Object existing = BrewingRecipeIndex.find(recipes, recipe);
		return existing == null ? Stream.empty() : Stream.of(existing);
	}

	@WrapOperation(
		method = "getNewPotions",
		at = @At(value = "INVOKE", target = "Ljava/util/Collection;add(Ljava/lang/Object;)Z")
	)
	private static boolean jeituned$trackAdd(Collection<Object> recipes, Object value, Operation<Boolean> original) {
		boolean changed = original.call(recipes, value);
		if (changed) {
			BrewingRecipeIndex.added(recipes, value);
		}
		return changed;
	}

	@WrapOperation(
		method = "getNewPotions",
		at = @At(value = "INVOKE", target = "Ljava/util/Collection;remove(Ljava/lang/Object;)Z")
	)
	private static boolean jeituned$trackRemove(Collection<Object> recipes, Object value, Operation<Boolean> original) {
		boolean changed = original.call(recipes, value);
		if (changed) {
			BrewingRecipeIndex.removed(recipes, value);
		}
		return changed;
	}

	@Inject(method = "getVanillaBrewingRecipes", at = @At("RETURN"))
	private static void jeituned$releaseIndex(CallbackInfoReturnable<Set<IJeiBrewingRecipe>> callback) {
		BrewingRecipeIndex.clear();
	}
}
