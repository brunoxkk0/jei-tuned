package dev.jeituned.display;

import mezz.jei.library.ingredients.SlotDisplayIngredientResolver;
import mezz.jei.library.load.PluginLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(EphemeralTestServerProvider.class)
class SlotDisplayCacheTest {
	@Test
	void onlyValueDeterminedVanillaDisplaysAreCached(MinecraftServer server) {
		SlotDisplay tag = new SlotDisplay.TagSlotDisplay(TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("planks")));
		SlotDisplay item = new SlotDisplay.ItemSlotDisplay(Items.STICK);
		assertTrue(SlotDisplayCache.isPure(tag));
		assertTrue(SlotDisplayCache.isPure(item));
		assertTrue(SlotDisplayCache.isPure(new SlotDisplay.Composite(List.of(tag, item))));
		assertTrue(SlotDisplayCache.isPure(new SlotDisplay.WithRemainder(tag, item)));
		assertTrue(SlotDisplayCache.isPure(SlotDisplay.Empty.INSTANCE));
		assertTrue(SlotDisplayCache.isWorthCaching(tag));
		assertFalse(SlotDisplayCache.isWorthCaching(item), "single items are cheaper to resolve than to cache");

		@SuppressWarnings("unchecked")
		Holder<TrimPattern> pattern = org.mockito.Mockito.mock(Holder.class);
		SlotDisplay trim = new SlotDisplay.SmithingTrimDemoSlotDisplay(item, item, pattern);
		assertFalse(SlotDisplayCache.isPure(trim), "trim demo seeds randomness with its identity");
		assertFalse(SlotDisplayCache.isPure(new SlotDisplay.DyedSlotDemo(item, item)), "dye demo seeds randomness with its identity");
		assertFalse(SlotDisplayCache.isPure(new SlotDisplay.Composite(List.of(tag, trim))));
		assertFalse(SlotDisplayCache.isPure(new SlotDisplay.WithRemainder(trim, item)));
	}

	@Test
	void cacheIsTransparentAndOnlyOpenWhileRegistering(MinecraftServer server) {
		SlotDisplay tag = new SlotDisplay.TagSlotDisplay(TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("planks")));
		var context = net.minecraft.util.context.ContextMap.EMPTY;
		int[] calls = {0};
		// Closed: always resolves.
		SlotDisplayCache.resolve(null, context, mezz.jei.api.recipe.RecipeIngredientRole.INPUT, null, tag, () -> { calls[0]++; return List.of(); });
		SlotDisplayCache.resolve(null, context, mezz.jei.api.recipe.RecipeIngredientRole.INPUT, null, tag, () -> { calls[0]++; return List.of(); });
		assertTrue(calls[0] == 2);
		SlotDisplayCache.open(false);
		try {
			SlotDisplayCache.resolve(null, context, mezz.jei.api.recipe.RecipeIngredientRole.INPUT, null, tag, () -> { calls[0]++; return List.of(); });
			SlotDisplayCache.resolve(null, context, mezz.jei.api.recipe.RecipeIngredientRole.INPUT, null, tag, () -> { calls[0]++; return List.of(); });
			assertTrue(calls[0] == 3, "a repeated display resolves once");
			SlotDisplayCache.resolve(null, context, mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT, null, tag, () -> { calls[0]++; return List.of(); });
			assertTrue(calls[0] == 4, "role is part of the key");
		} finally {
			SlotDisplayCache.close();
		}
	}

	@Test
	void mixinsAreMerged() {
		assertHandler(SlotDisplayIngredientResolver.class, "cacheAllTypes");
		assertHandler(SlotDisplayIngredientResolver.class, "cacheOneType");
		assertHandler(PluginLoader.class, "cacheSlotDisplays");
	}

	private static void assertHandler(Class<?> target, String handler) {
		List<String> names = Arrays.stream(target.getDeclaredMethods()).map(Method::getName).toList();
		assertTrue(names.stream().anyMatch(n -> n.endsWith("jeituned$" + handler)), () -> handler + " missing: " + names);
	}
}
