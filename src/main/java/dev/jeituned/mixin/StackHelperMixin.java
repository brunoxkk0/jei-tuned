package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.jeituned.display.UidCache;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.common.util.StackHelper;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** Serves repeated item UID lookups from {@link UidCache} while recipes are registered. */
@Mixin(value = StackHelper.class, remap = false)
public abstract class StackHelperMixin {
	@WrapMethod(method = "getUidForStack(Lmezz/jei/api/ingredients/ITypedIngredient;Lmezz/jei/api/ingredients/subtypes/UidContext;)Ljava/lang/Object;")
	private Object jeituned$cacheUid(ITypedIngredient<ItemStack> typedIngredient, UidContext context, Operation<Object> original) {
		return UidCache.getUid(typedIngredient, context, () -> original.call(typedIngredient, context));
	}
}
