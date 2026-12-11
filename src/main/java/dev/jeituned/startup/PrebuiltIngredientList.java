package dev.jeituned.startup;

import mezz.jei.api.helpers.IColorHelper;
import mezz.jei.api.helpers.IModIdHelper;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.search.ISearchStorageBuilderFactory;
import mezz.jei.common.Internal;
import mezz.jei.common.config.IIngredientFilterConfig;
import mezz.jei.gui.ingredients.IListElementInfo;
import mezz.jei.gui.ingredients.IngredientListElementFactory;
import mezz.jei.gui.search.ElementPrefixParser;
import mezz.jei.gui.search.ElementSearch;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;

/**
 * JEI's ingredient list (each ingredient's name, mod name and sort data) and its search index, made on
 * the loader thread instead of in the frame that publishes JEI. Vanilla builds the creative search trees
 * off the client thread from the same item names. The JEI GUI start takes the list for the ingredient
 * manager it was made for, and the ingredient filter then takes the search made from that same list;
 * either makes its own otherwise.
 */
public final class PrebuiltIngredientList {
	private static @Nullable IIngredientManager manager;
	private static @Nullable List<IListElementInfo<?>> list;
	private static @Nullable Search search;
	/** The search for the list the GUI start just took, until its ingredient filter takes it. */
	private static @Nullable Search claimed;

	/** A search made for one list with one filter config. */
	public record Search(List<IListElementInfo<?>> infos, IIngredientFilterConfig config, ElementPrefixParser parser, ElementSearch search) {
	}

	private PrebuiltIngredientList() {
	}

	public static void build(IIngredientManager ingredientManager, IModIdHelper modIdHelper, IColorHelper colorHelper,
		ISearchStorageBuilderFactory storageFactory) {
		IIngredientFilterConfig config = Internal.getClientConfigs().getIngredientFilterConfig();
		List<IListElementInfo<?>> built = IngredientListElementFactory.createBaseList(ingredientManager, config, modIdHelper);
		ElementPrefixParser parser = new ElementPrefixParser(ingredientManager, config, colorHelper, storageFactory);
		ElementSearch elementSearch = new ElementSearch(parser, built, ingredientManager);
		synchronized (PrebuiltIngredientList.class) {
			manager = ingredientManager;
			list = built;
			search = new Search(built, config, parser, elementSearch);
		}
	}

	/** The list made for {@code ingredientManager}, once; null when there is none. */
	public static synchronized @Nullable List<IListElementInfo<?>> take(IIngredientManager ingredientManager) {
		List<IListElementInfo<?>> taken = manager == ingredientManager ? list : null;
		Search made = taken != null ? search : null;
		clear();
		claimed = made;
		return taken;
	}

	/** The search made for exactly {@code infos} and {@code config}, once; null when there is none. */
	public static synchronized @Nullable Search takeSearch(Collection<IListElementInfo<?>> infos, IIngredientFilterConfig config) {
		Search made = claimed;
		claimed = null;
		return made != null && made.infos() == infos && made.config() == config ? made : null;
	}

	public static synchronized void clear() {
		manager = null;
		list = null;
		search = null;
		claimed = null;
	}
}
