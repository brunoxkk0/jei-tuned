package dev.jeituned.display;

import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Remembers the item UID JEI computed for a typed ingredient while recipes are being registered.
 * <p>
 * Typed item stacks are immutable, and {@link SlotDisplayCache} makes recipes share them, so the same
 * instance is asked for its UID thousands of times. Returning the same UID object also lets JEI's UID maps
 * compare keys by reference instead of deep-comparing component maps.
 */
public final class UidCache {
	private static final Logger LOGGER = LogManager.getLogger("JEI Tuned");

	private static @Nullable Map<UidContext, Map<ITypedIngredient<?>, Object>> cache;
	private static boolean verify;
	private static int hits;
	private static int misses;
	private static int mismatches;

	private UidCache() {
	}

	public static synchronized void open(boolean verifyHits) {
		cache = new EnumMap<>(UidContext.class);
		verify = verifyHits;
		hits = 0;
		misses = 0;
		mismatches = 0;
	}

	public static synchronized void close() {
		if (cache != null) {
			LOGGER.info("UID cache: {} hits, {} misses{}", hits, misses,
				verify ? ", " + mismatches + " verification mismatches" : "");
		}
		cache = null;
	}

	public static synchronized Object getUid(ITypedIngredient<?> ingredient, UidContext context, Supplier<Object> compute) {
		Map<UidContext, Map<ITypedIngredient<?>, Object>> current = cache;
		if (current == null) {
			return compute.get();
		}
		Map<ITypedIngredient<?>, Object> byIngredient = current.computeIfAbsent(context, c -> new IdentityHashMap<>());
		Object uid = byIngredient.get(ingredient);
		if (uid != null) {
			hits++;
			if (verify && !uid.equals(compute.get())) {
				mismatches++;
				LOGGER.warn("UID cache mismatch for {} ({})", ingredient, context);
			}
			return uid;
		}
		misses++;
		uid = compute.get();
		byIngredient.put(ingredient, uid);
		return uid;
	}
}
