package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jeituned.JeiTunedConfig;
import dev.jeituned.creative.PermissionTracker;
import dev.jeituned.startup.BackgroundStart;
import dev.jeituned.startup.ClientWork;
import mezz.jei.library.plugins.vanilla.ingredients.ItemStackListFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.CreativeModeTabSearchRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI fills its item list by building every creative tab with its own parameters, so vanilla's
 * creative-tab cache stays empty and the first creative inventory builds every tab again (seconds in a
 * big pack). Instead the tabs are built once through vanilla's cache, with the creative inventory's
 * parameters, and the creative search trees are filled as the creative inventory would.
 *
 * <p>JEI can ask for operator items when the creative inventory does not (an operator with the operator
 * items tab off). Then only the tabs that read the permission flag while building are built again with
 * JEI's parameters, and put back to the cached contents once JEI has read them.
 *
 * <p>When JEI loads in the background, this runs on the loader thread and each tab is built on the
 * client thread on its own, one per frame slice, instead of all of them in one frame.
 */
@Mixin(value = ItemStackListFactory.class, remap = false)
public abstract class ItemStackListFactoryMixin {
	private static final List<CreativeModeTab> jeituned$toRestore = new ArrayList<>();

	@WrapOperation(
		method = "lambda$create$2",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/CreativeModeTab;buildContents(Lnet/minecraft/world/item/CreativeModeTab$ItemDisplayParameters;)V")
	)
	private static void jeituned$shareCreativeTabs(CreativeModeTab tab, CreativeModeTab.ItemDisplayParameters parameters, Operation<Void> original) {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (!JeiTunedConfig.SHARE_CREATIVE_TABS.getAsBoolean() || player == null || minecraft.level == null
			|| !(minecraft.isSameThread() || BackgroundStart.isLoaderThread())
			|| !parameters.enabledFeatures().equals(player.connection.enabledFeatures())
			|| parameters.holders() != player.level().registryAccess()) {
			jeituned$onClient(() -> original.call(tab, parameters));
			return;
		}
		// What CreativeModeInventoryScreen builds with.
		boolean screenPermissions = player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get();
		CreativeModeTab.ItemDisplayParameters cached = CreativeModeTabsAccessor.jeituned$cachedParameters();
		if (cached == null || cached.needsUpdate(parameters.enabledFeatures(), screenPermissions, parameters.holders())) {
			cached = jeituned$rebuildAllTabs(player, parameters.enabledFeatures(), screenPermissions, parameters.holders());
		}
		if (parameters.hasPermissions() == screenPermissions) {
			return;
		}
		// Tabs built before this load were not watched, so which ones read the flag is unknown.
		if (!PermissionTracker.recorded(cached) || PermissionTracker.readPermissions(tab)) {
			jeituned$onClient(() -> original.call(tab, parameters));
			jeituned$toRestore.add(tab);
		}
	}

	@Inject(method = "create", at = @At("RETURN"))
	private static void jeituned$restoreTabs(CallbackInfoReturnable<List<ItemStack>> cir) {
		CreativeModeTab.ItemDisplayParameters cached = CreativeModeTabsAccessor.jeituned$cachedParameters();
		if (!jeituned$toRestore.isEmpty()) {
			org.apache.logging.log4j.LogManager.getLogger("JEI Tuned").info(
				"Built {} creative tab(s) again with JEI's operator permissions", jeituned$toRestore.size());
		}
		for (CreativeModeTab tab : jeituned$toRestore) {
			if (cached != null) {
				jeituned$onClient(() -> tab.buildContents(cached));
			}
		}
		jeituned$toRestore.clear();
	}

	/**
	 * {@code CreativeModeTabs.tryRebuildTabContents} plus what CreativeModeInventoryScreen does after it,
	 * one tab per client-thread call: category tabs first, then the others (the search tab gathers them).
	 */
	private static CreativeModeTab.ItemDisplayParameters jeituned$rebuildAllTabs(
		LocalPlayer player, FeatureFlagSet features, boolean permissions, HolderLookup.Provider holders
	) {
		CreativeModeTab.ItemDisplayParameters parameters = new CreativeModeTab.ItemDisplayParameters(features, permissions, holders);
		List<CreativeModeTab> tabs = new ArrayList<>();
		CreativeModeTabsAccessor.jeituned$streamAllTabs().filter(tab -> tab.getType() == CreativeModeTab.Type.CATEGORY).forEach(tabs::add);
		CreativeModeTabsAccessor.jeituned$streamAllTabs().filter(tab -> tab.getType() != CreativeModeTab.Type.CATEGORY).forEach(tabs::add);
		PermissionTracker.start();
		try {
			for (CreativeModeTab tab : tabs) {
				jeituned$onClient(() -> tab.buildContents(parameters));
			}
		} finally {
			PermissionTracker.stop(parameters);
		}
		jeituned$onClient(() -> {
			CreativeModeTabsAccessor.jeituned$setCachedParameters(parameters);
			jeituned$updateSearchTrees(player, holders);
		});
		return parameters;
	}

	/** Runs on the client thread: directly there, through {@link ClientWork} from the loader thread. */
	private static void jeituned$onClient(Runnable work) {
		if (BackgroundStart.isLoaderThread()) {
			ClientWork.runAndWait(() -> {
				work.run();
				return null;
			});
		} else {
			work.run();
		}
	}

	/** What CreativeModeInventoryScreen does after it rebuilds the tabs. */
	private static void jeituned$updateSearchTrees(LocalPlayer player, HolderLookup.Provider holders) {
		SessionSearchTrees searchTrees = player.connection.searchTrees();
		CreativeModeTabs.allTabs().stream().filter(CreativeModeTab::hasSearchBar).forEach(tab -> {
			List<ItemStack> list = List.copyOf(tab.getDisplayItems());
			searchTrees.updateCreativeTooltips(holders, list, CreativeModeTabSearchRegistry.getNameSearchKey(tab));
			searchTrees.updateCreativeTags(list, CreativeModeTabSearchRegistry.getTagSearchKey(tab));
		});
	}
}
