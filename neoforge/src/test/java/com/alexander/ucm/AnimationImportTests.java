package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationImport;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimationImportTests {
	private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("ucmtest", "animations/raider");

	private static Animation load(JsonObject file, String path) {
		List<LoadError> errors = new ArrayList<>();
		Map<ResourceLocation, Animation> animations = Animations.load(Map.of(FILE, (JsonElement) file), errors);
		assertTrue(errors.isEmpty(), "unexpected errors: " + errors);
		Animation animation = animations.get(ResourceLocation.fromNamespaceAndPath("ucmtest", path));
		assertNotNull(animation);
		return animation;
	}

	private static float degrees(Animation.Channel channel, float seconds, int axis) {
		Vector3f out = new Vector3f();
		channel.sample(seconds, new MolangContext(), out);
		return out.get(axis) * Mth.RAD_TO_DEG;
	}

	@Test
	void convertsABlockbenchProject() throws IOException {
		String text;
		try (InputStream in = getClass().getResourceAsStream("/arm_swing.bbmodel")) {
			text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		AnimationImport.Result result = AnimationImport.convert(text);
		assertNull(result.error());
		Animation swing = load(result.file(), "raider.swing");
		assertEquals(2, swing.length());
		assertEquals(Animation.Loop.HOLD, swing.loop());
		assertTrue(swing.override());

		// 5.0 projects flip x and y rotation and x position
		Animation.Channel rotation = swing.bones().get("right_arm").rotation();
		assertEquals(0, degrees(rotation, 0, 0), 0.01);
		assertEquals(-10, degrees(rotation, 0, 1), 0.01);
		assertEquals(15, degrees(rotation, 0, 2), 0.01);
		assertEquals(90, degrees(rotation, 0.5f, 0), 0.01);
		// a straight line would give 18 here, the curve gives 45
		assertEquals(45, degrees(rotation, 0.9f, 0), 1);
		assertEquals(0, degrees(rotation, 1, 0), 0.01);
		assertEquals(-20, degrees(rotation, 1.75f, 0), 0.01);
		JsonObject position = result.file().getAsJsonObject("animations").getAsJsonObject("animation.raider.swing")
			.getAsJsonObject("bones").getAsJsonObject("right_arm").getAsJsonObject("position");
		assertEquals("[-3,\"math.sin(query.anim_time*90)*2\",0]", position.get("0.0").toString().replace(".0", ""));

		assertEquals(1, result.leftOut().size());
		assertTrue(result.leftOut().getFirst().toString().contains("sound"), result.leftOut().toString());
	}

	@Test
	void passesABedrockFileThrough() {
		AnimationImport.Result result = AnimationImport.convert("""
			{"format_version": "1.8.0", "animations": {"animation.raider.walk": {"loop": true, "start_delay": "1",
				"bones": {"head": {"rotation": {"0.0": [0, 0, 0], "1.0": [30, 0, 0]}}}}}}""");
		assertNull(result.error());
		assertEquals(30, degrees(load(result.file(), "raider.walk").bones().get("head").rotation(), 1, 0), 0.01);
		assertFalse(result.file().getAsJsonObject("animations").getAsJsonObject("animation.raider.walk").has("start_delay"));
		assertEquals(1, result.leftOut().size());
		assertTrue(result.leftOut().getFirst().toString().contains("start_delay"), result.leftOut().toString());
	}

	private static String project(double end, String handles) {
		return """
			{"meta": {"format_version": "4.10"}, "animations": [{"name": "swing", "snapping": 24, "animators": {"a": {"name": "right_arm", "keyframes": [
				{"channel": "rotation", "time": 0, "interpolation": "bezier", "data_points": [{"x": 0}], %s},
				{"channel": "rotation", "time": %s, "interpolation": "bezier", "data_points": [{"x": 90}], %s}]}}}]}"""
			.formatted(handles, end, handles);
	}

	private static String handles(double value) {
		return """
			"bezier_left_time": [-1, -1, -1], "bezier_right_time": [1, 1, 1], "bezier_left_value": [%s, 0, 0], "bezier_right_value": [%s, 0, 0]"""
			.formatted(-value, value);
	}

	private static int keys(AnimationImport.Result result) {
		return result.file().getAsJsonObject("animations").getAsJsonObject("swing").getAsJsonObject("bones")
			.getAsJsonObject("right_arm").getAsJsonObject("rotation").size();
	}

	@Test
	void thinsBakedKeys() {
		assertEquals(2, keys(AnimationImport.convert(project(3, handles(30)))));

		AnimationImport.Result curved = AnimationImport.convert(project(3, handles(0)));
		assertTrue(keys(curved) > 2 && keys(curved) < 73, "kept " + keys(curved));
		Animation.Channel rotation = load(curved.file(), "swing").bones().get("right_arm").rotation();
		for (float time = 0; time <= 3; time += 0.05f) {
			double at = time / 3;
			assertEquals(90 * at * at * (3 - 2 * at), degrees(rotation, time, 0), 0.3, "at " + time);
		}
	}

	@Test
	void refusesWhatIsTooBigToConvert() {
		String deep = "{\"animations\": {\"a\": {\"bones\": " + "[".repeat(100) + "]".repeat(100) + "}}}";
		for (String text : new String[] {project(1e8, handles(0)), deep}) {
			AnimationImport.Result result = AnimationImport.convert(text);
			assertNull(result.file());
			assertNotNull(result.error());
			assertFalse(result.error().toString().contains("not_animation"), result.error().toString());
		}
	}

	@Test
	void namesTheBedrockPartsItLeavesOut() {
		AnimationImport.Result result = AnimationImport.convert("""
			{"animations": {"walk": {"sound_effects": {}, "particle_effects": {}, "timeline": {},
				"bones": {"head": {"relative_to": {"rotation": "entity"}, "rotation": [0, 0, 0]}}}}}""");
		JsonObject walk = result.file().getAsJsonObject("animations").getAsJsonObject("walk");
		assertEquals("[bones]", walk.keySet().toString());
		assertEquals("[rotation]", walk.getAsJsonObject("bones").getAsJsonObject("head").keySet().toString());
		assertEquals(4, result.leftOut().size());
	}

	@Test
	void refusesTextThatIsNoAnimation() {
		for (String text : new String[] {"not json {", "{\"parent\": \"block/cube\"}"}) {
			AnimationImport.Result result = AnimationImport.convert(text);
			assertNotNull(result.error());
			assertNull(result.file());
		}
	}
}
