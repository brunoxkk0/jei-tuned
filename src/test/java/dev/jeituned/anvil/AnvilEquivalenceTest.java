package dev.jeituned.anvil;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.entity.player.Player;
import org.mockito.Answers;
import org.mockito.Mockito;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The same anvil, driven the way JEI drives it, must give the same results with and without syncing. */
@ExtendWith(EphemeralTestServerProvider.class)
class AnvilEquivalenceTest {
	@Test
	void offscreenAnvilComputesTheSameEnchantingResults(MinecraftServer server) {
		// The test server has no levels, so no real player; the anvil only reads abilities from it.
		Player player = Mockito.mock(Player.class, Mockito.withSettings().defaultAnswer(Answers.RETURNS_DEEP_STUBS));
		AnvilMenu normal = new AnvilMenu(0, new Inventory(player, new EntityEquipment()));
		AnvilMenu offscreen = new AnvilMenu(1, new Inventory(player, new EntityEquipment()));
		((OffscreenMenu) offscreen).jeituned$markOffscreen();

		List<Holder.Reference<Enchantment>> enchantments = server.registryAccess()
			.lookupOrThrow(Registries.ENCHANTMENT).listElements().toList();
		List<ItemStack> enchantables = BuiltInRegistries.ITEM.stream()
			.map(ItemStack::new)
			.filter(ItemStack::isEnchantable)
			.toList();
		assertTrue(enchantables.size() > 20 && enchantments.size() > 20, "registries loaded");

		int nonEmpty = 0;
		int total = 0;
		for (ItemStack item : enchantables) {
			for (Holder.Reference<Enchantment> enchantment : enchantments) {
				for (int level = 1; level <= enchantment.value().getMaxLevel(); level++) {
					ItemStack book = book(enchantment, level);
					total++;
					String expected = combine(normal, item, book);
					assertEquals(expected, combine(offscreen, item, book), () -> item + " + " + book);
					if (!normal.slots.get(normal.getResultSlot()).getItem().isEmpty()) {
						nonEmpty++;
					}
				}
			}
		}
		System.out.printf("anvil combinations=%d non-empty=%d items=%d enchantments=%d%n", total, nonEmpty, enchantables.size(), enchantments.size());
		assertTrue(nonEmpty > 100, "some combinations must produce results, got " + nonEmpty);
	}

	/** Built the way JEI's AnvilRecipeMaker builds its books. */
	private static ItemStack book(Holder<Enchantment> enchantment, int level) {
		ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
		ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(book));
		enchantments.set(enchantment, level);
		EnchantmentHelper.setEnchantments(book, enchantments.toImmutable());
		return book;
	}

	/** Mirrors JEI's AnvilHelper.setAnvilMenu, then reads what JEI reads: the result stack and the cost. */
	private static String combine(AnvilMenu menu, ItemStack left, ItemStack right) {
		menu.slots.get(0).set(left);
		menu.slots.get(1).set(right);
		ItemStack result = menu.slots.get(menu.getResultSlot()).getItem();
		return result.getItem() + "x" + result.getCount() + " " + result.getComponents() + " cost=" + menu.getCost();
	}
}
