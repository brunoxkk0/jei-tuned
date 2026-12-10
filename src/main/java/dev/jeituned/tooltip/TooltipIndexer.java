package dev.jeituned.tooltip;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * Builds JEI's tooltip search index a slice per frame on the render thread, after JEI has started.
 * <p>
 * Mods add "hold Shift/Ctrl/Alt for more" lines to tooltips, so no slice runs while one of those is held:
 * the index must hold the same lines JEI would have indexed at startup.
 */
public final class TooltipIndexer {
	private static final Logger LOGGER = LogManager.getLogger("JEI Tuned");
	private static final long SLICE_NANOS = 4_000_000L;

	private static @Nullable WeakReference<DeferredSearchStorage<?, ?>> current;

	private TooltipIndexer() {
	}

	public static synchronized void schedule(DeferredSearchStorage<?, ?> storage) {
		current = new WeakReference<>(storage);
		LOGGER.info("Deferred JEI tooltip search index for {} ingredients", storage.total());
	}

	public static void onRenderFrame(RenderFrameEvent.Post event) {
		DeferredSearchStorage<?, ?> storage;
		synchronized (TooltipIndexer.class) {
			storage = current == null ? null : current.get();
			if (storage == null) {
				current = null;
				return;
			}
		}
		if (storage.isDone()) {
			finished(storage);
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.hasShiftDown() || minecraft.hasControlDown() || minecraft.hasAltDown()) {
			return;
		}
		if (storage.indexUntil(System.nanoTime() + SLICE_NANOS)) {
			finished(storage);
		}
	}

	private static synchronized void finished(DeferredSearchStorage<?, ?> storage) {
		if (current != null && current.get() == storage) {
			current = null;
			LOGGER.info("JEI tooltip search index ready: {} ingredients, {} ms of work spread over frames",
				storage.total(), storage.workNanos() / 1_000_000);
		}
	}
}
