package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationEffect;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EffectRowTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("ucmtest:animations/slam");

	@Test
	void effectRowsReachClientsAndTheServerReportsMistakes() {
		Scripts scripts = Scripts.load(Map.of(
			FILE, JsonParser.parseString("""
				{"animations": {"animation.slam": {"animation_length": 1, "bones": {}}},
					"ucm": {"animation.slam": {"events": {"0.5": []}, "effects": [
						{"time": 0.5, "effect": "slash", "values": {"power": 2}},
						{"time": 0.6, "effect": "slash", "colour": 1},
						{"time": 2, "effect": "slash"},
						{"time": 0.7, "effect": "nope"},
						{"time": 0.8, "effect": "slash", "values": {"size": 1}}]}}}"""),
			ResourceLocation.parse("ucmtest:effects/slash"), JsonParser.parseString("""
				{"values": {"power": 1}, "layers": [{"type": "sound", "sound": "a"}]}""")), Side.SERVER, null);
		assertEquals(List.of("ucm.animation.slam.effects[1].colour", "ucm.animation.slam.effects[2].time",
			"ucm.animation.slam.effects[3].effect", "ucm.animation.slam.effects[4].values.size"),
			scripts.errors().stream().map(LoadError::path).toList(), () -> "errors: " + scripts.errors());

		Map<ResourceLocation, JsonElement> sent = Map.of(FILE, AnimationRows.forClients(scripts.animationFiles().get(FILE)));
		JsonElement entry = sent.get(FILE).getAsJsonObject().getAsJsonObject("ucm").get("animation.slam");
		assertEquals(false, entry.getAsJsonObject().has("events"), "events on the client");
		assertEquals(JsonParser.parseString("{}"), entry.getAsJsonObject().getAsJsonArray("effects").get(1), "the row with the typo");
		Map<Where, Animation> spots = new HashMap<>();
		Animations.load(sent, new ArrayList<>(), new HashMap<>(), spots, new HashSet<>());
		List<AnimationEffect> rows = AnimationEffect.load(sent, spots).get(ResourceLocation.parse("ucmtest:slam"));
		assertEquals(new AnimationEffect(0.5F, ResourceLocation.parse("ucmtest:slash"), Map.of("power", 2F)), rows.getFirst());
		assertEquals(List.of(0.5F, 0.7F, 0.8F), rows.stream().map(AnimationEffect::time).toList(), "rows on the client");
	}

	@Test
	void aBlockAsTheEffectStaysOnTheServer() {
		JsonElement sent = AnimationRows.forClients(JsonParser.parseString("""
			{"ucm": {"animation.slam": {"effects": [{"time": 0.5, "effect": {"type": "text", "value": "slash"}}]}}}"""));
		assertEquals(JsonParser.parseString("""
			{"ucm": {"animation.slam": {"effects": [{}]}}}"""), sent);
	}
}
