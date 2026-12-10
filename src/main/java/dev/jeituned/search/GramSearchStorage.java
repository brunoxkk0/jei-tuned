package dev.jeituned.search;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import mezz.jei.api.search.ISearchStorage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Literal, case-sensitive substring search over string keys, backed by an inverted n-gram index.
 * <p>
 * A value matches a token when at least one of its keys contains the token. Keys are deduplicated;
 * each key holds the ids of its values. Trigrams (and bigrams, for two-character tokens) map to the
 * ids of the keys that contain them, so a query only verifies keys that share its rarest n-gram.
 * <p>
 * Not thread-safe: JEI drives each storage from one thread at a time.
 */
public final class GramSearchStorage<T> implements ISearchStorage<T> {
	private static final int NO_ID = -1;

	private final List<String> keys = new ArrayList<>();
	private final Object2IntOpenHashMap<String> keyIds = new Object2IntOpenHashMap<>();
	private final List<IntArrayList> keyValues = new ArrayList<>();

	private final Long2ObjectOpenHashMap<IntArrayList> trigrams = new Long2ObjectOpenHashMap<>();
	private final Int2ObjectOpenHashMap<IntArrayList> bigrams = new Int2ObjectOpenHashMap<>();

	private final List<T> values = new ArrayList<>();
	private final Reference2IntOpenHashMap<T> valueIds = new Reference2IntOpenHashMap<>();
	private int deadValues;

	public GramSearchStorage() {
		keyIds.defaultReturnValue(NO_ID);
		valueIds.defaultReturnValue(NO_ID);
	}

	@Override
	public void put(String key, T value) {
		Objects.requireNonNull(key, "key");
		Objects.requireNonNull(value, "value");
		int valueId = valueIds.getInt(value);
		if (valueId == NO_ID) {
			valueId = values.size();
			values.add(value);
			valueIds.put(value, valueId);
		}
		int keyId = keyIds.getInt(key);
		if (keyId == NO_ID) {
			keyId = addKey(key);
		}
		IntArrayList owners = keyValues.get(keyId);
		if (owners.isEmpty() || owners.getInt(owners.size() - 1) != valueId) {
			owners.add(valueId);
		}
	}

	private int addKey(String key) {
		int keyId = keys.size();
		keys.add(key);
		keyIds.put(key, keyId);
		keyValues.add(new IntArrayList(1));

		for (int i = 0; i + 3 <= key.length(); i++) {
			appendPosting(trigrams.computeIfAbsent(trigram(key, i), g -> new IntArrayList(4)), keyId);
		}
		for (int i = 0; i + 2 <= key.length(); i++) {
			appendPosting(bigrams.computeIfAbsent(bigram(key, i), g -> new IntArrayList(4)), keyId);
		}
		return keyId;
	}

	/** Key ids arrive in increasing order, so a repeated n-gram within one key is always the last entry. */
	private static void appendPosting(IntArrayList postings, int keyId) {
		if (postings.isEmpty() || postings.getInt(postings.size() - 1) != keyId) {
			postings.add(keyId);
		}
	}

	@Override
	public void getSearchResults(String token, Consumer<Collection<T>> resultsConsumer) {
		if (token.isEmpty()) {
			return;
		}
		List<T> results = new ArrayList<>();
		int length = token.length();
		if (length == 1) {
			for (int keyId = 0; keyId < keys.size(); keyId++) {
				if (keys.get(keyId).indexOf(token.charAt(0)) >= 0) {
					collectValues(keyId, results);
				}
			}
		} else {
			IntArrayList candidates = length == 2 ? bigrams.get(bigram(token, 0)) : rarestTrigram(token);
			if (candidates == null) {
				return;
			}
			boolean exact = length == 2;
			for (int i = 0, size = candidates.size(); i < size; i++) {
				int keyId = candidates.getInt(i);
				if (exact || keys.get(keyId).contains(token)) {
					collectValues(keyId, results);
				}
			}
		}
		if (!results.isEmpty()) {
			resultsConsumer.accept(results);
		}
	}

	/** The posting list of the token's least common trigram, or {@code null} if some trigram is absent. */
	private IntArrayList rarestTrigram(String token) {
		IntArrayList rarest = null;
		for (int i = 0; i + 3 <= token.length(); i++) {
			IntArrayList postings = trigrams.get(trigram(token, i));
			if (postings == null) {
				return null;
			}
			if (rarest == null || postings.size() < rarest.size()) {
				rarest = postings;
			}
		}
		return rarest;
	}

	private void collectValues(int keyId, List<T> results) {
		IntArrayList owners = keyValues.get(keyId);
		for (int i = 0, size = owners.size(); i < size; i++) {
			T value = values.get(owners.getInt(i));
			if (value != null) {
				results.add(value);
			}
		}
	}

	@Override
	public void getAllElements(Consumer<Collection<T>> resultsConsumer) {
		resultsConsumer.accept(Collections.unmodifiableSet(valueIds.keySet()));
	}

	@Override
	public boolean supportsDeletion() {
		return true;
	}

	@Override
	public boolean removeAll(Collection<T> removed) {
		for (T value : removed) {
			int valueId = valueIds.removeInt(value);
			if (valueId != NO_ID) {
				values.set(valueId, null);
				deadValues++;
			}
		}
		if (deadValues > valueIds.size()) {
			compactValues();
		}
		return true;
	}

	/** Drops tombstoned value ids from every key; renumbers live values densely. */
	private void compactValues() {
		int[] remap = new int[values.size()];
		List<T> live = new ArrayList<>(valueIds.size());
		for (int id = 0; id < values.size(); id++) {
			T value = values.get(id);
			if (value == null) {
				remap[id] = NO_ID;
			} else {
				remap[id] = live.size();
				valueIds.put(value, live.size());
				live.add(value);
			}
		}
		values.clear();
		values.addAll(live);
		for (IntArrayList owners : keyValues) {
			int write = 0;
			for (int read = 0; read < owners.size(); read++) {
				int mapped = remap[owners.getInt(read)];
				if (mapped != NO_ID) {
					owners.set(write++, mapped);
				}
			}
			owners.size(write);
		}
		deadValues = 0;
	}

	/** Releases spare capacity once the initial bulk load is done. */
	public void trim() {
		trigrams.values().forEach(IntArrayList::trim);
		bigrams.values().forEach(IntArrayList::trim);
		keyValues.forEach(IntArrayList::trim);
		trigrams.trim();
		bigrams.trim();
	}

	@Override
	public String statistics() {
		long postings = 0;
		for (IntArrayList list : trigrams.values()) {
			postings += list.size();
		}
		for (IntArrayList list : bigrams.values()) {
			postings += list.size();
		}
		return "GramSearchStorage: values=" + valueIds.size() + ", keys=" + keys.size()
			+ ", trigrams=" + trigrams.size() + ", bigrams=" + bigrams.size() + ", postings=" + postings;
	}

	private static long trigram(CharSequence s, int i) {
		return ((long) s.charAt(i) << 32) | ((long) s.charAt(i + 1) << 16) | s.charAt(i + 2);
	}

	private static int bigram(CharSequence s, int i) {
		return (s.charAt(i) << 16) | s.charAt(i + 1);
	}
}
