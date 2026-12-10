package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.jeituned.startup.BackgroundStart;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Baking a glyph uploads it to the font texture, which only the render thread may do. When JEI
 * loads in the background and a plugin measures text with a glyph not yet baked, bake it there.
 */
@Mixin(targets = "net.minecraft.client.gui.font.FontSet$DelayedBake")
public abstract class FontSetDelayedBakeMixin {
	@Shadow private @Nullable BakedGlyph baked;

	@WrapMethod(method = "get")
	private BakedGlyph jeituned$bakeOnRenderThread(Operation<BakedGlyph> original) {
		if (baked != null) {
			return baked;
		}
		return BackgroundStart.onClientThread(original::call);
	}
}
