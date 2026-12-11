package dev.jeituned.mixin;

import com.google.common.collect.ImmutableSetMultimap;
import dev.jeituned.JeiTunedConfig;
import dev.jeituned.startup.BackgroundStart;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.recipe.transfer.IRecipeTransferManager;
import mezz.jei.api.runtime.IScreenHelper;
import mezz.jei.api.runtime.config.IJeiConfigManager;
import mezz.jei.api.search.ISearchStorageBuilderFactory;
import mezz.jei.common.Internal;
import mezz.jei.common.platform.Services;
import mezz.jei.common.recipes.VanillaClientRecipeLoader;
import mezz.jei.common.util.RegistryUtil;
import mezz.jei.library.color.ColorHelper;
import mezz.jei.library.config.ColorNameConfig;
import mezz.jei.library.config.EditModeConfig;
import mezz.jei.library.config.ModIdFormatConfig;
import mezz.jei.library.config.RecipeCategorySortingConfig;
import mezz.jei.library.focus.FocusFactory;
import mezz.jei.library.helpers.CodecHelper;
import mezz.jei.library.ingredients.IngredientManager;
import mezz.jei.library.ingredients.subtypes.SubtypeManager;
import mezz.jei.library.load.PluginCaller;
import mezz.jei.library.load.PluginLoader;
import mezz.jei.library.load.registration.RuntimeRegistration;
import mezz.jei.library.plugins.vanilla.VanillaPlugin;
import mezz.jei.library.recipes.RecipeManager;
import mezz.jei.library.runtime.JeiHelpers;
import mezz.jei.library.runtime.JeiRuntime;
import mezz.jei.library.startup.IStopCallback;
import mezz.jei.library.startup.JeiStarter;
import mezz.jei.library.startup.StartData;
import mezz.jei.library.plugins.jei.JeiInternalPlugin;
import mezz.jei.api.helpers.IColorHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Starts JEI without holding the client thread for the whole load.
 *
 * <p>JEI starts from the login and recipe-sync packet handlers, so its ~10 s load used to hold the
 * "joining world" screen. Here the client thread only does the cheap first step and returns; the
 * ingredient and recipe registration (nearly all of the time) runs on {@link BackgroundStart}'s
 * thread, and the runtime and GUI are built back on the client thread when it is done. Until then
 * JEI is simply not shown, as before it starts.
 *
 * <p>The phases follow {@code JeiStarter.start()} of JEI 29.54 (MIT, mezz). A stop while loading
 * discards the result; a failure in the background falls back to JEI's own synchronous start.
 */
@SuppressWarnings({"deprecation", "removal"})
@Mixin(value = JeiStarter.class, remap = false)
public abstract class JeiStarterMixin {
	@Unique
	private static final Logger jeituned$LOGGER = LogManager.getLogger("JEI Tuned");

	@Shadow @Final private StartData data;
	@Shadow @Final private List<IModPlugin> plugins;
	@Shadow @Final private VanillaPlugin vanillaPlugin;
	@Shadow @Final private ModIdFormatConfig modIdFormatConfig;
	@Shadow @Final private ColorNameConfig colorNameConfig;
	@Shadow @Final private RecipeCategorySortingConfig recipeCategorySortingConfig;
	@Shadow @Final private IJeiConfigManager configManagerForPlugins;
	@Shadow @Final private List<IStopCallback> stopCallbacks;
	@Shadow private boolean running;

	@Shadow
	public abstract void start();

	@Shadow
	private void verifyClientRecipes(Minecraft minecraft) {
	}

	/** Bumped by every start and stop; a background result from an older generation is discarded. */
	@Unique private int jeituned$generation;
	@Unique private boolean jeituned$loading;
	@Unique private boolean jeituned$synchronous;
	@Unique private static boolean jeituned$restartTested;

	/** What the background phase builds, plus the stop callbacks it collected. */
	@Unique
	private record Core(
		IngredientManager ingredientManager,
		JeiHelpers jeiHelpers,
		EditModeConfig editModeConfig,
		ISearchStorageBuilderFactory searchStorageBuilderFactory,
		RecipeManager recipeManager,
		IRecipeTransferManager recipeTransferManager,
		List<IStopCallback> stopCallbacks
	) {
	}

