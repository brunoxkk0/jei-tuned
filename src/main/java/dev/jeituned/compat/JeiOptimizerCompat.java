package dev.jeituned.compat;

import dev.jeituned.JeiTunedConfig;
import net.neoforged.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * JEIOptimizer's filter modes other than OFF build every search index itself while JEI starts, on the
 * client thread, which bypasses JEI Tuned's deferred indexes (8.5 s held in a ~290 mod pack). Its other
 * features do not overlap. Say so once, so the pack can set its {@code filter.mode} to OFF.
 */
public final class JeiOptimizerCompat {
	private static final Logger LOGGER = LogManager.getLogger("JEI Tuned");
	private static boolean checked;

	private JeiOptimizerCompat() {
	}

	public static void warnIfFilterOverridesDeferral() {
		if (checked || !ModList.get().isLoaded("jeioptimizer")) {
			return;
		}
		checked = true;
		if (!JeiTunedConfig.DEFER_PREFIX_INDEXES.getAsBoolean() && !JeiTunedConfig.DEFER_TOOLTIP_INDEX.getAsBoolean()) {
			return;
		}
		try {
			Object mode = Class.forName("com.piglinmine.jeioptimizer.Config").getField("MODE").get(null);
			if (mode != null && !"OFF".equals(mode.toString())) {
				LOGGER.warn("JEIOptimizer filter.mode = {} builds every JEI search index while JEI starts, on the client thread, "
					+ "so JEI Tuned's deferred indexes are not used. Set filter.mode = \"OFF\" in config/jeioptimizer-client.toml "
					+ "to build them over frames instead.", mode);
			}
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			LOGGER.debug("Could not read JEIOptimizer's filter mode", e);
		}
	}
}
