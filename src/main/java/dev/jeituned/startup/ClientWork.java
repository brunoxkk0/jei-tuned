package dev.jeituned.startup;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Work the loader thread hands to the client thread, run up to 40 ms per frame so a
 * background JEI load never holds a frame for long. The slice is that wide because every hand-off
 * waits for a frame, and frames are slow while the player joins: a 4 ms slice made a load take
 * twice as long as JEI on its own. Each item still runs whole: a plugin call that
 * takes 100 ms holds that one frame for 100 ms.
 */
public final class ClientWork {
	private static final long SLICE_NANOS = 40_000_000L;
	private static final long GRACE_NANOS = 2_000_000L;
	private static final LinkedBlockingQueue<Item<?>> QUEUE = new LinkedBlockingQueue<>();
	private static volatile int generation;
	/** The generation the load on this (loader) thread started in. */
	private static final ThreadLocal<Integer> LOAD_GENERATION = new ThreadLocal<>();
	private static long totalNanos;
	private static long worstFrameNanos;
	private static int items;
	private static int frames;

	private record Item<T>(Supplier<T> work, CompletableFuture<T> done, int generation) {
		void run() {
			if (generation != ClientWork.generation) {
				done.completeExceptionally(new CancellationException("JEI load was stopped"));
				return;
			}
			try {
				done.complete(work.get());
			} catch (Throwable failure) {
				done.completeExceptionally(failure);
			}
		}
	}

	private ClientWork() {
	}

	/** Called on the loader thread when a load begins; its work is cancelled by the next {@link #cancelPending()}. */
	public static void beginLoad() {
		LOAD_GENERATION.set(generation);
	}

	/** Whether the load running on this thread was stopped. */
	public static boolean isCancelled() {
		Integer load = LOAD_GENERATION.get();
		return load != null && load != generation;
	}

	/** Fails every queued and future item of the current load; the loader thread then gives up. */
	public static void cancelPending() {
		generation++;
		Item<?> item;
		while ((item = QUEUE.poll()) != null) {
			item.run();
		}
	}

	/** Client-thread time spent on handed-off work since the last call, for the startup log; resets it. */
	public static String takeStats() {
		String stats = "%d plugin calls in %d frames, %d ms in total, worst frame %d ms".formatted(
			items, frames, totalNanos / 1_000_000, worstFrameNanos / 1_000_000);
		items = 0;
		frames = 0;
		totalNanos = 0;
		worstFrameNanos = 0;
		return stats;
	}

	/** Runs {@code work} on the client thread in the next frame slice and waits for it. */
	public static <T> T runAndWait(Supplier<T> work) {
		if (Minecraft.getInstance().isSameThread()) {
			return work.get();
		}
		CompletableFuture<T> done = new CompletableFuture<>();
		Integer load = LOAD_GENERATION.get();
		QUEUE.add(new Item<>(work, done, load != null ? load : generation));
		try {
			return done.join();
		} catch (CompletionException wrapped) {
			Throwable cause = wrapped.getCause();
			if (cause instanceof RuntimeException runtime) {
				throw runtime;
			}
			if (cause instanceof Error error) {
				throw error;
			}
			throw wrapped;
		}
	}

	/**
	 * The loader thread hands over one plugin call at a time and waits for it, so the next call
	 * usually arrives shortly after the last one finished. Waiting that long, rather than
	 * ending the slice, lets a frame run many small calls instead of one.
	 */
	private static Item<?> nextBefore(long deadline) {
		long wait = Math.min(deadline - System.nanoTime(), GRACE_NANOS);
		if (wait <= 0) {
			return null;
		}
		try {
			return QUEUE.poll(wait, TimeUnit.NANOSECONDS);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	public static void onRenderFrame(RenderFrameEvent.Post event) {
		Item<?> item = QUEUE.poll();
		if (item == null) {
			return;
		}
		frames++;
		long start = System.nanoTime();
		long deadline = start + SLICE_NANOS;
		while (item != null) {
			item.run();
			items++;
			item = nextBefore(deadline);
		}
		long spent = System.nanoTime() - start;
		totalNanos += spent;
		worstFrameNanos = Math.max(worstFrameNanos, spent);
	}
}