	@Inject(method = "start", at = @At("HEAD"), cancellable = true)
	private void jeituned$startInBackground(CallbackInfo ci) {
		if (jeituned$synchronous || !JeiTunedConfig.BACKGROUND_START.getAsBoolean()) {
			return;
		}
		ci.cancel();
		if (running || jeituned$loading) {
			jeituned$LOGGER.error("Failed to start JEI, it is already running.");
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			jeituned$LOGGER.error("Failed to start JEI, there is no Minecraft client level.");
			return;
		}
		RegistryAccess registryAccess = level.registryAccess();
		RegistryUtil.setRegistryAccess(registryAccess);
		ContextMap contextMap = SlotDisplayContext.fromLevel(level);

		if (!Internal.hasClientRecipes()) {
			RecipeMap vanillaRecipes = VanillaClientRecipeLoader.getVanillaRecipes(registryAccess);
			if (!vanillaRecipes.values().isEmpty()) {
				Internal.setClientFallbackRecipes(vanillaRecipes);
			}
		}

		long startNanos = System.nanoTime();
		PluginCaller.callOnPlugins("Configuring JEI", plugins, p -> p.configureJei(new mezz.jei.library.startup.PluginAwareJeiFeatures(Internal.getJeiFeatures(), p)));

		int generation = ++jeituned$generation;
		jeituned$loading = true;
		dev.jeituned.status.LoadingStatus.loading();
		jeituned$LOGGER.info("Loading JEI in the background (client thread held {} ms)", (System.nanoTime() - startNanos) / 1_000_000);

		BackgroundStart.run(
			() -> {
				dev.jeituned.startup.ClientWork.beginLoad();
				Core core = jeituned$buildCore(registryAccess, contextMap);
				try {
					return new dev.jeituned.startup.LoadResult<>(core, jeituned$buildRuntime(core));
				} catch (RuntimeException | Error failure) {
					core.stopCallbacks().forEach(IStopCallback::onRuntimeStopped);
					throw failure;
				}
			},
			(ready, error) -> minecraft.execute(() -> jeituned$finish(generation, startNanos, ready, error))
		);
	}

	@Inject(method = "stop", at = @At("HEAD"))
	private void jeituned$cancelBackgroundLoad(CallbackInfo ci) {
		dev.jeituned.status.LoadingStatus.idle();
		dev.jeituned.tooltip.TooltipIndexer.clear();
		dev.jeituned.startup.PrebuiltIngredientList.clear();
		if (jeituned$loading) {
			dev.jeituned.startup.ClientWork.cancelPending();
		}
		jeituned$generation++;
		jeituned$loading = false;
	}

	@Unique
	private Core jeituned$buildCore(RegistryAccess registryAccess, ContextMap contextMap) {
		List<IStopCallback> callbacks = new ArrayList<>();

		IColorHelper colorHelper = new ColorHelper(colorNameConfig);
		SubtypeManager subtypeManager = PluginLoader.registerSubtypes(data);
		IngredientManager ingredientManager = PluginLoader.registerIngredients(data, subtypeManager, colorHelper, contextMap);
		callbacks.add(ingredientManager::onRuntimeStopped);
		if (JeiTunedConfig.RESTART_DURING_LOAD.getAsBoolean() && !jeituned$restartTested) {
			jeituned$restartTested = true;
			jeituned$LOGGER.warn("debug.restartDuringLoad: restarting JEI while it loads in the background");
			Minecraft.getInstance().execute(Internal::restartJei);
		}

		jeituned$checkCancelled();
		FocusFactory focusFactory = new FocusFactory(ingredientManager);
		CodecHelper codecHelper = new CodecHelper(ingredientManager, focusFactory);

		Path configDir = Services.PLATFORM.getConfigHelper().createJeiConfigDir();
		EditModeConfig.FileSerializer editModeSerializer = new EditModeConfig.FileSerializer(
			configDir.resolve("blacklist.json"), registryAccess, codecHelper);
		EditModeConfig editModeConfig = new EditModeConfig(editModeSerializer, ingredientManager);

		ImmutableSetMultimap<String, String> modAliases = PluginLoader.registerModAliases(data);
		JeiHelpers jeiHelpers = PluginLoader.createJeiHelpers(modAliases, modIdFormatConfig, colorHelper, editModeConfig,
			focusFactory, codecHelper, ingredientManager, subtypeManager, contextMap);
		callbacks.add(jeiHelpers::onRuntimeStopped);

		jeituned$checkCancelled();
		ISearchStorageBuilderFactory searchStorageBuilderFactory = PluginLoader.createSearchStorageFactory(plugins);
		RecipeManager recipeManager = PluginLoader.createRecipeManager(plugins, vanillaPlugin, recipeCategorySortingConfig,
			jeiHelpers, ingredientManager, contextMap);
		callbacks.add(recipeManager::onRuntimeStopped);
		IRecipeTransferManager recipeTransferManager = PluginLoader.createRecipeTransferManager(vanillaPlugin, plugins,
			jeiHelpers, data.serverConnection());

		return new Core(ingredientManager, jeiHelpers, editModeConfig, searchStorageBuilderFactory, recipeManager,
			recipeTransferManager, callbacks);
	}

	/** Ends a stopped load early; its result would be discarded anyway. */
	@Unique
	private static void jeituned$checkCancelled() {
		if (dev.jeituned.startup.ClientWork.isCancelled()) {
			throw new java.util.concurrent.CancellationException("JEI load was stopped");
		}
	}

