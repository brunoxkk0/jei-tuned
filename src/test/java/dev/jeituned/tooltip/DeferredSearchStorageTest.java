package dev.jeituned.tooltip;

import dev.jeituned.search.GramSearchStorageFactory;
import mezz.jei.api.search.ISearchStorage;
import mezz.jei.api.search.ISearchStorageBuilder;
import mezz.jei.api.search.ISearchStorageBuilderFactory;
import mezz.jei.common.config.SearchMode;
import mezz.jei.common.search.LuceneSearchStorage;
import mezz.jei.common.search.PrefixInfo;
import mezz.jei.gui.search.ElementSearch;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeferredSearchStorageTest {
	record Value(int id) {
	}

	record Info(Value element, List<String> strings) {
	}

	private static final String ALPHABET = "abcdeéfg hij";

	private static List<Info> infos(Random random, int count) {
		List<Info> infos = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			List<String> strings = new ArrayList<>();
			int lines = random.nextInt(5);
			for (int l = 0; l < lines; l++) {
				strings.add(word(random, random.nextInt(14)));
			}
			infos.add(new Info(new Value(i), strings));
		}
		return infos;
	}

	private static String word(Random random, int length) {
		StringBuilder sb = new StringBuilder(length);
		for (int i = 0; i < length; i++) {
			sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
		}
		return sb.toString();
	}

	private static PrefixInfo<Info, Value> prefix() {
		return new PrefixInfo<>("tooltips", '$', Component.literal("tooltips"), false,
			() -> SearchMode.ENABLED, Info::strings, new GramSearchStorageFactory());
	}

	/** What JEI's ElementSearch.createSearchable builds. */
	private static ISearchStorage<Value> eager(ISearchStorageBuilder<Value> builder, Collection<Info> infos) {
		for (Info info : infos) {
			for (String string : info.strings()) {
				String trimmed = string.trim();
				if (!trimmed.isEmpty()) {
					builder.put(trimmed, info.element());
				}
			}
		}
		return builder.build();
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

	private static void check(Supplier<ISearchStorageBuilder<Value>> builders) {
		Random random = new Random(7);
		List<Info> infos = infos(random, 3000);
		ISearchStorage<Value> expected = eager(builders.get(), infos);

		DeferredSearchStorage<Info, Value> deferred =
			new DeferredSearchStorage<>(builders.get().build(), prefix(), Info::element, infos);
		// A few slices that index one entry each, as if a couple of frames went by.
		for (int i = 0; i < 40; i++) {
			assertFalse(deferred.indexUntil(System.nanoTime() - 1));
		}
		assertFalse(deferred.isDone());

		List<String> tokens = new ArrayList<>();
		for (int i = 0; i < 300; i++) {
			tokens.add(word(random, 1 + random.nextInt(4)).trim());
		}
		// Searching a partial index answers from what is indexed so far: never a wrong result, never forced.
		for (String token : tokens) {
			if (!token.isEmpty()) {
				Set<Value> partial = search(deferred, token);
				assertTrue(search(expected, token).containsAll(partial), () -> "token '" + token + "'");
			}
		}
		assertFalse(deferred.isDone(), "searching must not force the whole index");

		assertTrue(deferred.indexUntil(Long.MAX_VALUE));
		for (String token : tokens) {
			if (!token.isEmpty()) {
				assertEquals(search(expected, token), search(deferred, token), () -> "token '" + token + "'");
			}
		}
		assertEquals(all(expected), all(deferred));
	}

	@Test
	void deferredGramIndexMatchesEagerBuild() {
		check(() -> new GramSearchStorageFactory().create());
	}

	@Test
	void deferredLuceneIndexMatchesEagerBuild() {
		check(() -> new ISearchStorageBuilder<>() {
			private final LuceneSearchStorage<Value> storage = new LuceneSearchStorage<>();

			@Override
			public void put(String key, Value value) {
				storage.put(key, value);
			}

			@Override
			public ISearchStorage<Value> build() {
				return storage;
			}
		});
	}

	@Test
	void removalAndInsertionOnAPartialIndexMatchEagerBuild() {
		Random random = new Random(3);
		List<Info> infos = infos(random, 2000);
		ISearchStorageBuilderFactory factory = new GramSearchStorageFactory();
		ISearchStorage<Value> expected = eager(factory.create(), infos);
		DeferredSearchStorage<Info, Value> deferred =
			new DeferredSearchStorage<>(factory.<Value>create().build(), prefix(), Info::element, infos);
		deferred.indexUntil(System.nanoTime() - 1);

		// Like JEI's updateExistingIndexes: remove changed values, then put their new strings back.
		List<Value> removed = infos.subList(100, 900).stream().map(Info::element).toList();
		assertEquals(expected.removeAll(removed), deferred.removeAll(removed));
		for (Info info : infos.subList(500, 600)) {
			expected.put("re " + info.strings(), info.element());
			deferred.put("re " + info.strings(), info.element());
		}
		Value extra = new Value(-1);
		expected.put("hij abc", extra);
		deferred.put("hij abc", extra);
		assertFalse(deferred.isDone(), "writes must not force the whole index");
		assertEquals(all(expected), all(deferred));
		for (String token : List.of("a", "ab", "abc", "hij", "é", "f g", "re", "re [")) {
			assertEquals(search(expected, token), search(deferred, token), token);
		}
		assertEquals(all(expected), all(deferred));
	}

	@Test
	void tooltipMixinIsMerged() {
		List<String> names = Arrays.stream(ElementSearch.class.getDeclaredMethods()).map(Method::getName).toList();
		assertTrue(names.stream().anyMatch(n -> n.endsWith("jeituned$deferTooltipIndex")), names::toString);
	}
}
