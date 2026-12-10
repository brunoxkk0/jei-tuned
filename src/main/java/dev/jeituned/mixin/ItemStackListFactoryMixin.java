package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jeituned.JeiTunedConfig;
import mezz.jei.library.plugins.vanilla.ingredients.ItemStackListFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.CreativeModeTabSearchRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * JEI fills its item list by building every creative tab, but with its own parameters, so vanilla's
 * creative-tab cache stays empty and the first creative inventory builds every tab again (seconds in a
 * big pack). When JEI's parameters are the ones the creative inventory will use, build the tabs once
 * through vanilla's cache instead, and fill the creative search trees as the creative inventory would.
 */
@Mixin(value = ItemStackListFactory.class, remap = false)
public abstract class ItemStackListFactoryMixin {
	@WrapOperation(
		method = "lambda$create$2",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/CreativeModeTab;buildContents(Lnet/minecraft/world/item/CreativeModeTab$ItemDisplayParameters;)V")
	)
	private static void jeituned$shareCreativeTabs(CreativeModeTab tab, CreativeModeTab.ItemDisplayParameters parameters, Operation<Void> original) {
		if (!JeiTunedConfig.SHARE_CREATIVE_TABS.getAsBoolean() || !jeituned$sameAsCreativeInventory(parameters)) {
			original.call(tab, parameters);
			return;
		}
		if (CreativeModeTabs.tryRebuildTabContents(parameters.enabledFeatures(), parameters.hasPermissions(), parameters.holders())) {
			jeituned$updateSearchTrees(parameters);
		}
		CreativeModeTab.ItemDisplayParameters cached = CreativeModeTabsAccessor.jeituned$cachedParameters();
		if (cached == null || cached.needsUpdate(parameters.enabledFeatures(), parameters.hasPermissions(), parameters.holders())) {
			original.call(tab, parameters);
		}
	}

	/** The parameters CreativeModeInventoryScreen builds with; anything else would make it rebuild anyway. */
	private static boolean jeituned$sameAsCreativeInventory(CreativeModeTab.ItemDisplayParameters parameters) {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.level == null || !minecraft.isSameThread()) {
			return false;
		}
		boolean screenPermissions = player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get();
		return parameters.hasPermissions() == screenPermissions
			&& parameters.enabledFeatures().equals(player.connection.enabledFeatures())
			&& parameters.holders() == player.level().registryAccess();
	}

	/** What CreativeModeInventoryScreen does after it rebuilds the tabs. */
	private static void jeituned$updateSearchTrees(CreativeModeTab.ItemDisplayParameters parameters) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		SessionSearchTrees searchTrees = player.connection.searchTrees();
		CreativeModeTabs.allTabs().stream().filter(CreativeModeTab::hasSearchBar).forEach(tab -> {
			List<ItemStack> list = List.copyOf(tab.getDisplayItems());
			searchTrees.updateCreativeTooltips(parameters.holders(), list, CreativeModeTabSearchRegistry.getNameSearchKey(tab));
			searchTrees.updateCreativeTags(list, CreativeModeTabSearchRegistry.getTagSearchKey(tab));
		});
	}
}
