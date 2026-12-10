package dev.jeituned;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class JeiTunedConfig {
	public static final ModConfigSpec SPEC;
	public static final ModConfigSpec.BooleanValue GRAM_INDEX;
	public static final ModConfigSpec.BooleanValue BREWING_INDEX;
	public static final ModConfigSpec.BooleanValue ANVIL_SKIP_SYNC;
	public static final ModConfigSpec.BooleanValue DEFER_TOOLTIP_INDEX;
	public static final ModConfigSpec.BooleanValue SLOT_DISPLAY_CACHE;
	public static final ModConfigSpec.BooleanValue UID_CACHE;
	public static final ModConfigSpec.BooleanValue VERIFY_CACHES;

	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
		builder.push("search");
		GRAM_INDEX = builder
			.comment("Replace JEI's Lucene ingredient search storage with an n-gram index. Restart required.")
			.define("gramIndex", true);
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
		UID_CACHE = builder
			.comment("While JEI registers recipes, compute each shared item's UID once.")
			.define("uidCache", true);
		builder.pop();
		builder.push("debug");
		VERIFY_CACHES = builder
			.comment("Recompute every hit of the recipe registration caches and log any difference. Slow; for bug reports.")
			.define("verifyCaches", false);
		builder.pop();
		SPEC = builder.build();
	}

	private JeiTunedConfig() {
	}
}
