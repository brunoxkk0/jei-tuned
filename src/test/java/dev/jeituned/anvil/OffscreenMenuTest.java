package dev.jeituned.anvil;

import mezz.jei.library.plugins.vanilla.anvil.AnvilHelper;
import net.minecraft.core.NonNullList;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(EphemeralTestServerProvider.class)
class OffscreenMenuTest {
	/** A menu that, like an anvil, recomputes a result slot and a data slot whenever an input changes. */
	private static final class CombiningMenu extends AbstractContainerMenu {
		final SimpleContainer inputs = new SimpleContainer(2) {
			@Override
			public void setChanged() {
				super.setChanged();
				CombiningMenu.this.slotsChanged(this);
			}
		};
		final SimpleContainer output = new SimpleContainer(1);
		final DataSlot cost = DataSlot.standalone();

		CombiningMenu() {
			super(null, 0);
			addSlot(new Slot(inputs, 0, 0, 0));
			addSlot(new Slot(inputs, 1, 0, 0));
			addSlot(new Slot(output, 0, 0, 0));
			addDataSlot(cost);
		}

		@Override
		public void slotsChanged(net.minecraft.world.Container container) {
			super.slotsChanged(container);
			if (container == inputs) {
				ItemStack a = inputs.getItem(0);
				ItemStack b = inputs.getItem(1);
				output.setItem(0, a.isEmpty() || b.isEmpty() ? ItemStack.EMPTY : a.copyWithCount(a.getCount() + b.getCount()));
				cost.set(a.getCount() * 3 + b.getCount());
				broadcastChanges();
			}
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slotIndex) {
			return ItemStack.EMPTY;
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}

		List<String> visibleState() {
			List<String> state = new ArrayList<>();
			for (Slot slot : slots) {
				ItemStack stack = slot.getItem();
				state.add(stack.getItem() + "x" + stack.getCount());
			}
			state.add("cost=" + cost.get());
			return state;
		}
	}

	private static ItemStack[] stacks() {
		return new ItemStack[] {
			ItemStack.EMPTY, new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.ENCHANTED_BOOK),
			new ItemStack(Items.IRON_INGOT, 5), new ItemStack(Items.BOOK, 2)
		};
	}

	@Test
	void offscreenMenuShowsTheSameStateAsANormalOne(MinecraftServer server) {
		ItemStack[] stacks = stacks();
		CombiningMenu normal = new CombiningMenu();
		CombiningMenu offscreen = new CombiningMenu();
		((OffscreenMenu) (Object) offscreen).jeituned$markOffscreen();
		Random random = new Random(11);
		for (int step = 0; step < 2000; step++) {
			int slot = random.nextInt(2);
			ItemStack stack = stacks[random.nextInt(stacks.length)];
			normal.slots.get(slot).set(stack.copy());
			offscreen.slots.get(slot).set(stack.copy());
			assertEquals(normal.visibleState(), offscreen.visibleState(), "step " + step);
		}
	}

	@Test
	void broadcastIsSkippedOnlyWhileNobodyObserves(MinecraftServer server) {
		CombiningMenu menu = new CombiningMenu();
		((OffscreenMenu) (Object) menu).jeituned$markOffscreen();
		menu.cost.set(7);
		menu.broadcastChanges();
		// Skipped: the data slot's update flag was not consumed.
		assertTrue(menu.cost.checkAndClearUpdateFlag());

		List<ItemStack> seen = new ArrayList<>();
		menu.addSlotListener(new ContainerListener() {
			@Override
			public void slotChanged(AbstractContainerMenu container, int slotIndex, ItemStack itemStack) {
				seen.add(itemStack);
			}

			@Override
			public void dataChanged(AbstractContainerMenu container, int id, int value) {
			}
		});
		menu.slots.get(0).set(new ItemStack(Items.DIAMOND));
		assertFalse(seen.isEmpty(), "a listener must still receive slot changes");
	}

	@Test
	void anvilHandlersAreMerged() {
		assertHandlers(AbstractContainerMenu.class, "skipUnobservedBroadcast");
		assertHandlers(AnvilHelper.class, "markFakeAnvil");
	}

	private static void assertHandlers(Class<?> target, String... handlers) {
		List<String> names = Arrays.stream(target.getDeclaredMethods()).map(Method::getName).toList();
		for (String handler : handlers) {
			assertTrue(names.stream().anyMatch(n -> n.endsWith("jeituned$" + handler)), () -> handler + " missing from " + target);
		}
	}
}
