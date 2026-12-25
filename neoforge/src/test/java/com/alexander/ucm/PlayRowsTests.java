package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCamera;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayRowsTests {
	private static final ResourceLocation SLAM = ResourceLocation.parse("ucmtest:slam");
	private static final ResourceLocation FILE = ResourceLocation.parse("ucmtest:animations/slam");
	private static final ResourceLocation ATTACK = ResourceLocation.parse("ucmtest:attacks/slam"), NEXT = ResourceLocation.parse("ucmtest:attacks/next");

	private static Scripts load(String rows) {
		JsonElement animation = JsonParser.parseString("""
			{"animations": {"animation.slam": {"animation_length": 1, "bones": {}}}, "ucm": {"animation.slam": {"values": {"reach": 4, "wide": true, "label": "far"}, %s}}}""".formatted(rows));
		JsonElement attack = JsonParser.parseString("""
			{"input": "click", "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:slam"}}""");
		JsonElement next = JsonParser.parseString("""
			{"input": "click", "after": {"attack": "ucmtest:slam"}, "start": {"type": "play_animation", "of": "$this", "animation": "ucmtest:slam"}}""");
		return Scripts.load(Map.of(FILE, animation, ATTACK, attack, NEXT, next), Side.SERVER, null);
	}

	@Test
	void bothSidesGetTheSameRows() {
		Scripts scripts = load("""
			"hitboxes": [
				{"from": 0.2, "to": 0.4, "shape": "sphere", "range": "$reach", "offset": [0, {"type": "add", "a": "$reach", "b": 1}, 0], "allies": "$wide",
					"keyframes": {"0.4": {"range": {"type": "multiply", "a": "$reach", "b": 2}}}, "actions": [{"type": "stop_animation", "of": "$target"}]},
				{"from": 0.5, "to": 0.6, "shape": "blade", "part": [{"type": "divide", "a": 1, "b": "$reach"}, 1], "actions": []}
			],
			"movement": {"from": 0, "to": 0.5, "keyframes": {"0.5": {"to": ["$reach", 0, 0]}}},
			"camera": {"time": 0.5, "roll": "$reach"},
			"windows": {"combo": {"from": 0.4}}""");
		assertEquals(List.of(), scripts.errors());
		PlayRows rows = scripts.playRows().get(SLAM).play(null, null, Map.of("reach", 5.0, "wide", true, "label", "far"), 1000);
		assertEquals(List.of(5.0, 6.0, 1.0, 10.0, 0.2, 5.0, 5.0), rows.results());
		HitboxRow hitbox = rows.hitboxes().getFirst();
		assertEquals(5, hitbox.hit().area().range());
		assertEquals(new Vec3(0, 6, 0), hitbox.hit().area().offset());
		assertTrue(hitbox.allies());
		assertEquals(10, hitbox.hit().keys().getFirst().area().range());
		assertEquals(new Vec3(5, 0, 0), rows.movements().getFirst().movement().at(1));
		assertEquals(5, rows.cameras().getFirst().roll());

		JsonElement sent = AnimationRows.forClients(scripts.animationFiles().get(FILE));
		assertFalse(sent.toString().contains("$reach") || sent.toString().contains("far"), () -> "sent " + sent);
		Map<ResourceLocation, JsonElement> files = Map.of(FILE, JsonParser.parseString(sent.toString()));
		Map<Where, Animation> spots = new HashMap<>();
		Animations.load(files, new ArrayList<>(), new HashMap<>(), spots);
		assertEquals(rows, PlayRows.load(files, spots).get(SLAM).rows(rows.results(), new ArrayList<>()), "rows on the client");

		ScriptException refused = assertThrows(ScriptException.class, () -> scripts.playRows().get(SLAM).play(null, null, Map.of("reach", 100.0, "wide", true, "label", "far"), 1000));
		assertTrue(refused.getMessage().contains("ucm.animation.slam.hitboxes[0].range"), refused.getMessage());
	}

	// hitboxes that the client runs before the server
	@Test
	void anAttackStartsWithoutTheResults() {
		Scripts scripts = load("""
			"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "sphere", "range": "$reach", "actions": []}, {"from": 0.2, "to": 0.4, "shape": "sphere", "range": 2, "actions": []}],
			"camera": [{"time": 0.2, "roll": "$reach"}, {"time": 0.5, "roll": 3}],
			"windows": {"combo": {"from": 0.4}}""");
		assertEquals(List.of(), scripts.errors());
		assertEquals(SLAM, scripts.attacks().attack(SLAM).animation().animation());

		Map<ResourceLocation, JsonElement> files = Map.of(FILE, AnimationRows.forClients(scripts.animationFiles().get(FILE)));
		Map<Where, Animation> spots = new HashMap<>();
		Animations.load(files, new ArrayList<>(), new HashMap<>(), spots);
		assertEquals(List.of(1), HitboxRow.load(files, spots).get(SLAM).stream().map(HitboxRow::index).toList(), "hitboxes before");
		assertEquals(List.of(3F), AnimationCamera.load(files, spots).get(SLAM).stream().map(AnimationCamera::roll).toList(), "camera before");
		assertEquals(Map.of("reach", 4F, "wide", 1F), AnimationValues.load(files, spots).get(SLAM));

		PlayRows rows = PlayRows.load(files, spots).get(SLAM).rows(List.of(5.0, 6.0), new ArrayList<>());
		assertEquals(List.of(5F, 2F), rows.hitboxes().stream().map(row -> row.hit().area().range()).toList(), "hitboxes with the results");
		assertEquals(List.of(6F, 3F), rows.cameras().stream().map(AnimationCamera::roll).toList(), "camera with the results");
	}

	@Test
	void fieldErrors() {
		Scripts scripts = load("""
			"hitboxes": [
				{"from": 0.2, "to": 0.4, "shape": "sphere", "range": "$label", "actions": []},
				{"from": 0.2, "to": 0.4, "shape": "sphere", "range": "$rech", "actions": []},
				{"from": 0.2, "to": 0.4, "shape": "sphere", "range": 2, "allies": "$reach", "actions": []},
				{"from": "$reach", "to": 0.4, "shape": "sphere", "range": 2, "actions": []},
				{"from": 0.2, "to": 0.4, "shape": "sphere", "range": "$reach", "yaw": 500, "actions": []},
				{"from": 0.2, "to": 0.4, "shape": "sphere", "range": 2, "keyframes": {"$reach": {"range": 3}}, "actions": []}
			],
			"windows": {"combo": {"from": 0.4}, "parry": {"from": 0.2, "linger": "$reach"}},
			"camera": {"time": {"type": "add", "a": 0, "b": 0.5}, "roll": "$reach"}""");
		String at = "ucm.animation.slam.";
		assertEquals(List.of(at + "camera.time", at + "hitboxes[0].range", at + "hitboxes[1].range", at + "hitboxes[2].allies", at + "hitboxes[3].from", at + "hitboxes[4].yaw", at + "hitboxes[5].keyframes.$reach", at + "windows.parry.linger"),
			scripts.errors().stream().map(LoadError::path).sorted().toList(), () -> "errors: " + scripts.errors());
		for (String spot : List.of("camera.time", "hitboxes[3].from", "hitboxes[5].keyframes.$reach", "windows.parry.linger")) {
			String message = scripts.errors().stream().filter(error -> error.path().equals(at + spot)).findFirst().orElseThrow().message();
			assertTrue(message.contains("stay numbers") || message.contains("windows take"), message);
		}
		assertThrows(ScriptException.class, () -> scripts.playRows().get(SLAM).play(null, null, Map.of("reach", 5.0, "wide", true, "label", "far"), 1000));
	}

	@Test
	void aFieldThatPlaysItsOwnAnimation() {
		PlayRows.Script loaded = load("""
			"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "sphere", "range": "$reach", "actions": []}]""").playRows().get(SLAM);
		Map<String, Object> values = Map.of("reach", 5.0, "wide", true, "label", "far");
		ScriptFunction again = new ScriptFunction(ResourceLocation.parse("ucmtest:again"), Map.of(), ValueType.NUMBER);
		PlayRows.Script loops = new PlayRows.Script(loaded.source(), List.of(again.callNode(List.of(), loaded.source().where())), loaded.frameSize(), loaded.self(), loaded.level(), loaded.values());
		again.define(new int[0], 0, c -> loops.play(null, null, values, 1000), (NumberNode) c -> 3);
		ScriptException refused = assertThrows(ScriptException.class, () -> loops.play(null, null, values, 1000));
		assertTrue(refused.getMessage().contains("ucm.animation.slam: its fields play animations inside each other"), refused.getMessage());
		assertEquals(List.of(5.0), loaded.play(null, null, values, 1000).results(), "the next one plays");
	}
}
