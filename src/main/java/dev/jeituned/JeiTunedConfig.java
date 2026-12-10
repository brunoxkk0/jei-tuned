package dev.jeituned;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class JeiTunedConfig {
	public static final ModConfigSpec SPEC;
	public static final ModConfigSpec.BooleanValue GRAM_INDEX;
	public static final ModConfigSpec.BooleanValue BREWING_INDEX;
	public static final ModConfigSpec.BooleanValue ANVIL_SKIP_SYNC;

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
		SPEC = builder.build();
	}

	private JeiTunedConfig() {
	}
}
