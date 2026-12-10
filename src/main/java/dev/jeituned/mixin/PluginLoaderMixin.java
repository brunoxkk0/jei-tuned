package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.jeituned.JeiTunedConfig;
import dev.jeituned.display.SlotDisplayCache;
import dev.jeituned.startup.BackgroundStart;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.IModPlugin;
import mezz.jei.library.config.RecipeCategorySortingConfig;
import mezz.jei.library.ingredients.IIngredientManagerInternal;
import mezz.jei.library.load.PluginLoader;
import mezz.jei.library.runtime.JeiHelpers;
import mezz.jei.library.plugins.vanilla.VanillaPlugin;
import mezz.jei.library.recipes.RecipeManager;
import net.minecraft.util.context.ContextMap;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

/** Keeps {@link SlotDisplayCache} open only while JEI builds its recipe manager. */
@Mixin(value = PluginLoader.class, remap = false)
public abstract class PluginLoaderMixin {
	@WrapMethod(method = "createRecipeManager")
	private static RecipeManager jeituned$cacheSlotDisplays(
		List<IModPlugin> plugins,
		VanillaPlugin vanillaPlugin,
		RecipeCategorySortingConfig recipeCategorySortingConfig,
		JeiHelpers jeiHelpers,
		IIngredientManagerInternal ingredientManager,
		ContextMap contextMap,
		Operation<RecipeManager> original
	) {
		if (!JeiTunedConfig.SLOT_DISPLAY_CACHE.getAsBoolean()) {
			return original.call(plugins, vanillaPlugin, recipeCategorySortingConfig, jeiHelpers, ingredientManager, contextMap);
		}
		SlotDisplayCache.open(JeiTunedConfig.VERIFY_SLOT_DISPLAY_CACHE.getAsBoolean());
		try {
			return original.call(plugins, vanillaPlugin, recipeCategorySortingConfig, jeiHelpers, ingredientManager, contextMap);
		} finally {
			SlotDisplayCache.close();
		}
	}

	/**
	 * Recipe category constructors build GUI pieces and measure text, so they run on the client
	 * thread even when JEI loads in the background. They are quick; recipe registration is not.
	 */
	@WrapMethod(method = "createRecipeCategories")
	private static List<IRecipeCategory<?>> jeituned$categoriesOnClientThread(
		List<IModPlugin> plugins,
		VanillaPlugin vanillaPlugin,
		JeiHelpers jeiHelpers,
		Operation<List<IRecipeCategory<?>>> original
	) {
		return BackgroundStart.onClientThread(() -> original.call(plugins, vanillaPlugin, jeiHelpers));
	}
}
