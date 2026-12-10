package dev.jeituned.mixin;

import dev.jeituned.JeiTunedConfig;
import dev.jeituned.anvil.OffscreenMenu;
import mezz.jei.library.plugins.vanilla.anvil.AnvilHelper;
import net.minecraft.world.inventory.AnvilMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marks the fake anvil JEI builds its enchanting recipes with as an offscreen menu. */
@Mixin(value = AnvilHelper.class, remap = false)
public abstract class AnvilHelperMixin {
	@Inject(method = "getFakeAnvilMenu", at = @At("RETURN"))
	private static void jeituned$markFakeAnvil(CallbackInfoReturnable<AnvilMenu> callback) {
		if (JeiTunedConfig.ANVIL_SKIP_SYNC.getAsBoolean()) {
			((OffscreenMenu) callback.getReturnValue()).jeituned$markOffscreen();
		}
	}
}
