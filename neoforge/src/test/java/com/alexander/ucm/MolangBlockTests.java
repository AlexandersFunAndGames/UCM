package com.alexander.ucm;

import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.anim.molang.MolangBlocks;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.node.Nodes;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MolangBlockTests {
	private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("ucmtest", "molang/field");

	private static Molang compile(String source) {
		return Molang.compile(source, new Where(ID, "value"));
	}

	private static void assertBlocks(Slot slot) {
		switch (slot) {
			case Block block -> block.inputs().values().forEach(MolangBlockTests::assertBlocks);
			case Slot.ListOf list -> list.items().forEach(MolangBlockTests::assertBlocks);
			case Slot.Literal literal -> {
			}
			default -> throw new AssertionError("not a block: " + slot.encode());
		}
	}

	@Test
	void blocksReadBackToTheSameTree() {
		List<String> more = List.of("return t.a;", "1; 2", "t.a = 1; t.a == 2; return v.b ?? 3", "t.a = 5;", "-30", "-0 + -true", "2 - -3 * -(-4)", "v.größe * 2", "v.a = q.ucmtest.speed + q.combo",
			"math.pi + math.sin(1) + math.atan2(1, 2) + math.lerp(1, 2, 3) + math.lerprotate(1, 2, 3) + math.clamp(1, 2, 3)",
			"math.die_roll(1, 2, 3) + math.die_roll_integer(1, 2, 3) + math.random(1, 2) + math.random_integer(1, 2)");
		for (String source : Stream.of(MolangTests.FORMULAS, MolangTests.AS_WRITTEN, more).flatMap(List::stream).toList()) {
			Molang written = compile(source);
			ScriptFile file = ScriptFile.decode(ID, MolangBlocks.write(written));
			file.roots().values().forEach(MolangBlockTests::assertBlocks);

			List<LoadError> errors = new ArrayList<>();
			String text = MolangBlocks.read(ID, file.encode().getAsJsonObject(), query -> true, errors);
			assertEquals(List.of(), errors, source);
			Molang read = compile(text);
			assertEquals(written.statements(), read.statements(), text);
			for (int i = 0; i < written.statements().size(); i++) assertEquals(written.returns(i), read.returns(i), text);
		}
	}

	@Test
	void formulaAndScriptBlocksStayApart() {
		ResourceLocation formula = Constants.id("molang.add"), script = Constants.id("add");
		assertFalse(Nodes.formulas().keySet().stream().anyMatch(ScriptRegistries.NODE_TYPES::containsKey));
		assertTrue(Block.palette(ScriptFile.Kind.FORMULA).get("math").contains(formula));
		assertTrue(Block.palette(ScriptFile.Kind.EVENT).values().stream().noneMatch(ids -> ids.stream().anyMatch(Nodes.formulas()::containsKey)));
		assertTrue(Block.palette(ScriptFile.Kind.FORMULA).values().stream().allMatch(ids -> Nodes.formulas().keySet().containsAll(ids)));

		String slot = "{\"value\": {\"type\": \"|\"}}";
		List<String> inFormula = names(ID, slot);
		assertTrue(inFormula.contains("molang.add") && !inFormula.contains("add"), inFormula.toString());
		List<String> inScript = names(ResourceLocation.fromNamespaceAndPath("ucmtest", "queries/a"), slot);
		assertTrue(inScript.contains("add") && inScript.stream().noneMatch(name -> name.startsWith("molang.")), inScript.toString());

		assertTrue(ScriptFile.decode(ID, new JsonObject()).takes("value", Block.create(formula)));
		assertFalse(ScriptFile.decode(ID, new JsonObject()).takes("value", Block.create(script)));
		ScriptFile query = ScriptFile.decode(ResourceLocation.fromNamespaceAndPath("ucmtest", "queries/a"), new JsonObject());
		assertFalse(query.takes("value", Block.create(formula)));
	}

	private static List<String> names(ResourceLocation id, String text) {
		return new Schema(id, IdSource.COMMON).complete(CompletionTests.at(text)).stream().map(completion -> completion.name()).toList();
	}

	@Test
	void mistakesPointAtTheBlock() {
		assertError("value.a", "{\"value\": {\"type\": \"molang.add\", \"b\": 1}}");
		assertError("value", "{}");
		assertError("statements[1].value", "{\"statements\": [{\"type\": \"molang.run\", \"value\": 1}, {\"type\": \"molang.return\"}]}");
		assertError("statements[0]", "{\"statements\": [{\"type\": \"molang.pi\"}]}");
		assertError("value.value.query", "{\"value\": {\"type\": \"molang.not\", \"value\": {\"type\": \"molang.query\", \"query\": \"nope\"}}}");
	}

	private static void assertError(String path, String json) {
		List<LoadError> errors = new ArrayList<>();
		assertNull(MolangBlocks.read(ID, JsonParser.parseString(json).getAsJsonObject(), query -> false, errors), json);
		assertEquals(List.of(path), errors.stream().map(LoadError::path).toList(), json);
		assertNotNull(errors.getFirst().message());
	}

	@Test
	void numbersTypedIntoSlotsKeepTheirValue() {
		String subtract = "{\"type\": \"molang.subtract\", \"a\": 5, \"b\": -1}";
		String times = "{\"type\": \"molang.multiply\", \"a\": 2, \"b\": -1}";
		String negated = "{\"type\": \"molang.negate\", \"value\": -3}";
		assertValue(6, subtract);
		assertValue(-2, times);
		assertValue(3, negated);
		assertValue(1e-30F, "1E-30");
		assertValue(3e30F, "3E+30");
		assertEquals("-1" + "0".repeat(39), text(ScriptFile.decode(ID, JsonParser.parseString("{\"value\": -1E+39}").getAsJsonObject())));
		assertEquals("{\"value\":-30}", MolangBlocks.write(compile("-30")).toString());
	}

	private static void assertValue(float expected, String slot) {
		List<LoadError> errors = new ArrayList<>();
		String text = MolangBlocks.read(ID, JsonParser.parseString("{\"value\": " + slot + "}").getAsJsonObject(), query -> true, errors);
		assertEquals(List.of(), errors, slot);
		assertEquals(expected, compile(text).eval(null), text);
	}

	@Test
	void aLoneReturnGoesToOneValueAndBack() {
		ScriptFile file = ScriptFile.decode(ID, MolangBlocks.write(compile("1 + 2")));
		Slot value = file.roots().get("value");
		Block line = Block.create(Constants.id("molang.return"));
		line.inputs().put("value", value);
		file.swapRoot("value", "statements", new Slot.ListOf(new ArrayList<>(List.of(line))));
		assertEquals("1 + 2", text(file));
		file.swapRoot("statements", "value", line.inputs().get("value"));
		assertEquals("1 + 2", text(file));
		file.undo();
		assertTrue(file.roots().containsKey("statements") && !file.roots().containsKey("value"));
	}

	private static String text(ScriptFile file) {
		return MolangBlocks.read(ID, file.encode().getAsJsonObject(), query -> true, new ArrayList<>());
	}

	@Test
	void everyPickerQueryIsBuiltIn() {
		assertTrue(MolangBlocks.queries().stream().allMatch(Molang::isBuiltIn));
	}
}
