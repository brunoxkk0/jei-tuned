package dev.jeituned.status;

import dev.jeituned.JeiTunedConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.Locale;

/**
 * Whether JEI is loading in the background, and which step it is on, so inventory screens can say so
 * instead of showing an inventory without JEI. LOADING starts when the background load starts, READY
 * when JEI's runtime is set, IDLE when JEI stops.
 */
public final class LoadingStatus {
	public enum State { IDLE, LOADING, READY }

	private static final int BACKGROUND = 0xE0202020;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int PHASE_TEXT = 0xFFB0B0B0;

	private static volatile State state = State.IDLE;
	private static volatile String phase = "";
	private static volatile long startNanos;

	private LoadingStatus() {
	}

	public static void loading() {
		startNanos = System.nanoTime();
		phase = "";
		state = State.LOADING;
	}

	public static void ready() {
		state = State.READY;
		InventoryProbe.jeiReady();
	}

	public static void idle() {
		state = State.IDLE;
	}

	public static State state() {
		return state;
	}

	/** JEI's step title, such as "Registering recipes"; any thread. */
	public static void phase(String title) {
		if (state == State.LOADING) {
			phase = title;
		}
	}

	public static void render(ScreenEvent.Render.Post event) {
		if (state != State.LOADING || !(event.getScreen() instanceof AbstractContainerScreen<?>)
			|| !JeiTunedConfig.LOADING_BANNER.getAsBoolean()) {
			return;
		}
		GuiGraphics graphics = event.getGuiGraphics();
		Font font = Minecraft.getInstance().font;
		int centerX = graphics.guiWidth() / 2;
		long seconds = (System.nanoTime() - startNanos) / 1_000_000_000L;
		Component phaseLine = phaseLine();

		graphics.pose().pushPose();
		// Above the screen and its items.
		graphics.pose().translate(0, 0, 400);
		// vanillapass draws its own "Loading JEI" banner at the top; then only the step line is added below it.
		boolean ownBanner = !ModList.get().isLoaded("vanillapass");
		int y = ownBanner ? 3 : 19;
		Component title = Component.translatable("jeituned.loading", seconds);
		int width = Math.max(ownBanner ? font.width(title) : 0, phaseLine == null ? 0 : font.width(phaseLine)) + 12;
		int lines = (ownBanner ? 1 : 0) + (phaseLine == null ? 0 : 1);
		if (lines == 0) {
			graphics.pose().popPose();
			return;
		}
		graphics.fill(centerX - width / 2, y, centerX + width / 2, y + 4 + lines * 10, BACKGROUND);
		int textY = y + 3;
		if (ownBanner) {
			graphics.drawCenteredString(font, title, centerX, textY, TEXT);
			textY += 10;
		}
		if (phaseLine != null) {
			graphics.drawCenteredString(font, phaseLine, centerX, textY, PHASE_TEXT);
		}
		graphics.pose().popPose();
	}

	private static Component phaseLine() {
		String title = phase;
		if (title.isEmpty()) {
			return null;
		}
		String key = "jeituned.phase." + title.toLowerCase(Locale.ROOT).replace(' ', '_');
		return Component.translatable("jeituned.loading.phase", Component.translatableWithFallback(key, title));
	}
}
