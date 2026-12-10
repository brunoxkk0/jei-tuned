package dev.jeituned.brewing;

import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Answers "which element of this collection equals the candidate?" in O(1) by mirroring the
 * collection in a {@link HashMap}. Lookups use {@code hashCode}/{@code equals}, matching a linear
 * scan with {@code candidate::equals} for any type whose equality is symmetric and hash-consistent.
 * <p>
 * The mirror follows one collection at a time and is rebuilt whenever a different collection is
 * passed or its size no longer matches, which catches mutations made outside the tracked calls.
 */
public final class BrewingRecipeIndex {
	private static WeakReference<Collection<?>> owner = new WeakReference<>(null);
	private static final Map<Object, Object> mirror = new HashMap<>();

	private BrewingRecipeIndex() {
	}

	public static synchronized Object find(Collection<?> collection, Object candidate) {
		sync(collection);
		return mirror.get(candidate);
	}

	public static synchronized void added(Collection<?> collection, Object value) {
		if (owner.get() == collection) {
			mirror.putIfAbsent(value, value);
		}
	}

	public static synchronized void removed(Collection<?> collection, Object value) {
		if (owner.get() == collection) {
			mirror.remove(value);
		}
	}

	private static void sync(Collection<?> collection) {
		if (owner.get() == collection && mirror.size() == collection.size()) {
			return;
		}
		mirror.clear();
		for (Object value : collection) {
			mirror.putIfAbsent(value, value);
		}
		owner = new WeakReference<>(collection);
	}

	/** Lets the last tracked collection be garbage collected once JEI is done with it. */
	public static synchronized void clear() {
		mirror.clear();
		owner = new WeakReference<>(null);
	}
}
