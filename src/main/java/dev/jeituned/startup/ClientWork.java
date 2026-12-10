package dev.jeituned.startup;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

/**
 * Work the loader thread hands to the client thread, run a few milliseconds per frame so a
 * background JEI load never holds a frame for long. Each item still runs whole: a plugin call that
 * takes 100 ms holds that one frame for 100 ms.
 */
public final class ClientWork {
	private static final long SLICE_NANOS = 4_000_000L;
	private static final long GRACE_NANOS = 200_000L;
	private static final ConcurrentLinkedQueue<Item<?>> QUEUE = new ConcurrentLinkedQueue<>();
	private static volatile int generation;
	/** The generation the load on this (loader) thread started in. */
	private static final ThreadLocal<Integer> LOAD_GENERATION = new ThreadLocal<>();
	private static long totalNanos;
	private static long worstFrameNanos;
	private static int items;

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
		String stats = "%d plugin calls, %d ms in total, worst frame %d ms".formatted(
			items, totalNanos / 1_000_000, worstFrameNanos / 1_000_000);
		items = 0;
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
	 * usually arrives a few microseconds after the last one finished. Waiting that long, rather than
	 * ending the slice, lets a frame run many small calls instead of one.
	 */
	private static Item<?> nextBefore(long deadline) {
		long now = System.nanoTime();
		if (now >= deadline) {
			return null;
		}
		long graceEnd = Math.min(deadline, now + GRACE_NANOS);
		Item<?> next;
		while ((next = QUEUE.poll()) == null && System.nanoTime() < graceEnd) {
			Thread.onSpinWait();
		}
		return next;
	}

	public static void onRenderFrame(RenderFrameEvent.Post event) {
		Item<?> item = QUEUE.poll();
		if (item == null) {
			return;
		}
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
