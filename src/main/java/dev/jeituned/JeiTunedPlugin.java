package dev.jeituned;

import dev.jeituned.search.GramSearchStorageFactory;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IAdvancedSearchRegistration;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class JeiTunedPlugin implements IModPlugin {
	private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(JeiTuned.MOD_ID, "search");

	@Override
	public ResourceLocation getPluginUid() {
		return UID;
	}

	@Override
	public void registerAdvancedSearch(IAdvancedSearchRegistration registration) {
		if (JeiTunedConfig.GRAM_INDEX.getAsBoolean()) {
			registration.replaceSearchStorage(new GramSearchStorageFactory());
		}
	}
}
