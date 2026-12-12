package dev.jeituned.tooltip;

import java.util.ArrayList;
import java.util.List;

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

	/** Pending indexes in build order: other prefixes first, the costly tooltip index last. */
	private static final List<WeakReference<DeferredSearchStorage<?, ?>>> PENDING = new ArrayList<>();

	private TooltipIndexer() {
	}

	/** A rebuilt index replaces the pending one with the same prefix. */
	public static synchronized void schedule(DeferredSearchStorage<?, ?> storage) {
		PENDING.removeIf(ref -> {
			DeferredSearchStorage<?, ?> other = ref.get();
			return other == null || other.prefix() == storage.prefix();
		});
		boolean tooltips = storage.prefix() == '$';
		if (tooltips) {
			PENDING.add(new WeakReference<>(storage));
		} else {
			int index = 0;
			while (index < PENDING.size() && !isTooltips(PENDING.get(index).get())) {
				index++;
			}
			PENDING.add(index, new WeakReference<>(storage));
		}
		LOGGER.info("Deferred JEI '{}' search index for {} ingredients", storage.prefix(), storage.total());
	}

	private static boolean isTooltips(@Nullable DeferredSearchStorage<?, ?> storage) {
		return storage != null && storage.prefix() == '$';
	}

	/** JEI stopped: its indexes belong to a runtime that is gone, so nothing pending is built any more. */
	public static synchronized void clear() {
		PENDING.clear();
	}

	public static void onRenderFrame(RenderFrameEvent.Post event) {
		// Tooltips read world data and server configs; without a world they fail or are wrong.
		if (Minecraft.getInstance().level == null) {
			return;
		}
		DeferredSearchStorage<?, ?> storage;
		synchronized (TooltipIndexer.class) {
			storage = null;
			while (!PENDING.isEmpty() && (storage = PENDING.getFirst().get()) == null) {
				PENDING.removeFirst();
			}
			if (storage == null) {
				return;
			}
		}
		if (storage.isDone()) {
			finished(storage);
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (net.minecraft.client.gui.screens.Screen.hasShiftDown() || net.minecraft.client.gui.screens.Screen.hasControlDown() || net.minecraft.client.gui.screens.Screen.hasAltDown()) {
			return;
		}
		if (storage.indexUntil(System.nanoTime() + SLICE_NANOS)) {
			finished(storage);
		}
	}

	/** The ingredient filter searching these indexes, refreshed when one is done: it may hold partial results. */
	private static WeakReference<Runnable> filterRefresh = new WeakReference<>(null);

	public static synchronized void setFilterRefresh(Runnable refresh) {
		filterRefresh = new WeakReference<>(refresh);
	}

	private static void finished(DeferredSearchStorage<?, ?> storage) {
		Runnable refresh;
		synchronized (TooltipIndexer.class) {
			if (!PENDING.removeIf(ref -> ref.get() == storage)) {
				return;
			}
			LOGGER.info("JEI '{}' search index ready: {} ingredients, {} ms of work spread over frames",
				storage.prefix(), storage.total(), storage.workNanos() / 1_000_000);
			refresh = filterRefresh.get();
		}
		if (refresh != null) {
			refresh.run();
		}
	}
}
