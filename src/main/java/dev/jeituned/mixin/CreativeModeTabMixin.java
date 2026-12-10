package dev.jeituned.mixin;

import dev.jeituned.creative.PermissionTracker;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeTab.class)
public abstract class CreativeModeTabMixin {
	@Inject(method = "buildContents", at = @At("HEAD"))
	private void jeituned$beforeBuild(CreativeModeTab.ItemDisplayParameters parameters, CallbackInfo ci) {
		PermissionTracker.beforeBuild();
	}

	@Inject(method = "buildContents", at = @At("RETURN"))
	private void jeituned$afterBuild(CreativeModeTab.ItemDisplayParameters parameters, CallbackInfo ci) {
		PermissionTracker.afterBuild((CreativeModeTab) (Object) this);
	}
}
