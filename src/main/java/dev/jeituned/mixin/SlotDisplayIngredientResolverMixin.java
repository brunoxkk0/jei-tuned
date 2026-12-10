package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.jeituned.display.SlotDisplayCache;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.library.ingredients.SlotDisplayIngredientResolver;
import mezz.jei.library.ingredients.SlotDisplayInterpreterRegistry;
import mezz.jei.library.ingredients.SlotIngredient;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.spongepowered.asm.mixin.Mixin;

import java.util.stream.Stream;

/** Serves repeated slot displays from {@link SlotDisplayCache} while recipes are registered. */
@Mixin(value = SlotDisplayIngredientResolver.class, remap = false)
public abstract class SlotDisplayIngredientResolverMixin {
	@WrapMethod(method = "resolve(Lmezz/jei/api/runtime/IIngredientManager;Lmezz/jei/library/ingredients/SlotDisplayInterpreterRegistry;Lnet/minecraft/util/context/ContextMap;Lmezz/jei/api/recipe/RecipeIngredientRole;Lnet/minecraft/world/item/crafting/display/SlotDisplay;)Ljava/util/stream/Stream;")
	private static Stream<SlotIngredient<?>> jeituned$cacheAllTypes(
		IIngredientManager ingredientManager,
		SlotDisplayInterpreterRegistry interpreterRegistry,
		ContextMap contextMap,
		RecipeIngredientRole role,
		SlotDisplay slotDisplay,
		Operation<Stream<SlotIngredient<?>>> original
	) {
		return SlotDisplayCache.<SlotIngredient<?>>resolve(ingredientManager, contextMap, role, null, slotDisplay,
			() -> original.call(ingredientManager, interpreterRegistry, contextMap, role, slotDisplay).toList()).stream();
	}

	@WrapMethod(method = "resolve(Lmezz/jei/api/runtime/IIngredientManager;Lmezz/jei/library/ingredients/SlotDisplayInterpreterRegistry;Lmezz/jei/api/ingredients/IIngredientType;Lnet/minecraft/util/context/ContextMap;Lmezz/jei/api/recipe/RecipeIngredientRole;Lnet/minecraft/world/item/crafting/display/SlotDisplay;)Ljava/util/stream/Stream;")
	private static <T> Stream<SlotIngredient<T>> jeituned$cacheOneType(
		IIngredientManager ingredientManager,
		SlotDisplayInterpreterRegistry interpreterRegistry,
		IIngredientType<T> ingredientType,
		ContextMap contextMap,
		RecipeIngredientRole role,
		SlotDisplay slotDisplay,
		Operation<Stream<SlotIngredient<T>>> original
	) {
		return SlotDisplayCache.<SlotIngredient<T>>resolve(ingredientManager, contextMap, role, ingredientType, slotDisplay,
			() -> original.call(ingredientManager, interpreterRegistry, ingredientType, contextMap, role, slotDisplay).toList()).stream();
	}
}
