package dev.jeituned.search;

import mezz.jei.api.search.ISearchStorage;
import mezz.jei.api.search.ISearchStorageBuilder;
import mezz.jei.api.search.ISearchStorageBuilderFactory;

/** Hands JEI a fresh {@link GramSearchStorage} for each of its search indexes. */
public final class GramSearchStorageFactory implements ISearchStorageBuilderFactory {
	@Override
	public <T> ISearchStorageBuilder<T> create() {
		GramSearchStorage<T> storage = new GramSearchStorage<>();
		return new ISearchStorageBuilder<>() {
			@Override
			public void put(String key, T value) {
				storage.put(key, value);
			}

			@Override
			public ISearchStorage<T> build() {
				storage.trim();
				return storage;
			}
		};
	}

	@Override
	public boolean supportsDeletion() {
		return true;
	}
}
