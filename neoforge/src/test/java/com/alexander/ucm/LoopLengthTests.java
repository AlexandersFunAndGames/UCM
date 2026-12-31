package com.alexander.ucm;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.LoopLength;
import com.alexander.ucm.editor.anim.LoopLength.Problem;
import com.alexander.ucm.editor.anim.Rows;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class LoopLengthTests {
	private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("ucmtest", "animations/m");

	private static LoopLength.Fit fit(String... formulas) {
		return LoopLength.of(FILE, Arrays.stream(formulas).map(text -> new LoopLength.Formula("body", Kind.ROTATION, text)).toList(), 0);
	}

	private static LoopLength.Fit fit(Kind kind, float keyed, String formula) {
		return LoopLength.of(FILE, List.of(new LoopLength.Formula("body", kind, formula)), keyed);
	}

	private static void assertLength(float expected, String... formulas) {
		assertFit(expected, fit(formulas), String.join(", ", formulas));
	}

	private static void assertFit(float expected, LoopLength.Fit fit, String formulas) {
		assertNull(fit.problem(), formulas);
		assertEquals(expected, fit.seconds(), 1e-4, formulas);
	}

	private static Executable length(float expected, String formula) {
		return () -> assertLength(expected, formula);
	}

	@Test
	void findsWhereFormulasRepeat() {
		assertLength(2, "math.sin(q.anim_time * 180)");
		assertLength(6, "math.sin(q.anim_time * 180)", "math.cos(q.anim_time * 120)");
		assertLength(6, "10 * math.sin(q.anim_time * 180) + 5 * math.cos(q.anim_time * 120)");
		assertLength(1, "math.abs(math.sin(q.anim_time * 180))");
		assertLength(1.5F, "math.mod(q.anim_time, 1.5) * 20");
		assertLength(2, "math.sin(q.anim_time * 180 + 37) - 4");
		assertLength(1, "math.max(0, math.sin(q.anim_time * 360 - 180))");
		assertLength(1.029F, "math.sin(q.anim_time * 350)");
		assertLength(60, "math.sin(q.anim_time * 6)");
		// the constant one doesn't count
		assertLength(2, "math.sin(q.anim_time * 180)", "math.pi * 2");
	}

	@Test
	void refusesWhatDoesNotRepeat() {
		assertEquals(Problem.TOGETHER, fit("math.sin(q.anim_time * 100)", "math.sin(q.anim_time * 141.42)").problem());
		assertEquals(Problem.NEVER, fit("math.sin(q.anim_time * 100) + math.sin(q.anim_time * 141.42)").problem());
		assertEquals(Problem.NEVER, fit("math.min(q.anim_time, 5)").problem());
		assertEquals(Problem.CONSTANT, fit("2 * 3").problem());

		LoopLength.Fit moved = fit("math.sin(q.anim_time * 180)", "math.sin(q.modified_distance_moved * 40)");
		assertEquals(Problem.READS, moved.problem());
		assertEquals("q.modified_distance_moved", moved.read());
		assertEquals("v.speed", fit("q.anim_time * v.speed").read());
		assertEquals("q.life_time", fit("math.sin(q.life_time * 180)").read());
		assertEquals("math.random", fit("math.random(0, q.anim_time)").read());
	}

	@Test
	void findsWhereJumpingFormulasRepeat() {
		assertAll(
			length(1, "math.sin(q.anim_time*360) > 0 ? 5 : 0"),
			length(2, "math.sin(q.anim_time*180) >= 0 ? 5 : -5"),
			length(1.3333F, "math.floor(math.mod(q.anim_time*3,4))"),
			length(0.3F, "math.floor(math.mod(q.anim_time*10,3))"),
			length(2, "math.round(math.sin(q.anim_time*180))*5"),
			length(2, "math.sin(q.anim_time*180+30) > 0.5 ? 5 : -5"),
			() -> assertFit(10.2857F, fit(Kind.ROTATION, 10, "math.floor(math.mod(q.anim_time*7,4))"), "a key at 10 s"),
			length(1, "math.abs(math.sin(q.anim_time*180))"),
			length(1, "q.anim_time*360"),
			() -> assertEquals(Problem.NEVER, fit(Kind.POSITION, 0, "q.anim_time*360").problem()),
			() -> assertTimeout(Duration.ofMillis(200),
				() -> assertEquals(Problem.NEVER, fit("q.anim_time > 7 && q.anim_time < 7.3 ? 10 : 0").problem())),
			() -> assertEquals("v.a", fit("v.a = v.a + 1; return math.sin(q.anim_time*180) + v.a").read()),
			() -> assertLength(2, "v.a = q.anim_time*180; t.b = v.a + 30; return math.sin(t.b)"));
	}

	@Test
	void coversRows() {
		Clip clip = new Clip(FILE, "a", JsonParser.parseString("""
			{"bones": {"body": {"rotation": {"0.0": ["math.sin(q.anim_time * 180)", 0, 0]}}}}""").getAsJsonObject());
		Rows rows = new Rows(FILE, "a", JsonParser.parseString("""
			{"hitboxes": [{"from": 2.2, "to": 2.5, "shape": "arc"}]}""").getAsJsonObject(), 3);
		assertEquals(4, clip.loopLength(rows.rows()).seconds(), 1e-4);
	}

	@Test
	void coversKeyframes() {
		Clip clip = new Clip(FILE, "a", JsonParser.parseString("""
			{"bones": {"body": {"rotation": {"0.0": ["math.sin(q.anim_time * 180)", 0, 0]}},
				"head": {"position": {"0.0": [0, 0, 0], "3.0": [0, 1, 0]}}}}""").getAsJsonObject());
		assertEquals(4, clip.loopLength(List.of()).seconds(), 1e-4);
	}
}
