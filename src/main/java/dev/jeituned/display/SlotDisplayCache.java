package dev.jeituned.display;

import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.library.ingredients.SlotDisplayData;
import mezz.jei.library.ingredients.SlotIngredient;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Remembers how JEI resolved a slot display while recipes are being registered.
 * <p>
 * The same tag or item display appears in thousands of recipes, and JEI resolves it from scratch each time.
 * Only vanilla displays whose resolution is a pure function of their value are cached; the trim and dye demo
 * displays seed randomness with their identity, and mod displays are unknown, so those always resolve fresh.
 * Resolved {@link SlotIngredient}s are immutable records, so sharing them between recipes is safe.
 * <p>
 * Run with {@code -Djeituned.verifySlotDisplayCache=true} to resolve every hit again and compare.
 */
public final class SlotDisplayCache {
	private static final Logger LOGGER = LogManager.getLogger("JEI Tuned");
	private static final boolean VERIFY = Boolean.getBoolean("jeituned.verifySlotDisplayCache");

	private record Key(ContextMapRef contextMap, RecipeIngredientRole role, @Nullable IIngredientType<?> type, SlotDisplay display) {
	}

	private record ContextMapRef(ContextMap contextMap) {
		@Override
		public boolean equals(Object o) {
			return o instanceof ContextMapRef other && other.contextMap == contextMap;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(contextMap);
		}
	}

	private static @Nullable Map<Key, List<? extends SlotIngredient<?>>> cache;
	private static int hits;
	private static int misses;
	private static int mismatches;

	private SlotDisplayCache() {
	}

	public static synchronized void open() {
		cache = new HashMap<>();
		hits = 0;
		misses = 0;
		mismatches = 0;
	}

	public static synchronized void close() {
		if (cache != null) {
			LOGGER.info("Slot display cache: {} hits, {} misses, {} distinct displays{}", hits, misses, cache.size(),
				VERIFY ? ", " + mismatches + " verification mismatches" : "");
		}
		cache = null;
	}

	/** Returns the resolution of {@code display}, from the cache when allowed. {@code type} null means every type. */
	@SuppressWarnings("unchecked")
	public static synchronized <S extends SlotIngredient<?>> List<S> resolve(
		IIngredientManager ingredientManager,
		ContextMap contextMap,
		RecipeIngredientRole role,
		@Nullable IIngredientType<?> type,
		SlotDisplay display,
		Supplier<List<S>> resolver
	) {
		Map<Key, List<? extends SlotIngredient<?>>> current = cache;
		if (current == null || !isPure(display)) {
			return resolver.get();
		}
		Key key = new Key(new ContextMapRef(contextMap), role, type, display);
		List<S> cached = (List<S>) current.get(key);
		if (cached != null) {
			hits++;
			if (VERIFY && !same(ingredientManager, cached, resolver.get())) {
				mismatches++;
				LOGGER.warn("Slot display cache mismatch for {} ({}, {})", display, role, type);
			}
			return cached;
		}
		misses++;
		List<S> resolved = List.copyOf(resolver.get());
		current.put(key, resolved);
		return resolved;
	}

	/** True for vanilla displays whose resolution depends only on their value. */
	static boolean isPure(SlotDisplay display) {
		return switch (display) {
			case SlotDisplay.TagSlotDisplay ignored -> true;
			case SlotDisplay.ItemSlotDisplay ignored -> true;
			case SlotDisplay.ItemStackSlotDisplay ignored -> true;
			case SlotDisplay.Empty ignored -> display.getClass() == SlotDisplay.Empty.class;
			case SlotDisplay.AnyFuel ignored -> display.getClass() == SlotDisplay.AnyFuel.class;
			case SlotDisplay.Composite composite -> composite.contents().stream().allMatch(SlotDisplayCache::isPure);
			case SlotDisplay.OnlyWithComponent only -> isPure(only.source());
			case SlotDisplay.WithAnyPotion potion -> isPure(potion.display());
			case SlotDisplay.WithRemainder remainder -> isPure(remainder.input()) && isPure(remainder.remainder());
			default -> false;
		};
	}

	private static boolean same(IIngredientManager ingredientManager, List<? extends SlotIngredient<?>> a, List<? extends SlotIngredient<?>> b) {
		if (a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			SlotIngredient<?> x = a.get(i);
			SlotIngredient<?> y = b.get(i);
			if (!uid(ingredientManager, x.typedIngredient()).equals(uid(ingredientManager, y.typedIngredient()))) {
				return false;
			}
			if (!sameData(ingredientManager, x.slotDisplayData(), y.slotDisplayData())) {
				return false;
			}
		}
		return true;
	}

	private static boolean sameData(IIngredientManager ingredientManager, @Nullable SlotDisplayData<?> x, @Nullable SlotDisplayData<?> y) {
		if (x == null || y == null) {
			return x == y;
		}
		if (x.info().matchesAllSubtypes() != y.info().matchesAllSubtypes()
			|| !x.info().tagKey().equals(y.info().tagKey())
			|| !x.info().tooltipHeader().equals(y.info().tooltipHeader())
			|| x.ingredients().size() != y.ingredients().size()) {
			return false;
		}
		for (int i = 0; i < x.ingredients().size(); i++) {
			if (!uid(ingredientManager, x.ingredients().get(i)).equals(uid(ingredientManager, y.ingredients().get(i)))) {
				return false;
			}
		}
		return true;
	}

	private static <T> Object uid(IIngredientManager ingredientManager, ITypedIngredient<T> ingredient) {
		IIngredientHelper<T> helper = ingredientManager.getIngredientHelper(ingredient.getType());
		return List.of(ingredient.getType().getUid(), Objects.requireNonNull(helper.getUid(ingredient, UidContext.Recipe)));
	}
}
