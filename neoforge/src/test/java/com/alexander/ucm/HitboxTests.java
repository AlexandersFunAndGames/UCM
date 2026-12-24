package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HitboxTests {

	private static final ResourceLocation ANIMATIONS = ResourceLocation.parse("test:animations/layered");

	static HitboxRow row(String json, List<LoadError> errors) {
		JsonElement file = JsonParser.parseString("{\"animations\": {\"animation.cut\": {\"animation_length\": 1, \"bones\": {}}}}");
		Animation animation = Scripts.load(Map.of(ANIMATIONS, file), Side.SERVER, null).animation(ResourceLocation.parse("test:cut"));
		return HitboxRow.parse(animation, JsonParser.parseString(json), 0, new Where(ANIMATIONS, "hit"), new Parser(ANIMATIONS, errors), errors);
	}

	private static HitboxRow parsedRow(String json) {
		List<LoadError> errors = new ArrayList<>();
		HitboxRow row = row(json, errors);
		assertEquals(List.of(), errors);
		return row;
	}

	private static String rowError(String json) {
		List<LoadError> errors = new ArrayList<>();
		assertNull(row(json, errors));
		assertEquals(1, errors.size(), errors.toString());
		return errors.getFirst().path();
	}

	@Test
	void bladesTakeAPartOfTheReach() {
		String blade = "{\"from\": 0, \"to\": 1, \"shape\": \"blade\"";
		Move.Hit tip = parsedRow(blade + ", \"part\": [0.75, 1]}").hit(), rest = parsedRow(blade + ", \"part\": [0, 0.75]}").hit();
		assertEquals(0.75F, tip.from());
		assertEquals(1, tip.to());
		assertEquals(0, rest.from());
		assertEquals(0.75F, rest.to());
		String sphere = "{\"from\": 0, \"to\": 1, \"shape\": \"sphere\", \"range\": 3";
		assertEquals("hit.part", rowError(sphere + ", \"part\": [0.5, 1]}"));
		assertEquals("hit.part", rowError(sphere + ", \"part\": [0, 0.5]}"));
	}

	@Test
	void thrownHitsParse() {
		String thrown = "{\"from\": 0.5, \"shape\": \"thrown\", \"range\": 12";
		assertEquals(new Move.Thrown(1.2F, 0.8F, 0, true, false, 40, 0), parsedRow(thrown + "}").hit().thrown());
		HitboxRow row = parsedRow(thrown + ", \"speed\": 2, \"width\": 1.5, \"pierce\": 3, \"returns\": false, \"spin\": -20, \"tilt\": 90}");
		assertEquals(12, row.hit().area().range());
		assertEquals(0.5F, row.from());
		assertEquals(new Move.Thrown(2, 1.5F, 3, false, false, -20, 90), row.hit().thrown());
		String sphere = "{\"from\": 0, \"to\": 1, \"shape\": \"sphere\", \"range\": 3";
		assertNull(parsedRow(sphere + "}").hit().thrown());
		assertEquals("hit.to", rowError(thrown + ", \"to\": 1}"));
		assertEquals("hit.speed", rowError(thrown + ", \"speed\": 9}"));
		assertEquals("hit.spin", rowError(sphere + ", \"spin\": 20}"));
	}
}
