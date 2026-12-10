package dev.jeituned.mixin;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.stream.Stream;

@Mixin(CreativeModeTabs.class)
public interface CreativeModeTabsAccessor {
	@Accessor("CACHED_PARAMETERS")
	static CreativeModeTab.@Nullable ItemDisplayParameters jeituned$cachedParameters() {
		throw new AssertionError();
	}

	@Accessor("CACHED_PARAMETERS")
	static void jeituned$setCachedParameters(CreativeModeTab.ItemDisplayParameters parameters) {
		throw new AssertionError();
	}

	@Invoker("streamAllTabs")
	static Stream<CreativeModeTab> jeituned$streamAllTabs() {
		throw new AssertionError();
	}
}
