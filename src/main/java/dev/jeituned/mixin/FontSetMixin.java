package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.jeituned.startup.BackgroundStart;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Baking a glyph uploads it to the font texture, which only the render thread may do. When JEI
 * loads in the background and its loader thread needs a glyph that is not baked yet, get it on the
 * render thread. A glyph already baked is read from the cache here: waiting a frame for each one
 * made text-heavy plugin work on the loader thread many times slower.
 */
@Mixin(FontSet.class)
public abstract class FontSetMixin {
	@Shadow
	@Final
	private CodepointMap<BakedGlyph> glyphs;

	@WrapMethod(method = "getGlyph")
	private BakedGlyph jeituned$bakeOnRenderThread(int codePoint, Operation<BakedGlyph> original) {
		if (!BackgroundStart.isLoaderThread()) {
			return original.call(codePoint);
		}
		BakedGlyph baked = glyphs.get(codePoint);
		if (baked != null) {
			return baked;
		}
		return BackgroundStart.onClientThread(() -> original.call(codePoint));
	}
}
