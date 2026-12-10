package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.jeituned.JeiTunedConfig;
import dev.jeituned.display.SlotDisplayCache;
import dev.jeituned.display.UidCache;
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

/** Keeps the registration caches open only while JEI builds its recipe manager. */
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
		boolean verify = JeiTunedConfig.VERIFY_CACHES.getAsBoolean();
		if (JeiTunedConfig.SLOT_DISPLAY_CACHE.getAsBoolean()) {
			SlotDisplayCache.open(verify);
		}
		if (JeiTunedConfig.UID_CACHE.getAsBoolean()) {
			UidCache.open(verify);
		}
		try {
			return original.call(plugins, vanillaPlugin, recipeCategorySortingConfig, jeiHelpers, ingredientManager, contextMap);
		} finally {
			SlotDisplayCache.close();
			UidCache.close();
		}
	}
}
