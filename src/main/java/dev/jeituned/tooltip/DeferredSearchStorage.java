package dev.jeituned.tooltip;

import dev.jeituned.search.GramSearchStorage;
import mezz.jei.api.search.ISearchStorage;
import mezz.jei.common.search.LuceneSearchStorage;
import mezz.jei.common.search.PrefixInfo;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A search storage whose strings are computed later, a slice at a time, instead of all at once.
 * <p>
 * Searches answer from what is indexed so far, and the ingredient filter searches again once the index is
 * done ({@link TooltipIndexer}); other reads first compute whatever is still pending, so they see exactly the
 * storage an eager build would have produced. Writes do not need that: results are
 * sets, so a value put now or a pending entry indexed later end up the same, and a removed value is simply
 * dropped from the pending entries too.
 */
public final class DeferredSearchStorage<T, I> implements ISearchStorage<I> {
	private final ISearchStorage<I> delegate;
	private final PrefixInfo<T, I> prefixInfo;
	private final Function<T, I> elementOf;
	private final ArrayDeque<T> pending;
	private final int total;
	private long workNanos;

	public DeferredSearchStorage(ISearchStorage<I> delegate, PrefixInfo<T, I> prefixInfo, Function<T, I> elementOf, Collection<T> infos) {
		this.delegate = delegate;
		this.prefixInfo = prefixInfo;
		this.elementOf = elementOf;
		this.pending = new ArrayDeque<>(infos);
		this.total = infos.size();
	}

	/** Indexes pending entries until {@code deadlineNanos} ({@link System#nanoTime()}) passes. Returns true when done. */
	public synchronized boolean indexUntil(long deadlineNanos) {
		return index(deadlineNanos, false);
	}

	private boolean index(long deadlineNanos, boolean all) {
		long start = System.nanoTime();
		try {
			while (!pending.isEmpty()) {
				indexNext();
				if (!all && System.nanoTime() - deadlineNanos >= 0) {
					break;
				}
			}
		} finally {
			workNanos += System.nanoTime() - start;
		}
		boolean done = pending.isEmpty();
		if (done) {
			finish();
		}
		return done;
	}

	public synchronized boolean isDone() {
		return pending.isEmpty();
	}

	public char prefix() {
		return prefixInfo.getPrefix();
	}

	public int total() {
		return total;
	}

	public synchronized long workNanos() {
		return workNanos;
	}

	private void indexAll() {
		if (!pending.isEmpty()) {
			index(0, true);
		}
	}

	private void indexNext() {
		T info = pending.poll();
		I element = elementOf.apply(info);
		for (String string : prefixInfo.getStrings(info)) {
			// Same rule as JEI's ElementSearch.putIfNotBlank.
			String trimmed = string.trim();
			if (!trimmed.isEmpty()) {
				delegate.put(trimmed, element);
			}
		}
	}

	private void finish() {
		if (delegate instanceof GramSearchStorage<?> gram) {
			gram.trim();
		}
	}

	@Override
	public synchronized void put(String key, I value) {
		delegate.put(key, value);
	}

	@Override
	public synchronized void getSearchResults(String token, Consumer<Collection<I>> resultsConsumer) {
		// Searches answer from what is indexed so far: finishing a tooltip index on the spot froze slow
		// machines for half a minute. The ingredient filter is refreshed when the index is done.
		delegate.getSearchResults(token, resultsConsumer);
	}

	@Override
	public synchronized void getAllElements(Consumer<Collection<I>> resultsConsumer) {
		indexAll();
		delegate.getAllElements(resultsConsumer);
	}

	@Override
	public synchronized boolean supportsDeletion() {
		return delegate.supportsDeletion();
	}

	@Override
	public synchronized boolean removeAll(Collection<I> values) {
		if (!(delegate instanceof GramSearchStorage<?> || delegate instanceof LuceneSearchStorage<?>)) {
			// Unknown storages may answer differently depending on what they hold.
			indexAll();
			return delegate.removeAll(values);
		}
		Set<I> removed = Collections.newSetFromMap(new IdentityHashMap<>());
		removed.addAll(values);
		pending.removeIf(info -> removed.contains(elementOf.apply(info)));
		return delegate.removeAll(values);
	}

	@Override
	public synchronized String statistics() {
		indexAll();
		return delegate.statistics();
	}
}
