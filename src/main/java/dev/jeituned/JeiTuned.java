package dev.jeituned;

import dev.jeituned.startup.ClientWork;
import dev.jeituned.status.InventoryProbe;
import dev.jeituned.status.LoadingStatus;
import dev.jeituned.tooltip.TooltipIndexer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = JeiTuned.MOD_ID, dist = Dist.CLIENT)
public final class JeiTuned {
	public static final String MOD_ID = "jeituned";

	public JeiTuned(ModContainer container) {
		container.registerConfig(ModConfig.Type.CLIENT, JeiTunedConfig.SPEC);
		NeoForge.EVENT_BUS.addListener(TooltipIndexer::onRenderFrame);
		NeoForge.EVENT_BUS.addListener(ClientWork::onRenderFrame);
		NeoForge.EVENT_BUS.addListener(LoadingStatus::render);
		NeoForge.EVENT_BUS.addListener(InventoryProbe::onRenderFrame);
	}
}
