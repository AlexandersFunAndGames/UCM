package com.alexander.ucm;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.BladeAim.Turn;
import com.alexander.ucm.editor.anim.BladeKeys;
import com.alexander.ucm.editor.anim.BladeKeys.Stretch;
import com.alexander.ucm.editor.anim.Clip;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BladeKeysTests {
	private static final String ARM = "right_arm", ITEM = "right_item";
	private static final Vector3f TIP = new Vector3f(0, 0.073F, -0.842F), EDGE = new Vector3f(0, 0.842F, 0.073F).normalize();

	private static BladeKeys keys(String arm, String item) {
		String json = "{'animation_length': 1, 'bones': {'right_arm': {'rotation': %s}, 'right_item': {'rotation': %s}}}".formatted(arm, item).replace('\'', '"');
		Clip clip = new Clip(ResourceLocation.parse("ucmtest:animations/swings"), "animation.swing", JsonParser.parseString(json).getAsJsonObject());
		return new BladeKeys(clip, ARM, ITEM, new Vector3f(0.1F, 0, 0.05F), new Vector3f());
	}

	private static float x(BladeKeys keys, String bone, float time) {
		return keys.clip().value(bone, Kind.ROTATION, time)[0];
	}

	private static void same(Quaternionf expected, Quaternionf actual, String what) {
		assertEquals(1, Math.abs(expected.dot(actual)), 1e-4, what);
	}

	@Test
	void anArcKeepsTheOldEnds() {
		BladeKeys keys = keys("{'0': [0, 0, 0], '1': {'vector': [100, 30, -20], 'easing': 'easeInOutCubic'}}", "{'0.3': [0, 0, 0], '0.6': [20, 0, 40]}");
		Turn from = keys.turn(0.3F), to = keys.turn(0.6F);
		keys.arc(keys.stretch(0.4F));
		List<Float> times = keys.clip().times(ARM, Kind.ROTATION).stream().filter(time -> time > 0.29F && time < 0.61F).toList();
		assertEquals(7, times.size());
		for (int i = 0; i < 7; i++) {
			Turn turn = keys.turn(times.get(i));
			same(from.arm().slerp(to.arm(), i / 6F, new Quaternionf()), turn.arm(), "arm at " + times.get(i));
			same(from.item().slerp(to.item(), i / 6F, new Quaternionf()), turn.item(), "item at " + times.get(i));
		}
	}

	@Test
	void theEdgeKeepsSpins() {
		BladeKeys keys = keys("{'0': [0, 0, 0], '0.3': [10, 0, 0], '0.6': [20, 0, 0]}", "{'0': [0, 0, 0], '1': {'vector': [360, 0, 0], 'easing': 'easeInOutCubic'}}");
		List<Float> times = keys.times();
		List<Vector3f> tips = times.stream().map(time -> keys.turn(time).item().transform(new Vector3f(TIP))).toList();
		// edge direction follows the spin and leans a little sideways
		keys.edge(times, TIP, EDGE, time -> {
			Vector3f tip = keys.turn(time).item().transform(new Vector3f(TIP));
			return new Vector3f(1, 0, 0).cross(tip).add(0.5F, 0, 0);
		});
		for (int i = 0; i < times.size(); i++) assertEquals(0, keys.turn(times.get(i)).item().transform(new Vector3f(TIP)).distance(tips.get(i)), 0.005, "tip at " + times.get(i));
		assertEquals(360, x(keys, ITEM, 1) - x(keys, ITEM, 0), 0.2);
	}

	@Test
	void theEdgeAddsNoSpin() {
		BladeKeys keys = keys("{'0': [-150, 40, 0], '0.3': [-40, -50, 0]}", "{'0': [0, 0, 0], '0.3': [0, 0, 200]}");
		keys.edge(keys.times(), TIP, EDGE, time -> keys.turn(time).arm().conjugate(new Quaternionf()).transform(tip(keys, time + 0.01F).sub(tip(keys, time - 0.01F))));
		float turned = 0;
		for (int i = 0; i < 30; i++) {
			Quaternionf step = keys.turn(i * 0.01F).item().conjugate(new Quaternionf()).mul(keys.turn((i + 1) * 0.01F).item());
			turned += 2 * (float) Math.toDegrees(Math.acos(Math.min(1, Math.abs(step.w))));
		}
		assertTrue(turned < 180, "turned " + turned);
	}

	private static Vector3f tip(BladeKeys keys, float time) {
		return keys.turn(time).arm().transform(keys.turn(time).item().transform(new Vector3f(TIP)).add(0, 0.625F, -0.125F));
	}

	@Test
	void anArcGoesTheWayTheKeysDo() {
		BladeKeys keys = keys("{'0': [-110, 0, 0], '0.3': [160, 0, 0], '0.6': [20, 0, 0]}", "[0, 0, 0]");
		Stretch stretch = keys.stretch(0.1F);
		assertTrue(keys.canArc(stretch));
		keys.arc(stretch);
		List<Float> times = keys.clip().times(ARM, Kind.ROTATION);
		assertEquals(8, times.size());
		for (int i = 1; i < 7; i++) assertTrue(x(keys, ARM, times.get(i)) > x(keys, ARM, times.get(i - 1)), "turns back at " + times.get(i));
		assertArrayEquals(new float[] {160, 0, 0}, keys.clip().value(ARM, Kind.ROTATION, 0.3F));
		assertArrayEquals(new float[] {20, 0, 0}, keys.clip().value(ARM, Kind.ROTATION, 0.6F));
		for (int far : new int[] {360, 400}) {
			BladeKeys spin = keys("{'0': [0, 0, 0], '0.3': [" + far + ", 0, 0]}", "[0, 0, 0]");
			assertFalse(spin.canArc(spin.stretch(0.1F)), far + " degrees");
		}
	}
}
