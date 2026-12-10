package dev.jeituned.status;

import dev.jeituned.JeiTunedConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Test aid ({@code debug.openInventoryAfterReadySeconds}): opens the player inventory once, a few
 * seconds after JEI is ready, and logs how long the frames around it took.
 */
public final class InventoryProbe {
	private static final Logger LOGGER = LogManager.getLogger("JEI Tuned");
	private static final long WATCH_NANOS = 3_000_000_000L;

	private static long openAtNanos;
	private static long openedNanos;
	private static long lastFrameNanos;
	private static long worstFrameNanos;
	private static long firstFrameNanos;
	private static boolean done;

	private InventoryProbe() {
	}

	static void jeiReady() {
		int seconds = JeiTunedConfig.OPEN_INVENTORY_AFTER_READY.getAsInt();
		if (seconds > 0 && !done && openAtNanos == 0) {
			openAtNanos = System.nanoTime() + seconds * 1_000_000_000L;
		}
	}

	public static void onRenderFrame(RenderFrameEvent.Post event) {
		if (openAtNanos == 0 || done) {
			return;
		}
		long now = System.nanoTime();
		Minecraft minecraft = Minecraft.getInstance();
		if (openedNanos == 0) {
			// An unfocused window shows the pause menu; the probe replaces it.
			if (now >= openAtNanos && minecraft.player != null
				&& (minecraft.screen == null || minecraft.screen instanceof PauseScreen)) {
				LOGGER.info("debug.openInventoryAfterReadySeconds: opening the inventory");
				openedNanos = System.nanoTime();
				minecraft.setScreen(new InventoryScreen(minecraft.player));
				lastFrameNanos = openedNanos;
			}
			return;
		}
		long frame = now - lastFrameNanos;
		lastFrameNanos = now;
		if (firstFrameNanos == 0) {
			firstFrameNanos = now - openedNanos;
		}
		worstFrameNanos = Math.max(worstFrameNanos, frame);
		if (now - openedNanos >= WATCH_NANOS) {
			done = true;
			LOGGER.info("Inventory probe: first frame after opening {} ms, worst frame in the next 3 s {} ms",
				firstFrameNanos / 1_000_000, worstFrameNanos / 1_000_000);
		}
	}
}
