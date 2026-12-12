package dev.jeituned.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.jeituned.startup.PrebuiltIngredientList;
import mezz.jei.api.helpers.IColorHelper;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.search.ISearchStorageBuilderFactory;
import mezz.jei.common.config.IIngredientFilterConfig;
import mezz.jei.gui.ingredients.IListElementInfo;
import mezz.jei.gui.ingredients.IngredientFilter;
import mezz.jei.gui.search.ElementPrefixParser;
import mezz.jei.gui.search.ElementSearch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.List;

/**
 * Uses the search index made on the loader thread ({@link PrebuiltIngredientList}) for the list it was
 * made from: building the plain name index is most of the filter's cost in the frame that publishes JEI.
 */
@Mixin(value = IngredientFilter.class, remap = false)
public abstract class IngredientFilterMixin {
	@Shadow
	public abstract void invalidateCache();

	@Shadow
	private void notifyListenersOfChange() {
	}

	/** Held by this filter so the indexer's weak reference lives exactly as long as the filter. */
	@Unique
	private final Runnable jeituned$refresh = this::jeituned$searchAgain;

	/** A deferred index finished: searches made before then may have missed results, so search again. */
	@Unique
	private void jeituned$searchAgain() {
		invalidateCache();
		notifyListenersOfChange();
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void jeituned$refreshWhenIndexed(CallbackInfo callback) {
		dev.jeituned.tooltip.TooltipIndexer.setFilterRefresh(jeituned$refresh);
	}
	@WrapOperation(
		method = "<init>",
		at = @At(value = "NEW", target = "mezz/jei/gui/search/ElementPrefixParser")
	)
	private ElementPrefixParser jeituned$prebuiltParser(
		IIngredientManager ingredientManager,
		IIngredientFilterConfig config,
		IColorHelper colorHelper,
		ISearchStorageBuilderFactory storageFactory,
		Operation<ElementPrefixParser> original,
		@Local(argsOnly = true) List<IListElementInfo<?>> infos,
		@Share("search") LocalRef<PrebuiltIngredientList.Search> prebuilt
	) {
		PrebuiltIngredientList.Search search = PrebuiltIngredientList.takeSearch(infos, config);
		prebuilt.set(search);
		return search != null ? search.parser() : original.call(ingredientManager, config, colorHelper, storageFactory);
	}

	@WrapOperation(
		method = "<init>",
		at = @At(value = "NEW", target = "mezz/jei/gui/search/ElementSearch")
	)
	private ElementSearch jeituned$prebuiltSearch(
		ElementPrefixParser parser,
		Collection<IListElementInfo<?>> infos,
		IIngredientManager ingredientManager,
		Operation<ElementSearch> original,
		@Share("search") LocalRef<PrebuiltIngredientList.Search> prebuilt
	) {
		PrebuiltIngredientList.Search search = prebuilt.get();
		return search != null && search.parser() == parser ? search.search() : original.call(parser, infos, ingredientManager);
	}
}
