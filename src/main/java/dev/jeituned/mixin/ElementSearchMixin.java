package dev.jeituned.mixin;

import dev.jeituned.JeiTunedConfig;
import dev.jeituned.tooltip.DeferredSearchStorage;
import dev.jeituned.tooltip.TooltipIndexer;
import mezz.jei.api.search.ISearchStorage;
import mezz.jei.common.config.SearchMode;
import mezz.jei.common.search.PrefixInfo;
import mezz.jei.common.search.PrefixedSearchable;
import mezz.jei.gui.ingredients.IListElement;
import mezz.jei.gui.ingredients.IListElementInfo;
import mezz.jei.gui.search.ElementSearch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;

/**
 * JEI builds every prefixed search index ({@code $} tooltips, {@code @} mods, {@code #} tags, {@code %}
 * creative tabs, {@code ^} colours...) while joining a world. Each is replaced by one that fills in over
 * the following frames and finishes immediately whenever it is read. Plain name search is built as usual.
 */
@Mixin(value = ElementSearch.class, remap = false)
public abstract class ElementSearchMixin {
	@Unique
	private static final char JEITUNED_TOOLTIP_PREFIX = '$';
	/** Plain name search stays immediate: it is what most searches use. */
	@Unique
	private static final char JEITUNED_NO_PREFIX = '\0';

	@Inject(method = "createSearchable", at = @At("HEAD"), cancellable = true)
	private static void jeituned$deferTooltipIndex(
		PrefixInfo<IListElementInfo<?>, IListElement<?>> prefixInfo,
		Collection<IListElementInfo<?>> infos,
		CallbackInfoReturnable<PrefixedSearchable<IListElementInfo<?>, IListElement<?>>> callback
	) {
		char prefix = prefixInfo.getPrefix();
		if (prefix == JEITUNED_NO_PREFIX || prefixInfo.getMode() == SearchMode.DISABLED) {
			return;
		}
		boolean defer = prefix == JEITUNED_TOOLTIP_PREFIX
			? JeiTunedConfig.DEFER_TOOLTIP_INDEX.getAsBoolean()
			: JeiTunedConfig.DEFER_PREFIX_INDEXES.getAsBoolean();
		if (!defer) {
			return;
		}
		ISearchStorage<IListElement<?>> storage = prefixInfo.createStorageBuilder().build();
		DeferredSearchStorage<IListElementInfo<?>, IListElement<?>> deferred =
			new DeferredSearchStorage<>(storage, prefixInfo, IListElementInfo::getElement, infos);
		TooltipIndexer.schedule(deferred);
		callback.setReturnValue(new PrefixedSearchable<>(deferred, prefixInfo));
	}
}
