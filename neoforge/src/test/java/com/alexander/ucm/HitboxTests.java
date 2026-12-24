package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HitboxTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("test:moves/layered");

	private static final String SPHERE = "{\"shape\": \"sphere\", \"range\": 3";
	private static final String BLADE = "{\"shape\": \"blade\"";

	private static String move(String hit) {
		return "{\"phases\": [{\"name\": \"a\", \"duration\": 4, \"animation\": \"test:cut\", \"hit\": " + hit + "}]}";
	}

	private static List<Move.Hit> hits(String hit) {
		Move move = MoveParser.parse(FILE, JsonParser.parseString(move(hit)));
		assertNotNull(move);
		return move.phases().getFirst().hits();
	}

	private static String error(String hit) {
		List<LoadError> errors = new ArrayList<>();
		assertNull(MoveParser.parse(FILE, JsonParser.parseString(move(hit)), errors));
		assertEquals(1, errors.size(), errors.toString());
		return errors.getFirst().path();
	}

	@Test
	void singleHitStillLoads() {
		List<Move.Hit> hits = hits(SPHERE + ", \"damage\": 2}");
		assertEquals(1, hits.size());
		Move.Hit hit = hits.getFirst();
		assertEquals(2, hit.damage());
		assertEquals(0, hit.after());
		assertEquals(1, hit.before());
		assertEquals(0, hit.from());
		assertEquals(1, hit.to());
		assertNull(hit.sound());
		assertNull(hit.particle());
	}

	@Test
	void listKeepsItsOrder() {
		List<Move.Hit> hits = hits("[{\"shape\": \"box\", \"size\": [1, 2, 3], \"damage\": 2}, " + SPHERE + ", \"damage\": 0.5}]");
		assertEquals(2, hits.size());
		assertEquals(Move.Shape.BOX, hits.getFirst().area().shape());
		assertEquals(2, hits.getFirst().damage());
		assertEquals(Move.Shape.SPHERE, hits.get(1).area().shape());
		assertEquals(0.5F, hits.get(1).damage());
	}

	@Test
	void timingAndFeedbackParse() {
		Move.Hit hit = hits(SPHERE + ", \"after\": 0.25, \"before\": 0.75, \"sound\": \"minecraft:entity.player.attack.crit\", \"particle\": \"minecraft:crit\"}").getFirst();
		assertEquals(0.25F, hit.after());
		assertEquals(0.75F, hit.before());
		assertNotNull(hit.sound());
		assertEquals(ResourceLocation.withDefaultNamespace("crit"), hit.particle());
		assertFalse(hit.active(0, 0.2F));
		assertTrue(hit.active(0.1F, 0.3F));
		assertFalse(hit.active(0.8F, 1));
	}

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

	@Test
	void badHitsSayWhere() {
		assertEquals("phases[0].hit", error("2"));
		assertEquals("phases[0].hit", error("[]"));
		assertEquals("phases[0].hit[1]", error("[" + SPHERE + "}, 2]"));
		assertEquals("phases[0].hit[1].damage", error("[" + SPHERE + "}, " + SPHERE + ", \"damage\": -1}]"));
		assertEquals("phases[0].hit[0].before", error("[" + SPHERE + ", \"after\": 0.8, \"before\": 0.2}]"));
		assertEquals("phases[0].hit.after", error(SPHERE + ", \"after\": 1.5}"));
		assertEquals("phases[0].hit[0].to", error("[" + BLADE + ", \"from\": 0.5, \"to\": 0.5}]"));
		assertEquals("phases[0].hit.particle", error(SPHERE + ", \"particle\": 3}"));
	}

	@Test
	void spotsAreGone() {
		assertEquals("phases[0].hit.spots", error(SPHERE + ", \"spots\": [{\"damage\": 2}]}"));
		assertEquals("phases[0].hit[0].spots", error("[" + SPHERE + ", \"spots\": []}]"));
	}

	@Test
	void bladesNeedAnAnimationInTheList() {
		List<LoadError> errors = new ArrayList<>();
		String json = "{\"phases\": [{\"name\": \"a\", \"duration\": 4, \"hit\": [" + SPHERE + "}, " + BLADE + "}]}]}";
		assertNull(MoveParser.parse(FILE, JsonParser.parseString(json), errors));
		assertEquals("phases[0].hit[1].shape", errors.getFirst().path());
	}

	@Test
	void oldNamesSayTheNewOne() {
		List<LoadError> errors = new ArrayList<>();
		MoveParser.parse(FILE, JsonParser.parseString(move(SPHERE + ", \"start\": 0.5, \"keys\": {}}")), errors);
		assertEquals(List.of("unknown key 'start', it's 'after' now", "unknown key 'keys', it's 'keyframes' now"), errors.stream().map(LoadError::message).toList());
	}
}
