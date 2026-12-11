package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jeituned.JeiTunedConfig;
import dev.jeituned.startup.BackgroundStart;
import dev.jeituned.startup.ClientWork;
import mezz.jei.api.IModPlugin;
import mezz.jei.library.load.PluginCaller;
import mezz.jei.library.plugins.jei.JeiInternalPlugin;
import mezz.jei.library.plugins.vanilla.VanillaPlugin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Consumer;

/**
 * During a background load, every plugin callback runs on the client thread, one plugin per
 * frame slice, because mod plugins are written for the client thread. The exception is recipe
 * registration by JEI's own plugins (vanilla recipes and tag info recipes): it is most of the load
 * and only touches JEI and vanilla code.
 */
@Mixin(value = PluginCaller.class, remap = false)
public abstract class PluginCallerMixin {
	@Unique
	private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("JEI Tuned");
	@Unique
	private static final long SLOW_CALL_MILLIS = 50;
	@Unique
	private static final String REGISTERING_RECIPES = "Registering recipes";
	@Unique
	private static final String REGISTERING_INGREDIENTS = "Registering ingredients";

	@WrapOperation(
		method = "callOnPlugins",
		at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V")
	)
	private static void jeituned$pluginsOnClientThread(
		Consumer<IModPlugin> func,
		Object plugin,
		Operation<Void> original,
		@Local(argsOnly = true) String title
	) {
		if (BackgroundStart.isLoaderThread()) {
			dev.jeituned.status.LoadingStatus.phase(title);
		}
		if (BackgroundStart.isLoaderThread() && ClientWork.isCancelled()) {
			return;
		}
		if (!BackgroundStart.isLoaderThread() || jeituned$isJeiRecipeRegistration(title, plugin)
			|| jeituned$isAllowedOffClient(title, plugin)) {
			original.call(func, plugin);
			return;
		}
		try {
			jeituned$runOnClient(title, plugin, func, original);
		} catch (java.util.concurrent.CancellationException stopped) {
			// The load was stopped while this call waited; the rest of it is skipped quietly.
		}
	}

	@Unique
	private static void jeituned$runOnClient(String title, Object plugin, Consumer<IModPlugin> func, Operation<Void> original) {
		ClientWork.runAndWait(() -> {
			long start = System.nanoTime();
			original.call(func, plugin);
			long millis = (System.nanoTime() - start) / 1_000_000;
			if (millis >= SLOW_CALL_MILLIS) {
				LOGGER.info("{}: {} held the client thread for {} ms", title, ((IModPlugin) plugin).getPluginUid(), millis);
			}
			return null;
		});
	}

	/** Registration phases a configured plugin may run on the loader thread; runtime and GUI phases never do. */
	@Unique
	private static final java.util.Set<String> LOADER_THREAD_PHASES = java.util.Set.of(
		REGISTERING_RECIPES, "Registering recipe catalysts", "Registering advanced plugins");

	@Unique
	private static boolean jeituned$isAllowedOffClient(String title, Object plugin) {
		if (!LOADER_THREAD_PHASES.contains(title)) {
			return false;
		}
		String uid = ((IModPlugin) plugin).getPluginUid().toString();
		if (!JeiTunedConfig.LOADER_THREAD_PLUGINS.get().contains(uid)) {
			return false;
		}
		LOGGER.debug("{}: {} runs on the loader thread", title, uid);
		return true;
	}

	@Unique
	private static boolean jeituned$isJeiRecipeRegistration(String title, Object plugin) {
		if (REGISTERING_RECIPES.equals(title)) {
			return plugin instanceof VanillaPlugin || plugin instanceof JeiInternalPlugin;
		}
		// JEI's item list: each creative tab it builds is handed to the client thread on its own
		// (ItemStackListFactoryMixin), so the rest of the list can be made here.
		return REGISTERING_INGREDIENTS.equals(title) && plugin instanceof VanillaPlugin
			&& JeiTunedConfig.SHARE_CREATIVE_TABS.getAsBoolean();
	}
}
