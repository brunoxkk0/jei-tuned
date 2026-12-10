package dev.jeituned.startup;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * The one thread JEI loads on. A single thread keeps loads in order: a load stopped part way
 * (leaving a world, a datapack reload) finishes before the next one begins, so the static caches
 * open during recipe registration are never shared by two loads.
 */
public final class BackgroundStart {
	private static volatile Thread loaderThread;
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "JEI Tuned Loader");
		loaderThread = thread;
		thread.setDaemon(true);
		thread.setPriority(Thread.NORM_PRIORITY - 1);
		return thread;
	});

	private BackgroundStart() {
	}

	/**
	 * Whether the caller is the loader thread. Everything it touches while loading belongs to a
	 * runtime that is not published yet, so JEI's main-thread checks do not apply to it.
	 */
	public static boolean isLoaderThread() {
		return Thread.currentThread() == loaderThread;
	}

	public static <T> void run(Supplier<T> work, BiConsumer<T, Throwable> done) {
		CompletableFuture.supplyAsync(work, EXECUTOR).whenComplete(done);
	}

	/**
	 * Runs {@code work} on the client (render) thread and waits for it. For the parts of loading
	 * that touch OpenGL, such as baking a font glyph the first time a plugin measures text.
	 */
	public static <T> T onClientThread(Supplier<T> work) {
		if (RenderSystem.isOnRenderThread()) {
			return work.get();
		}
		return Minecraft.getInstance().submit(work).join();
	}
}
