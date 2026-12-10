package dev.jeituned;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(value = JeiTuned.MOD_ID, dist = Dist.CLIENT)
public final class JeiTuned {
	public static final String MOD_ID = "jeituned";

	public JeiTuned(ModContainer container) {
		container.registerConfig(ModConfig.Type.CLIENT, JeiTunedConfig.SPEC);
	}
}
