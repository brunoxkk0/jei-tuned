package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jeituned.JeiTunedConfig;
import dev.jeituned.creative.PermissionTracker;
import mezz.jei.library.plugins.vanilla.ingredients.ItemStackListFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.HolderLookup;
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
			|| !minecraft.isSameThread()
			|| !parameters.enabledFeatures().equals(player.connection.enabledFeatures())
			|| parameters.holders() != player.level().registryAccess()) {
			original.call(tab, parameters);
			return;
		}
		// What CreativeModeInventoryScreen builds with.
		boolean screenPermissions = player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get();
		CreativeModeTab.ItemDisplayParameters cached = CreativeModeTabsAccessor.jeituned$cachedParameters();
		if (cached == null || cached.needsUpdate(parameters.enabledFeatures(), screenPermissions, parameters.holders())) {
			PermissionTracker.start();
			try {
				CreativeModeTabs.tryRebuildTabContents(parameters.enabledFeatures(), screenPermissions, parameters.holders());
			} finally {
				PermissionTracker.stop(CreativeModeTabsAccessor.jeituned$cachedParameters());
			}
			jeituned$updateSearchTrees(player, parameters.holders());
			cached = CreativeModeTabsAccessor.jeituned$cachedParameters();
		}
		if (parameters.hasPermissions() == screenPermissions) {
			return;
		}
		// Tabs built before this load were not watched, so which ones read the flag is unknown.
		if (!PermissionTracker.recorded(cached) || PermissionTracker.readPermissions(tab)) {
			original.call(tab, parameters);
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
				tab.buildContents(cached);
			}
		}
		jeituned$toRestore.clear();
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
