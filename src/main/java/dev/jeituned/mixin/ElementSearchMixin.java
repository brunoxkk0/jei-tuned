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
 * JEI builds its tooltip search index ({@code $} prefix) while joining a world, generating every item's
 * tooltip up front. That index is replaced by one that fills in over the following frames and finishes
 * immediately whenever it is read.
 */
@Mixin(value = ElementSearch.class, remap = false)
public abstract class ElementSearchMixin {
	@Unique
	private static final char JEITUNED_TOOLTIP_PREFIX = '$';

	@Inject(method = "createSearchable", at = @At("HEAD"), cancellable = true)
	private static void jeituned$deferTooltipIndex(
		PrefixInfo<IListElementInfo<?>, IListElement<?>> prefixInfo,
		Collection<IListElementInfo<?>> infos,
		CallbackInfoReturnable<PrefixedSearchable<IListElementInfo<?>, IListElement<?>>> callback
	) {
		if (prefixInfo.getPrefix() != JEITUNED_TOOLTIP_PREFIX
			|| prefixInfo.getMode() == SearchMode.DISABLED
			|| !JeiTunedConfig.DEFER_TOOLTIP_INDEX.getAsBoolean()) {
			return;
		}
		ISearchStorage<IListElement<?>> storage = prefixInfo.createStorageBuilder().build();
		DeferredSearchStorage<IListElementInfo<?>, IListElement<?>> deferred =
			new DeferredSearchStorage<>(storage, prefixInfo, IListElementInfo::getElement, infos);
		TooltipIndexer.schedule(deferred);
		callback.setReturnValue(new PrefixedSearchable<>(deferred, prefixInfo));
	}
}
