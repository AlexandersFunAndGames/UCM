package com.alexander.ucm;

import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.anim.molang.SentQuery;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.CompileException;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MolangTests {
	private static final Where WHERE = new Where(ResourceLocation.fromNamespaceAndPath("ucmtest", "animations/m"), "animations.x.rotation[0]");

	static final List<String> FORMULAS = List.of("(1 + 2) * 3 - 4 / 5", "1 - (2 - 3)", "8 / (2 * 2)", "8 / 2 * 2", "(1 < 2) == (3 >= 2) && 1 != 0 || 0",
		"1 ? 0 ? 5 : 6 : 7", "0 ? 1 : 0 ? 2 : 3", "(0 ? 1 : 2) ? 3 : 4", "1 ? (0 ? 2) : 3", "1 ? (0 ? 2 : (0 ? 4)) : 3", "1 ? 0 ? 2", "1 ? 5",
		"t.a ?? t.b ?? 3", "(t.a ?? 2) + 1", "(1 ?? 2) ?? 3", "1 ?? q.anim_time", "-(1 + 2)", "- -2", "2 - -3", "!(1 && 0)", "!!q.anim_time",
		"math.pi() * 2", "Math.Abs(-4)", "math.max(1, Query.Delta_Time)", "math.clamp(q.anim_time, 0, 1 ? 2 : 3)", "TRUE && !false",
		".5 + 1.50 + 100.0 + 0.00001 + 10000000000", "1000000000000000000000000000000000000000",
		"temp.a = 2; variable.b = t.a ?? 1; return v.b * t.a;", "return 3;", "t.a = 1; t.a + 1", "t.a + 1;", "t.a = 5");
	static final List<String> AS_WRITTEN = List.of("1 + 2 * 3", "(1 + 2) * 3", "1 - 2 - 3", "1 - (2 - 3)", "1 ? (0 ? 2) : 3", "1 ? 0 ? 5 : 6 : 7", "(1 ?? 2) + 3",
		"-(q.anim_time + 1) * -2", "true && !false", "math.lerp(0.5, 100, 0.00001) + math.pi", "v.a ?? v.b ?? 2", "t.a = 1; return t.a * 2", "t.a + 1;");

	private static float eval(String source) {
		MolangContext context = new MolangContext();
		context.animTime = 0.5f;
		return Molang.compile(source, WHERE).eval(context);
	}

	private static void assertEval(float expected, String source) {
		assertEquals(expected, eval(source), 1e-4, source);
	}

	private static CompileException error(String source) {
		return assertThrows(CompileException.class, () -> Molang.compile(source, WHERE), source);
	}

	@Test
	void arithmeticAndPrecedence() {
		assertEval(7, "1 + 2 * 3");
		assertEval(9, "(1 + 2) * 3");
		assertEval(3, "10 - 4 - 3");
		assertEval(2, "8 / 2 / 2");
		assertEval(2, "-3 + 5");
		assertEval(2, "- -2");
		assertEval(0.5f, ".5");
		assertEval(0, "1 / 0");
	}

	@Test
	void upperCaseWorksInTurkish() {
		Locale before = Locale.getDefault();
		Locale.setDefault(Locale.forLanguageTag("tr"));
		try {
			assertEval(2, "MATH.MIN(2, 3)");
		} finally {
			Locale.setDefault(before);
		}
	}

	@Test
	void valuesOfThePlayComeFirst() {
		MolangContext context = new MolangContext();
		Molang molang = Molang.compile("v.reach = 3; return v.reach * 10 + (variable.reach ?? 7)", WHERE);
		context.values = Map.of("reach", 5F, "other", 1F);
		assertEquals(55, molang.eval(context));
		context.values = Map.of("other", 1F);
		assertEquals(33, molang.eval(context), "the entity's own");
	}

	@Test
	void sentNumbersMoveAndFlagsJump() {
		SentQuery number = new SentQuery(2, false, 10), flag = new SentQuery(0, true, 10);
		assertEquals(2, number.at(10, 0.5F));
		number.set(4, 10);
		flag.set(1, 10);
		assertEquals(2, number.at(10, 0.5F), "waits for the next tick");
		assertEquals(3, number.at(11, 0.5F));
		assertEquals(1, flag.at(11, 0.1F));
		number.set(8, 11);
		assertEquals(3, number.at(11, 0.5F), "no jump when the next one comes in");
		assertEquals(6, number.at(12, 0.5F));
		assertEquals(8, number.at(13, 0.5F));
		number.set(20, 40);
		assertEquals(20, number.at(40, 0), "a later play starts at its own value");
	}

	@Test
	void testValuesStandInForTheirQuery() {
		MolangContext context = new MolangContext();
		context.tests = Map.of("health", 5F);
		context.animTime = 2;
		assertEquals(5, Molang.compile("q.health", WHERE).eval(context));
		assertEquals(5, Molang.compile("query.health", WHERE).eval(context));
		assertEquals(2, Molang.compile("q.anim_time + q.max_health", WHERE).eval(context), "not tested, so read as before");
	}

	@Test
	void logicAndComparisons() {
		assertEval(1, "!0");
		assertEval(0, "!5");
		assertEval(1, "2 < 3");
		assertEval(0, "3 <= 2");
		assertEval(1, "3 >= 3");
		assertEval(0, "2 > 3");
		assertEval(1, "2 == 2");
		assertEval(0, "2 != 2");
		assertEval(0, "1 && 0");
		assertEval(1, "1 || 0");
		assertEval(0, "0 || 0");
		assertEval(1, "true && !false");
		assertEval(1, "1 + 2 > 2 && 4 / 2 == 2");
	}

	@Test
	void ternariesAndCoalesce() {
		assertEval(5, "1 ? 5 : 6");
		assertEval(6, "0 ? 5 : 6");
		assertEval(5, "1 ? 5");
		assertEval(0, "0 ? 5");
		assertEval(3, "0 ? 1 : 0 ? 2 : 3");
		assertEval(6, "1 ? 0 ? 5 : 6 : 7");
		assertEval(4, "t.a ?? 4");
		assertEval(2, "t.a = 2; return t.a ?? 4;");
		assertEval(3, "t.a ?? t.b ?? 3");
		assertEval(0, "t.a");
	}

	@Test
	void namesAreCaseInsensitiveWithAliases() {
		assertEval(1, "MATH.SIN(90)");
		assertEval(0.5f, "Query.Anim_Time");
		assertEval(0.5f, "q.anim_time");
		assertEval(6, "temp.a = 2; return t.a * 3");
		assertEval(8, "v.q = 4; return variable.q * 2");
		assertEval(0, "t.a = 1; return v.a;");
	}

	@Test
	void complexExpressions() {
		assertEval(6, "t.a = 2; return t.a * 3;");
		assertEval(0, "t.a = 1; t.a + 1");
		assertEval(5, "t.a = 5");
		assertEval(3, "return 3;");
		assertEval(4, "t.a = 1; return 4; return 9;");
	}

	@Test
	void mathFunctions() {
		assertEval(1, "math.sin(90)");
		assertEval(0.5f, "math.sin(30)");
		assertEval(0.5f, "math.cos(60)");
		assertEval(45, "math.atan(1)");
		assertEval(45, "math.atan2(1, 1)");
		assertEval(90, "math.asin(1)");
		assertEval(90, "math.acos(0)");
		assertEval(3, "math.clamp(5, 0, 3)");
		assertEval(0, "math.clamp(-1, 0, 3)");
		assertEval(12.5f, "math.lerp(10, 20, 0.25)");
		assertEval(0, "math.lerprotate(10, 350, 0.5)");
		assertEval(1, "math.mod(7, 3)");
		assertEval(0, "math.mod(5, 0)");
		assertEval(1024, "math.pow(2, 10)");
		assertEval(2, "math.min(2, 3)");
		assertEval(3, "math.max(2, 3)");
		assertEval(4, "math.abs(-4)");
		assertEval(1, "math.floor(1.7)");
		assertEval(-2, "math.floor(-1.2)");
		assertEval(2, "math.ceil(1.2)");
		assertEval(1, "math.round(1.4)");
		assertEval(2, "math.round(1.6)");
		assertEval(-1, "math.trunc(-1.7)");
		assertEval(1, "math.trunc(1.7)");
		assertEval(3, "math.sqrt(9)");
		assertEval(1, "math.exp(0)");
		assertEval(0, "math.ln(1)");
		assertEval(3.14159f, "math.pi");
		assertEval(0.5f, "math.hermite_blend(0.5)");
		assertEval(0.15625f, "math.hermite_blend(0.25)");
		assertEval(-170, "math.min_angle(190)");
		assertEval(170, "math.min_angle(-190)");
		assertEval(5, "math.random(5, 5)");
		assertEval(3, "math.random_integer(3, 3)");
		assertEval(6, "math.die_roll(3, 2, 2)");
		assertEval(8, "math.die_roll_integer(2, 4, 4)");
	}

	@Test
	void randomStaysInRange() {
		for (int i = 0; i < 200; i++) {
			float value = eval("math.random(0, 1)");
			assertTrue(value >= 0 && value < 1, "random " + value);
			float roll = eval("math.random_integer(1, 6)");
			assertTrue(roll >= 1 && roll <= 6 && roll == Math.floor(roll), "random_integer " + roll);
		}
	}

	@Test
	void textParsesBackToTheSameTree() {
		for (String source : FORMULAS) {
			Molang written = Molang.compile(source, WHERE);
			Molang read = Molang.compile(written.text(), WHERE);
			assertEquals(written.statements(), read.statements(), written.text());
			assertEquals(written.text(), read.text(), source);
			assertEquals(written.eval(new MolangContext()), read.eval(new MolangContext()), source);
		}
	}

	@Test
	void textKeepsAFormulaAsWritten() {
		for (String source : AS_WRITTEN) {
			assertEquals(source, Molang.compile(source, WHERE).text());
		}
	}

	@Test
	void queriesAreNamed() {
		assertEquals(Set.of("health", "is_on_ground"), Molang.compile("math.abs(q.health) + query.is_on_ground + q.health", WHERE).queries());
	}

	@Test
	void badExpressionsNameTheTextAndPlace() {
		CompileException syntax = error("1 +");
		assertEquals(WHERE, syntax.where());
		assertTrue(syntax.getMessage().contains("\"1 +\"") && syntax.getMessage().contains("character 4"), syntax.getMessage());
		assertTrue(error("math.nope(1)").getMessage().contains("unknown function 'math.nope'"));
		CompileException unknown = assertThrows(CompileException.class, () -> Molang.compile("1 + q.nope", WHERE).check(Set.of(), false));
		assertEquals(WHERE, unknown.where());
		assertTrue(unknown.getMessage().contains("unknown query 'q.nope'") && unknown.getMessage().contains("character 5"), unknown.getMessage());
		assertTrue(error("math.sin()").getMessage().contains("math.sin takes 1 argument, got 0"));
		assertTrue(error("math.sin(1, 2)").getMessage().contains("got 2"));
		assertTrue(error("math.clamp(1, 2)").getMessage().contains("takes 3"));
		assertTrue(error("(1 + 2").getMessage().contains("missing )"));
		assertTrue(error("foo + 1").getMessage().contains("unknown name 'foo'"));
		assertTrue(error("1 2").getMessage().contains("expected ; or the end"));
		assertTrue(error("").getMessage().contains("empty expression"));
		assertTrue(error("q.anim_time = 1").getMessage().contains("can't assign to 'q.anim_time'"));
	}
}
