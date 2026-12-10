package dev.jeituned.brewing;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;

class BrewingRecipeIndexTest {
	/** Equal by uid only, like JEI's JeiBrewingRecipe, so equal recipes are distinct instances. */
	private record Recipe(String uid, int reagent) {
		@Override
		public boolean equals(Object o) {
			return o instanceof Recipe other && other.uid.equals(uid);
		}

		@Override
		public int hashCode() {
			return uid.hashCode();
		}
	}

	private static Object linear(Set<Recipe> recipes, Recipe candidate) {
		return recipes.stream().filter(candidate::equals).findFirst().orElse(null);
	}

	@AfterEach
	void reset() {
		BrewingRecipeIndex.clear();
	}

	@Test
	void agreesWithLinearScanThroughTrackedAndUntrackedMutations() {
		Random random = new Random(3);
		Set<Recipe> recipes = new HashSet<>();
		for (int step = 0; step < 20_000; step++) {
			Recipe candidate = new Recipe("uid" + random.nextInt(500), step);
			assertSame(linear(recipes, candidate), BrewingRecipeIndex.find(recipes, candidate));
			Object existing = BrewingRecipeIndex.find(recipes, candidate);
			if (existing == null) {
				if (recipes.add(candidate)) {
					BrewingRecipeIndex.added(recipes, candidate);
				}
			} else if (random.nextBoolean()) {
				// Replace, as JEI does when merging reagents.
				recipes.remove(existing);
				BrewingRecipeIndex.removed(recipes, existing);
				Recipe replacement = new Recipe(candidate.uid(), -step);
				recipes.add(replacement);
				BrewingRecipeIndex.added(recipes, replacement);
			}
			if (step % 997 == 0) {
				// Mutation the index never hears about: the size check forces a resync.
				recipes.add(new Recipe("external" + step, 0));
			}
		}
	}

	@Test
	void followsWhicheverCollectionIsPassed() {
		Set<Recipe> first = new HashSet<>(Set.of(new Recipe("a", 1)));
		Set<Recipe> second = new HashSet<>(Set.of(new Recipe("a", 2)));
		assertSame(first.iterator().next(), BrewingRecipeIndex.find(first, new Recipe("a", 9)));
		assertSame(second.iterator().next(), BrewingRecipeIndex.find(second, new Recipe("a", 9)));
		assertSame(null, BrewingRecipeIndex.find(second, new Recipe("b", 9)));
		assertSame(Objects.requireNonNull(first.iterator().next()), BrewingRecipeIndex.find(first, new Recipe("a", 0)));
	}
}
