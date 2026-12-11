package dev.jeituned;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class JeiTunedConfig {
	public static final ModConfigSpec SPEC;
	public static final ModConfigSpec.BooleanValue BACKGROUND_START;
	public static final ModConfigSpec.BooleanValue GRAM_INDEX;
	public static final ModConfigSpec.BooleanValue BREWING_INDEX;
	public static final ModConfigSpec.BooleanValue ANVIL_SKIP_SYNC;
	public static final ModConfigSpec.BooleanValue DEFER_TOOLTIP_INDEX;
	public static final ModConfigSpec.BooleanValue DEFER_PREFIX_INDEXES;
	public static final ModConfigSpec.BooleanValue SLOT_DISPLAY_CACHE;
	public static final ModConfigSpec.BooleanValue VERIFY_SLOT_DISPLAY_CACHE;
	public static final ModConfigSpec.BooleanValue RESTART_DURING_LOAD;
	public static final ModConfigSpec.IntValue OPEN_INVENTORY_AFTER_READY;
	public static final ModConfigSpec.BooleanValue LOADING_BANNER;
	public static final ModConfigSpec.BooleanValue SHARE_CREATIVE_TABS;
	public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> LOADER_THREAD_PLUGINS;

	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
		builder.push("startup");
		BACKGROUND_START = builder
			.comment("Load JEI's ingredients and recipes on a background thread so joining a world or server is not held.",
				"JEI appears a few seconds after you join. Falls back to JEI's normal start if the background load fails.")
			.define("backgroundLoad", true);
		LOADING_BANNER = builder
			.comment("While JEI loads in the background, show \"Loading JEI...\" and the current step on inventory screens.")
			.define("loadingBanner", true);
		SHARE_CREATIVE_TABS = builder
			.comment("Build the creative tabs once, for JEI and the creative inventory, so the first creative inventory does not freeze.")
			.define("shareCreativeTabs", true);
		LOADER_THREAD_PLUGINS = builder
			.comment("JEI plugins (by plugin id) whose recipe, catalyst and advanced registration runs on the background thread",
				"instead of the client thread. These calls can each freeze a frame for a second or more; list only plugins",
				"known to work off the client thread. Remove one if its recipes go missing or JEI fails to load.")
			.defineListAllowEmpty("loaderThreadPlugins", java.util.List.of(
				"create:jei_plugin",
				"irons_spellbooks:jei_plugin",
				"farmersdelight:jei_plugin",
				"tconstruct:jei_plugin",
				"silentgear:plugin/main",
				"twilightforest:jei_plugin",
				"jeresources:minecraft",
				"industrialforegoing:default",
				"extendedterminal:jei_plugin"
			), () -> "", value -> value instanceof String);
		builder.pop();
		builder.push("search");
		GRAM_INDEX = builder
			.comment("Replace JEI's Lucene ingredient search storage with an n-gram index. Restart required.")
			.define("gramIndex", true);
		DEFER_PREFIX_INDEXES = builder
			.comment("Build the @mod, #tag, %creative tab, ^colour and other prefixed search indexes over the frames",
				"after JEI starts instead of all at once. Searching before one is done finishes it on the spot.")
			.define("deferPrefixIndexes", true);
		builder.pop();
		builder.push("brewing");
		BREWING_INDEX = builder
			.comment("Look up duplicate potion recipes through a hash index while JEI builds brewing recipes.")
			.define("index", true);
		builder.pop();
		builder.push("anvil");
		ANVIL_SKIP_SYNC = builder
			.comment("Skip slot syncing on the fake anvil JEI uses to compute enchanting recipes; nobody observes it.")
			.define("skipFakeMenuSync", true);
		builder.pop();
		builder.push("tooltips");
		DEFER_TOOLTIP_INDEX = builder
			.comment("Build JEI's tooltip search index over the frames after joining a world instead of while joining.",
				"Searching before it is done finishes it on the spot, so results are the same.")
			.define("deferIndex", true);
		builder.pop();
		builder.push("recipes");
		SLOT_DISPLAY_CACHE = builder
			.comment("While JEI registers recipes, resolve each repeated vanilla slot display (tags, items) once.")
			.define("slotDisplayCache", true);
		builder.pop();
		builder.push("debug");
		VERIFY_SLOT_DISPLAY_CACHE = builder
			.comment("Resolve every cached slot display again and log any difference. Slow; for bug reports.")
			.define("verifySlotDisplayCache", false);
		RESTART_DURING_LOAD = builder
			.comment("Restart JEI once while it loads in the background, as a datapack reload would. For testing.")
			.define("restartDuringLoad", false);
		OPEN_INVENTORY_AFTER_READY = builder
			.comment("Open the inventory this many seconds after JEI is ready and log the frame times (0 = off). For testing.")
			.defineInRange("openInventoryAfterReadySeconds", 0, 0, 600);
		builder.pop();
		SPEC = builder.build();
	}

	private JeiTunedConfig() {
	}
}
