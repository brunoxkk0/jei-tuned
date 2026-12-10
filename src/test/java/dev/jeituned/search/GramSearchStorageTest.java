package dev.jeituned.search;

import mezz.jei.api.search.ISearchStorage;
import mezz.jei.common.search.LuceneSearchStorage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GramSearchStorageTest {
	private static final String ALPHABET = "abcdeéfgh ijk:_-ãç日本0123";

	/** Distinct identity per value, like JEI's list elements. */
	private record Value(int id) {
		@Override
		public boolean equals(Object o) {
			return this == o;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(this);
		}
	}

	private static Set<Value> search(ISearchStorage<Value> storage, String token) {
		Set<Value> results = Collections.newSetFromMap(new IdentityHashMap<>());
		storage.getSearchResults(token, results::addAll);
		return results;
	}

	private static Set<Value> all(ISearchStorage<Value> storage) {
		Set<Value> results = Collections.newSetFromMap(new IdentityHashMap<>());
		storage.getAllElements(results::addAll);
		return results;
	}

	private static String randomString(Random random, int min, int max) {
		int length = min + random.nextInt(max - min + 1);
		StringBuilder sb = new StringBuilder(length);
		for (int i = 0; i < length; i++) {
			sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
		}
		return sb.toString();
	}

	private static List<String> tokens(Random random, List<String> keys) {
		List<String> tokens = new ArrayList<>();
		for (int i = 0; i < 400; i++) {
			String key = keys.get(random.nextInt(keys.size()));
			int start = random.nextInt(key.length());
			int end = Math.min(key.length(), start + 1 + random.nextInt(6));
			tokens.add(key.substring(start, end));
			tokens.add(randomString(random, 1, 5));
		}
		tokens.add("zzzz");
		tokens.add("日本");
		return tokens;
	}

	@Test
	void matchesJeiLuceneStorageThroughPutsRemovalsAndReinsertion() {
		Random random = new Random(42);
		GramSearchStorageFactory factory = new GramSearchStorageFactory();
		var builder = factory.<Value>create();
		LuceneSearchStorage<Value> lucene = new LuceneSearchStorage<>();

		List<Value> values = new ArrayList<>();
		List<String> keys = new ArrayList<>();
		for (int i = 0; i < 3000; i++) {
			Value value = new Value(i);
			values.add(value);
			int keyCount = 1 + random.nextInt(3);
			for (int k = 0; k < keyCount; k++) {
				// Reuse keys often so several values share one key, as JEI's mod-name index does.
				String key = !keys.isEmpty() && random.nextInt(4) == 0
					? keys.get(random.nextInt(keys.size()))
					: randomString(random, 1, 24);
				keys.add(key);
				builder.put(key, value);
				lucene.put(key, value);
			}
		}
		ISearchStorage<Value> gram = builder.build();
		assertSameResults(random, keys, gram, lucene);

		// Runtime additions after build().
		for (int i = 0; i < 200; i++) {
			Value value = new Value(10_000 + i);
			values.add(value);
			String key = randomString(random, 2, 12);
			keys.add(key);
			gram.put(key, value);
			lucene.put(key, value);
		}
		assertSameResults(random, keys, gram, lucene);

		// Remove more than half so compaction runs, then reinsert some removed values.
		List<Value> removed = new ArrayList<>(values.subList(0, 1800));
		assertTrue(gram.removeAll(removed));
		assertTrue(lucene.removeAll(removed));
		assertSameResults(random, keys, gram, lucene);
		for (Value value : removed.subList(0, 100)) {
			String key = randomString(random, 3, 10);
			keys.add(key);
			gram.put(key, value);
			lucene.put(key, value);
		}
		assertSameResults(random, keys, gram, lucene);
	}

	private static void assertSameResults(Random random, List<String> keys, ISearchStorage<Value> gram, ISearchStorage<Value> lucene) {
		assertEquals(all(lucene), all(gram), "getAllElements");
		for (String token : tokens(random, keys)) {
			assertEquals(search(lucene, token), search(gram, token), () -> "token '" + token + "'");
		}
	}

	@Test
	void isCaseSensitiveLiteralSubstring() {
		GramSearchStorage<Value> storage = new GramSearchStorage<>();
		Value iron = new Value(1);
		Value star = new Value(2);
		storage.put("iron ingot", iron);
		storage.put("a*b?c", star);
		assertEquals(Set.of(iron), search(storage, "ron i"));
		assertEquals(Set.of(), search(storage, "Iron"));
		assertEquals(Set.of(star), search(storage, "*b?"));
		assertEquals(Set.of(), search(storage, ""));
	}

	@Test
	void printsSpeedComparison() {
		Random random = new Random(7);
		GramSearchStorage<Value> gram = new GramSearchStorage<>();
		LuceneSearchStorage<Value> lucene = new LuceneSearchStorage<>();
		List<String> keys = new ArrayList<>();
		for (int i = 0; i < 60_000; i++) {
			Value value = new Value(i);
			String key = randomString(random, 8, 40);
			keys.add(key);
			gram.put(key, value);
			lucene.put(key, value);
		}
		List<String> tokens = new ArrayList<>();
		for (String token : tokens(random, keys)) {
			if (token.length() >= 3) {
				tokens.add(token);
			}
		}
		// Warm up both, including Lucene's first index flush.
		for (String token : tokens) {
			search(gram, token);
			search(lucene, token);
		}
		long gramNanos = time(gram, tokens);
		long luceneNanos = time(lucene, tokens);
		System.out.printf("tokens=%d  gram=%.2f ms  lucene=%.2f ms  speedup=%.1fx%n",
			tokens.size(), gramNanos / 1e6, luceneNanos / 1e6, (double) luceneNanos / gramNanos);
		System.out.println(gram.statistics());
	}

	private static long time(ISearchStorage<Value> storage, List<String> tokens) {
		long start = System.nanoTime();
		for (int round = 0; round < 5; round++) {
			for (String token : tokens) {
				search(storage, token);
			}
		}
		return System.nanoTime() - start;
	}
}