	/**
	 * Registers and sends the runtime from the loader thread, so each plugin's call is handed to the
	 * client thread in its own frame slice (PluginCallerMixin) instead of all of them in one frame.
	 * JEI's ingredient list is made here first, off the client thread.
	 */
	@Unique
	private JeiRuntime jeituned$buildRuntime(Core core) {
		jeituned$checkCancelled();
		JeiHelpers jeiHelpers = core.jeiHelpers();
		dev.jeituned.status.LoadingStatus.phase("Building ingredient list");
		long listStart = System.nanoTime();
		dev.jeituned.startup.PrebuiltIngredientList.build(core.ingredientManager(), jeiHelpers.getModIdHelper(),
			jeiHelpers.getColorHelper(), core.searchStorageBuilderFactory());
		jeituned$LOGGER.info("Built JEI's ingredient list and search off the client thread in {} ms", (System.nanoTime() - listStart) / 1_000_000);

		jeituned$checkCancelled();
		IScreenHelper screenHelper = PluginLoader.createGuiScreenHelper(plugins, jeiHelpers, core.ingredientManager());
		RuntimeRegistration runtimeRegistration = new RuntimeRegistration(
			core.recipeManager(), jeiHelpers, core.editModeConfig(), core.ingredientManager(),
			core.recipeTransferManager(), screenHelper, core.searchStorageBuilderFactory());
		try {
			return jeituned$registerAndSend(core, screenHelper, runtimeRegistration);
		} catch (RuntimeException | Error failure) {
			// Plugins may already hold parts of this runtime (JEI's GUI registers its event handlers).
			Minecraft.getInstance().execute(this::jeituned$sendRuntimeUnavailable);
			throw failure;
		}
	}

	@Unique
	private JeiRuntime jeituned$registerAndSend(Core core, IScreenHelper screenHelper, RuntimeRegistration runtimeRegistration) {
		JeiHelpers jeiHelpers = core.jeiHelpers();
		PluginCaller.callOnPlugins("Registering Runtime", plugins, p -> p.registerRuntime(runtimeRegistration));
		jeituned$checkCancelled();

		JeiRuntime jeiRuntime = new JeiRuntime(
			core.recipeManager(),
			core.ingredientManager(),
			Internal.getKeyMappings(),
			jeiHelpers,
			screenHelper,
			core.recipeTransferManager(),
			core.editModeConfig(),
			runtimeRegistration.getIngredientListOverlay(),
			runtimeRegistration.getBookmarkOverlay(),
			runtimeRegistration.getBookmarkManager(),
			runtimeRegistration.getRecipesGui(),
			runtimeRegistration.getIngredientFilter(),
			configManagerForPlugins
		);
		PluginCaller.callOnPlugins("Sending Runtime", plugins, p -> p.onRuntimeAvailable(jeiRuntime));
		jeituned$checkCancelled();
		return jeiRuntime;
	}

	/** What JEI's stop tells plugins; for a runtime built in the background that is never published. Client thread. */
	@Unique
	private void jeituned$sendRuntimeUnavailable() {
		PluginCaller.callOnPlugins("Sending Runtime Unavailable", plugins, IModPlugin::onRuntimeUnavailable);
	}

	@Unique
	private void jeituned$finish(int generation, long startNanos, dev.jeituned.startup.LoadResult<Core> ready, Throwable error) {
		dev.jeituned.startup.PrebuiltIngredientList.clear();
		Core core = ready != null ? ready.core() : null;
		if (generation != jeituned$generation) {
			jeituned$LOGGER.info("Discarding a JEI background load that was stopped before it finished");
			if (ready != null) {
				jeituned$sendRuntimeUnavailable();
			}
			if (core != null) {
				core.stopCallbacks().forEach(IStopCallback::onRuntimeStopped);
			}
			return;
		}
		jeituned$loading = false;
		Minecraft minecraft = Minecraft.getInstance();

		if (error != null || minecraft.level == null) {
			if (ready != null) {
				jeituned$sendRuntimeUnavailable();
			}
			if (core != null) {
				core.stopCallbacks().forEach(IStopCallback::onRuntimeStopped);
			}
			if (minecraft.level == null) {
				dev.jeituned.status.LoadingStatus.idle();
				return;
			}
			jeituned$LOGGER.error("JEI failed to load in the background; starting it on the client thread instead", error);
			jeituned$synchronous = true;
			try {
				start();
			} finally {
				jeituned$synchronous = false;
			}
			if (running) {
				dev.jeituned.status.LoadingStatus.ready();
			} else {
				dev.jeituned.status.LoadingStatus.idle();
			}
			return;
		}

		long finishNanos = System.nanoTime();
		stopCallbacks.addAll(core.stopCallbacks());
		Internal.setRuntime(ready.runtime());
		running = true;
		dev.jeituned.status.LoadingStatus.ready();

		long now = System.nanoTime();
		jeituned$LOGGER.info("JEI ready {} ms after it was asked to start (client thread held {} ms to publish it; plugins: {})",
			(now - startNanos) / 1_000_000, (now - finishNanos) / 1_000_000, dev.jeituned.startup.ClientWork.takeStats());
		verifyClientRecipes(minecraft);
	}
}
