package dev.jeituned.mixin;

import dev.jeituned.anvil.OffscreenMenu;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.ContainerSynchronizer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * {@code broadcastChanges()} copies every slot into the menu's last-sent state and pushes differences to
 * listeners and the remote client. For an offscreen menu with neither, that work has no observer:
 * the copied state is only read by later broadcasts. JEI's fake anvil calls it on every slot change.
 */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin implements OffscreenMenu {
	@Shadow
	@Final
	private List<ContainerListener> containerListeners;

	@Shadow
	private @Nullable ContainerSynchronizer synchronizer;

	@Unique
	private boolean jeituned$offscreen;

	@Override
	public void jeituned$markOffscreen() {
		this.jeituned$offscreen = true;
	}

	@Inject(method = "broadcastChanges", at = @At("HEAD"), cancellable = true)
	private void jeituned$skipUnobservedBroadcast(CallbackInfo callback) {
		if (this.jeituned$offscreen && this.synchronizer == null && this.containerListeners.isEmpty()) {
			callback.cancel();
		}
	}
}
