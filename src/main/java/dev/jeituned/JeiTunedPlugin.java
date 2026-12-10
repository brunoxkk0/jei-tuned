package dev.jeituned;

import dev.jeituned.search.GramSearchStorageFactory;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IAdvancedSearchRegistration;
import net.minecraft.resources.Identifier;

@JeiPlugin
public final class JeiTunedPlugin implements IModPlugin {
	private static final Identifier UID = Identifier.fromNamespaceAndPath(JeiTuned.MOD_ID, "search");

	@Override
	public Identifier getPluginUid() {
		return UID;
	}

	@Override
	public void registerAdvancedSearch(IAdvancedSearchRegistration registration) {
		if (JeiTunedConfig.GRAM_INDEX.getAsBoolean()) {
			registration.replaceSearchStorage(new GramSearchStorageFactory());
		}
	}
}
