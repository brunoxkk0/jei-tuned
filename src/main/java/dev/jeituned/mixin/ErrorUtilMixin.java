package dev.jeituned.mixin;

import dev.jeituned.startup.BackgroundStart;
import mezz.jei.common.util.ErrorUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Plugins may call runtime methods such as {@code removeIngredientsAtRuntime} while registering
 * recipes. On the loader thread they act on the runtime being built, which no other thread can
 * see yet, so JEI's main-thread check is skipped there.
 */
@Mixin(value = ErrorUtil.class, remap = false)
public abstract class ErrorUtilMixin {
	@Inject(method = "assertMainThread", at = @At("HEAD"), cancellable = true)
	private static void jeituned$allowLoaderThread(CallbackInfo ci) {
		if (BackgroundStart.isLoaderThread()) {
			ci.cancel();
		}
	}
}
