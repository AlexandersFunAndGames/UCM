package com.alexander.ucm;

import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.attack.Combos;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ComboTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmtest", path);
	}

	// every attack plays the animation with its own name
	private static Attacks load(String... namesAndAfter) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < namesAndAfter.length; i += 2) {
			files.put(id("attacks/" + namesAndAfter[i]), JsonParser.parseString("""
				{"input": "click"%s, "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:%s", "speed": 2}}"""
				.formatted(namesAndAfter[i + 1], namesAndAfter[i])));
		}
		return Attacks.load(files, null);
	}

	private static List<String> through(Attacks attacks, String animation) {
		return Combos.through(attacks.attacks().values(), attack -> true, id(animation)).stream()
			.map(combo -> String.join(" ", combo.stream().map(attack -> attack.id().getPath()).toList())).toList();
	}

	@Test
	void straightChain() {
		Attacks attacks = load("one", "", "two", ", \"after\": \"ucmtest:one\"", "three", ", \"after\": \"ucmtest:two\"", "alone", "");
		assertEquals(List.of("one two three"), through(attacks, "one"));
		assertEquals(List.of("one two three"), through(attacks, "two"));
		assertEquals(List.of(), through(attacks, "alone"));
	}

	@Test
	void branchGivesTwoLinesLongestFirst() {
		Attacks attacks = load("one", "", "stab", ", \"after\": \"ucmtest:one\"", "two", ", \"after\": \"ucmtest:one\"",
			"three", ", \"after\": \"ucmtest:two\"");
		assertEquals(List.of("one two three", "one stab"), through(attacks, "one"));
		assertEquals(List.of("one stab"), through(attacks, "stab"));
	}

	@Test
	void loopBackStops() {
		Attacks attacks = load("one", "", "two", ", \"after\": [\"ucmtest:one\", \"ucmtest:three\"]", "three", ", \"after\": \"ucmtest:two\"");
		assertEquals(List.of("one two three"), through(attacks, "three"));
	}

	@Test
	void skipsAttacksThatCantPlay() {
		Attacks attacks = load("one", "", "two", ", \"after\": \"ucmtest:one\"", "three", ", \"after\": \"ucmtest:two\"");
		List<List<Attack>> found = Combos.through(attacks.attacks().values(), attack -> !attack.id().equals(id("two")), id("one"));
		assertEquals(List.of(List.of(attacks.attack(id("one")), attacks.attack(id("three")))), found);
	}

	@Test
	void earliestEntryStartsTheNext() {
		Attacks attacks = load("one", "", "two", """
			, "after": [{"attack": "ucmtest:one", "window": "late"}, {"attack": "ucmtest:one", "window": "early"}]""");
		List<AnimationWindow> windows = List.of(new AnimationWindow("late", 0.6F, 1, 0, false), new AnimationWindow("early", 0.2F, 1, 0, false));
		assertEquals(2, Combos.ticks(attacks.attack(id("one")), attacks.attack(id("two")), windows, 1));
	}

	@Test
	void reloadedPathIsFoundByItsIds() {
		String[] files = {"one", ", \"can_start\": true", "two", ", \"after\": \"ucmtest:one\""};
		List<List<Attack>> before = Combos.through(load(files).attacks().values(), attack -> true, id("one"));
		List<List<Attack>> after = Combos.through(load(files).attacks().values(), attack -> true, id("one"));
		assertSame(after.getFirst(), Combos.same(after, before.getFirst()));
		assertEquals(List.of(), Combos.same(List.of(), before.getFirst()));
	}

	@Test
	void nextStartsAtTheWindowOrTheEnd() {
		Attacks attacks = load("one", "", "two", ", \"after\": {\"attack\": \"ucmtest:one\", \"window\": \"late\"}");
		Attack one = attacks.attack(id("one")), two = attacks.attack(id("two"));
		List<AnimationWindow> windows = List.of(new AnimationWindow("combo", 0.2F, 1, 0, false), new AnimationWindow("late", 0.6F, 1, 0, false));
		// twice the speed, so half the ticks
		assertEquals(6, Combos.ticks(one, two, windows, 1));
		assertEquals(10, Combos.ticks(one, two, List.of(), 1));
		assertEquals(10, Combos.ticks(one, null, windows, 1));
	}

	@Test
	void attacksThatAllFollowEachOtherStayFast() {
		List<String> files = new ArrayList<>(List.of("one", "", "two", ", \"after\": \"ucmtest:one\"", "start", "", "late", ", \"after\": \"ucmtest:web0\""));
		for (int i = 0; i < 14; i++) {
			List<String> after = new ArrayList<>(List.of("\"ucmtest:start\""));
			for (int j = 0; j < 14; j++) if (j != i) after.add("\"ucmtest:web" + j + "\"");
			files.addAll(List.of("web" + i, ", \"after\": " + after));
		}
		Attacks attacks = load(files.toArray(String[]::new));
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
			assertEquals(List.of("one two"), through(attacks, "one"));
			assertEquals(16, through(attacks, "web3").size());
			through(attacks, "late");
		});
	}
}
