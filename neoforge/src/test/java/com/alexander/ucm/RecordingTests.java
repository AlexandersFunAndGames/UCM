package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.Recording;
import com.alexander.ucm.anim.Recording.Key;
import com.alexander.ucm.anim.Recording.Track;
import com.alexander.ucm.anim.molang.MolangContext;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecordingTests {
	private static final Track LEG = new Track("leg", Kind.ROTATION);
	// vanilla leg swing speed, used by zombies and cows
	private static final float SWING = 0.6662F;

	private static Recording record(float step, int steps, Function<Float, Vector3f> at) {
		Recording recording = new Recording(step);
		for (int i = 0; i <= steps; i++) recording.add(Map.of(LEG, at.apply(i * step)));
		return recording;
	}

	private static int keys(JsonObject json) {
		return json.getAsJsonObject("bones").getAsJsonObject("leg").getAsJsonObject("rotation").size();
	}

	private static float worst(JsonObject json, float ticks, Function<Float, Vector3f> at) {
		Animation animation = Animations.parse(ResourceLocation.parse("ucm:animations/cow"), "walk", json);
		Vector3f value = new Vector3f();
		float worst = 0;
		for (float t = 0; t < ticks; t += 0.1F) {
			animation.bones().get("leg").rotation().sample(t / 20, new MolangContext(), value);
			Vector3f off = value.mul(Mth.RAD_TO_DEG).sub(at.apply(t)).absolute();
			worst = Math.max(worst, off.get(off.maxComponent()));
		}
		return worst;
	}

	@Test
	void cosine() {
		float period = Mth.TWO_PI / SWING;
		Function<Float, Vector3f> leg = t -> new Vector3f((float) Math.cos(t * SWING) * 80, 0, 0);
		JsonObject json = record(period / 38, 38, leg).json(true);
		assertTrue(keys(json) <= 9, json.toString());
		assertEquals(0, worst(json, period, leg), 0.5F);
	}

	@Test
	void turningTwoWays() {
		float period = Mth.TWO_PI / SWING;
		Function<Float, Vector3f> leg = t -> new Vector3f((float) Math.cos(t * SWING) * 10, (float) Math.sin(t * SWING) * 10, 0);
		JsonObject json = record(period / 38, 38, leg).json(true);
		assertTrue(keys(json) <= 14, json.toString());
		assertEquals(0, worst(json, period, leg), 0.5F);
	}

	@Test
	void corners() {
		float[] times = {0, 3, 5, 12, 20}, values = {0, 40, 40, -15, 10};
		JsonObject json = record(0.25F, 80, t -> {
			int i = 0;
			while (i < 3 && times[i + 1] <= t) i++;
			return new Vector3f(Mth.lerp((t - times[i]) / (times[i + 1] - times[i]), values[i], values[i + 1]), 0, 0);
		}).json(false);
		JsonObject keys = json.getAsJsonObject("bones").getAsJsonObject("leg").getAsJsonObject("rotation");
		assertEquals(List.of("0.0", "0.15", "0.25", "0.6", "1.0"), List.copyOf(keys.keySet()));
		assertEquals("[-15.0,0.0,0.0]", keys.get("0.6").toString());
	}

	private static float period(Function<Float, Vector3f> at) {
		return record(0.5F, 800, at).period(200, t -> Map.of(LEG, at.apply((float) t)));
	}

	@Test
	void period() {
		assertEquals(9.43F, period(t -> new Vector3f((float) Math.cos(t * SWING) * 80, 0, 0)), 0.01F);
		// a spider leg, with a corner between the samples
		assertEquals(4.715F, period(t -> new Vector3f(0, (float) Math.cos(t * SWING * 2) * 23, (float) Math.abs(Math.sin(t * SWING)) * 23)), 0.01F);
		// two axes at different speeds
		assertEquals(125.66F, period(t -> new Vector3f((float) Math.cos(t * 0.35F) * 20, (float) Math.cos(t * 0.3F) * 20, 0)), 0.05F);
		// a full turn is the same pose again
		assertEquals(20, period(t -> new Vector3f(0, t * 18, 0)), 0.01F);
	}

	@Test
	void withoutPeriodTheEndMeetsTheStart() {
		Recording recording = record(0.25F, 400, t -> new Vector3f((float) Math.cos(t * 0.09F) * 3, 0, (float) Math.sin(t * 0.067F) * 3));
		recording.close();
		Animation.Channel arm = Animations.parse(ResourceLocation.parse("ucm:animations/zombie"), "idle", recording.json(true)).bones().get("leg").rotation();
		Vector3f start = new Vector3f(), end = new Vector3f();
		arm.sample(0, new MolangContext(), start);
		arm.sample(5, new MolangContext(), end);
		assertEquals(0, start.distance(end), 0.001F);
	}

	@Test
	void nothingMoves() {
		assertFalse(record(0.5F, 40, t -> new Vector3f((float) Math.cos(t) * 0.1F, 0, 0)).moves());
	}

	@Test
	void keysAsTheyAre() {
		JsonObject json = Recording.json(1.5F, false, Map.of(LEG, List.of(new Key(0, new Vector3f(), Easing.LINEAR), new Key(1.25F, new Vector3f(90, 0, -0.5F), Easing.CATMULLROM))));
		assertEquals("{\"animation_length\":1.5,\"loop\":false,\"bones\":{\"leg\":{\"rotation\":{\"0.0\":[0.0,0.0,0.0],\"1.25\":{\"vector\":[90.0,0.0,-0.5],\"easing\":\"catmullrom\"}}}}}", json.toString());
	}
}
