package dev.jeituned.mixin;

import dev.jeituned.creative.PermissionTracker;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreativeModeTab.ItemDisplayParameters.class)
public abstract class ItemDisplayParametersMixin {
	@Inject(method = "hasPermissions", at = @At("HEAD"))
	private void jeituned$permissionsRead(CallbackInfoReturnable<Boolean> cir) {
		PermissionTracker.permissionsRead();
	}
}
