package dev.jeituned.brewing;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Loads JEI's class under FML so Mixin transforms it, then checks every handler was merged in. */
class BrewingMixinAppliedTest {
	@Test
	void handlersAreMergedIntoJeiClass() throws Exception {
		Class<?> target = Class.forName("mezz.jei.library.util.BrewingRecipeMakerCommon");
		List<String> handlers = Arrays.stream(target.getDeclaredMethods())
			.map(Method::getName)
			.filter(name -> name.contains("jeituned$"))
			.sorted()
			.toList();
		for (String handler : List.of("findExisting", "trackAdd", "trackRemove", "releaseIndex")) {
			assertTrue(
				handlers.stream().anyMatch(name -> name.endsWith("jeituned$" + handler)),
				() -> handler + " missing from " + handlers
			);
		}
	}
}
