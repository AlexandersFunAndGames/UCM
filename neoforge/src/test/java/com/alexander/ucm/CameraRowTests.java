package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCamera;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CameraRowTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("ucmtest:animations/slam");
	private static final Animation SLAM = new Animation(ResourceLocation.parse("ucmtest:slam"), 2, Animation.Loop.ONCE, false, Map.of(), null, false);

	private static List<AnimationCamera> parse(String json, List<LoadError> errors) {
		return AnimationCamera.parse(SLAM, JsonParser.parseString(json), new Where(FILE, "camera"), new Parser(FILE, errors), errors);
	}

	private static void assertAngles(List<AnimationCamera> keys, float seconds, float pitch, float yaw, float roll) {
		Vector3f angles = AnimationCamera.at(keys, seconds);
		assertEquals(pitch, angles.x, 1e-4, "pitch at " + seconds);
		assertEquals(yaw, angles.y, 1e-4, "yaw at " + seconds);
		assertEquals(roll, angles.z, 1e-4, "roll at " + seconds);
	}

	@Test
	void everyMistakeNamesItsKey() {
		List<LoadError> errors = new ArrayList<>();
		List<AnimationCamera> keys = parse("""
			[{"time": "soon"}, {"time": -1}, {"time": 2.5}, {"time": 0.5}, {"time": 0.5},
				{"time": 0.6, "roll": "left"}, {"time": 0.7, "easing": "wobble"}, {"time": 0.8, "tilt": 3}, {"roll": 1}]""", errors);
		assertEquals(List.of("camera[0].time", "camera[1].time", "camera[2].time", "camera[4].time", "camera[5].roll", "camera[6].easing", "camera[7].tilt", "camera[8].time"),
			errors.stream().map(LoadError::path).toList(), () -> "errors: " + errors);
		assertEquals(List.of(), keys, "a broken list is left out");
	}

	@Test
	void anglesPastAFullTurn() {
		List<LoadError> errors = new ArrayList<>();
		parse("""
			[{"time": 0.1, "roll": 360, "yaw": -360}, {"time": 0.2, "roll": 360.5}, {"time": 0.3, "yaw": -361}, {"time": 0.4, "pitch": 1e30}, {"time": 0.5, "pitch": 1e99}]""", errors);
		assertEquals(List.of("camera[1].roll", "camera[2].yaw", "camera[3].pitch", "camera[4].pitch"), errors.stream().map(LoadError::path).toList(), () -> "errors: " + errors);
		assertEquals("expected degrees, -360 to 360", errors.getFirst().message());
	}

	@Test
	void theRestOfTheFileLoads() {
		JsonElement file = JsonParser.parseString("""
			{"animations": {"animation.slam": {"animation_length": 2}}, "ucm": {"animation.slam": {
				"camera": [{"time": 3}], "movement": {"from": 0.2, "to": 0.5, "keyframes": {"0.5": [2, 0, 0]}}
			}}}""");
		Scripts scripts = Scripts.load(Map.of(FILE, file), Side.SERVER, null);
		assertEquals(List.of("ucm.animation.slam.camera[0].time"), scripts.errors().stream().map(LoadError::path).toList(), () -> "errors: " + scripts.errors());
		assertEquals(1, scripts.animationMovements().get(ResourceLocation.parse("ucmtest:slam")).size());
	}

	@Test
	void valueAtATime() {
		List<LoadError> errors = new ArrayList<>();
		// keys are out of order on purpose
		List<AnimationCamera> keys = parse("""
			[{"time": 1, "pitch": 8, "easing": "easeInQuad"}, {"time": 0.5, "roll": 10, "yaw": -4}]""", errors);
		assertEquals(List.of(), errors);
		assertAngles(keys, 0.25F, 0, -2, 5);
		assertAngles(keys, 0.75F, 2, -3, 7.5F);
		assertAngles(keys, 1.5F, 8, 0, 0);
		// a clock set back puts the animation start in the future
		assertAngles(keys, -0.05F, 0, 0, 0);
	}

	@Test
	void aKeyAtTheStartBeforeTheStart() {
		List<LoadError> errors = new ArrayList<>();
		List<AnimationCamera> keys = parse("""
			[{"time": 0, "roll": 10, "yaw": -4, "pitch": 2}]""", errors);
		assertEquals(List.of(), errors);
		assertAngles(keys, -0.05F, 2, -4, 10);
	}
}
