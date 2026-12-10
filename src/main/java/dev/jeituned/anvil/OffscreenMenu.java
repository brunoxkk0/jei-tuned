package dev.jeituned.anvil;

/**
 * Implemented on every container menu by {@code AbstractContainerMenuMixin}.
 * A menu marked offscreen is one nobody looks at, such as the fake anvil JEI uses to compute
 * enchanting results; it skips {@code broadcastChanges()} while it has no listener and no synchronizer.
 */
public interface OffscreenMenu {
	void jeituned$markOffscreen();
}
