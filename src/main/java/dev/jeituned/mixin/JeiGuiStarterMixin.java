package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jeituned.startup.PrebuiltIngredientList;
import mezz.jei.api.helpers.IModIdHelper;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.config.IIngredientFilterConfig;
import mezz.jei.gui.ingredients.IListElementInfo;
import mezz.jei.gui.ingredients.IngredientListElementFactory;
import mezz.jei.gui.startup.JeiGuiStarter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Uses the ingredient list made on the loader thread ({@link PrebuiltIngredientList}) when there is one. */
@Mixin(value = JeiGuiStarter.class, remap = false)
public abstract class JeiGuiStarterMixin {
	@WrapOperation(
		method = "start",
		at = @At(value = "INVOKE", target = "Lmezz/jei/gui/ingredients/IngredientListElementFactory;createBaseList(Lmezz/jei/api/runtime/IIngredientManager;Lmezz/jei/common/config/IIngredientFilterConfig;Lmezz/jei/api/helpers/IModIdHelper;)Ljava/util/List;")
	)
	private static List<IListElementInfo<?>> jeituned$prebuiltList(
		IIngredientManager ingredientManager,
		IIngredientFilterConfig config,
		IModIdHelper modIdHelper,
		Operation<List<IListElementInfo<?>>> original
	) {
		List<IListElementInfo<?>> prebuilt = PrebuiltIngredientList.take(ingredientManager);
		return prebuilt != null ? prebuilt : original.call(ingredientManager, config, modIdHelper);
	}
}
