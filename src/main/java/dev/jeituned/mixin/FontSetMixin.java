package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.jeituned.startup.BackgroundStart;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Baking a glyph uploads it to the font texture, which only the render thread may do. When JEI
 * loads in the background and its loader thread needs a baked glyph, get it on the render thread.
 */
@Mixin(FontSet.class)
public abstract class FontSetMixin {
	@WrapMethod(method = "getGlyph")
	private BakedGlyph jeituned$bakeOnRenderThread(int codePoint, Operation<BakedGlyph> original) {
		if (!BackgroundStart.isLoaderThread()) {
			return original.call(codePoint);
		}
		return BackgroundStart.onClientThread(() -> original.call(codePoint));
	}
}
