package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Euler;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("ucmtest:animations/swings");
	private static final String SWING = """
		{"animation_length": 1, "bones": {
			"right_arm": {
				"rotation": {"0": [0, 0, 0], "0.5": {"vector": [-90, 10, 0], "easing": "easeInQuad"}, "1.0": [0, 0, 0]},
				"position": {"0": [0, 0, 0], "0.5": {"pre": [1, 2, 3], "post": [4, 5, 6]}}
			},
			"head": {"rotation": [10, 0, 0], "scale": 1.5},
			"body": {"rotation": {"0": ["math.sin(query.anim_time)", 0, 0], "1": [0, 0, 0]}}
		}}""";

	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}

	private static Clip clip() {
		return new Clip(FILE, "animation.swing", json(SWING));
	}

	private static Animation loaded(Clip clip) {
		JsonObject list = new JsonObject(), root = new JsonObject();
		list.add("animation.swing", clip.json());
		root.add("animations", list);
		List<com.alexander.ucm.script.compile.LoadError> errors = new ArrayList<>();
		Animation animation = Animations.load(Map.of(FILE, root), errors).get(ResourceLocation.parse("ucmtest:swing"));
		assertEquals(List.of(), errors);
		return animation;
	}

	private static Vector3f sample(Animation.Channel channel, float seconds) {
		Vector3f out = new Vector3f();
		channel.sample(seconds, new MolangContext(), out);
		return out;
	}

	private static JsonElement bone(Clip clip, String name) {
		return clip.json().getAsJsonObject("bones").get(name);
	}

	@Test
	void settingAValueOnlyTouchesThatChannel() {
		Clip clip = clip();
		JsonObject before = clip.json().deepCopy();
		assertTrue(clip.set("right_arm", Kind.ROTATION, 0.25F, 30, 60, -45));
		assertTrue(clip.set("right_arm", Kind.ROTATION, 0.5F, -80, 0, 0));
		assertEquals(List.of(0F, 0.25F, 0.5F, 1F), clip.times("right_arm", Kind.ROTATION));
		Vector3f at = sample(loaded(clip).bones().get("right_arm").rotation(), 0.25F);
		assertEquals(Math.toRadians(30), at.x, 1e-4);
		assertEquals(Math.toRadians(60), at.y, 1e-4);
		assertEquals(Math.toRadians(-45), at.z, 1e-4);
		assertEquals(Easing.EASE_IN_QUAD, clip.easing("right_arm", Kind.ROTATION, 0.5F));
		assertEquals(before.getAsJsonObject("bones").getAsJsonObject("right_arm").get("position"), bone(clip, "right_arm").getAsJsonObject().get("position"));
		assertEquals(before.getAsJsonObject("bones").get("head"), bone(clip, "head"));
		assertEquals(before.getAsJsonObject("bones").get("body"), bone(clip, "body"));
	}

	@Test
	void valuesComeBackInFileUnits() {
		Clip clip = clip();
		assertTrue(clip.set("left_arm", Kind.POSITION, 0.5F, 1, 2, 3));
		assertEquals(-2, sample(loaded(clip).bones().get("left_arm").position(), 0.5F).y, 1e-4);
		assertArrayEquals(new float[] {1, 2, 3}, clip.value("left_arm", Kind.POSITION, 0.5F), 1e-4F);
		assertArrayEquals(new float[] {0, 0, 0}, clip.value("right_leg", Kind.ROTATION, 0.5F), 0);
		assertArrayEquals(new float[] {1, 1, 1}, clip.value("right_leg", Kind.SCALE, 0.5F), 0);
		assertArrayEquals(new float[] {1.5F, 1.5F, 1.5F}, clip.value("head", Kind.SCALE, 0.5F), 0);
	}

	@Test
	void aStaticPoseBecomesKeys() {
		Clip clip = clip();
		assertTrue(clip.set("head", Kind.ROTATION, 0.5F, 40, 0, 0));
		Animation.Channel head = loaded(clip).bones().get("head").rotation();
		assertEquals(Math.toRadians(10), sample(head, 0).x, 1e-4);
		assertEquals(Math.toRadians(40), sample(head, 0.5F).x, 1e-4);
	}

	@Test
	void splitKeysKeepTheirFirstHalf() {
		Clip clip = clip();
		assertTrue(clip.set("right_arm", Kind.POSITION, 0.5F, 7, 8, 9));
		JsonObject key = bone(clip, "right_arm").getAsJsonObject().getAsJsonObject("position").getAsJsonObject("0.5");
		assertEquals(JsonParser.parseString("[1, 2, 3]"), key.get("pre"));
		assertEquals(7, sample(loaded(clip).bones().get("right_arm").position(), 0.5F).x, 1e-4);
	}

	@Test
	void molangIsReadOnly() {
		Clip clip = clip();
		JsonObject before = clip.json().deepCopy();
		assertFalse(clip.editable("body", Kind.ROTATION));
		assertFalse(clip.set("body", Kind.ROTATION, 0, 1, 2, 3));
		assertFalse(clip.move("body", Kind.ROTATION, 1, 0.5F));
		assertFalse(clip.delete("body", Kind.ROTATION, 1));
		assertEquals(before, clip.json());
		assertFalse(clip.canUndo());
	}

	@Test
	void keysMoveAndDelete() {
		Clip clip = clip();
		assertTrue(clip.move("right_arm", Kind.ROTATION, 0.5F, 0.3F));
		assertEquals(List.of(0F, 0.3F, 1F), clip.times("right_arm", Kind.ROTATION));
		assertEquals(Easing.EASE_IN_QUAD, clip.easing("right_arm", Kind.ROTATION, 0.3F));
		assertFalse(clip.move("right_arm", Kind.ROTATION, 0.3F, 1));
		assertTrue(clip.delete("right_arm", Kind.ROTATION, 0.3F));
		assertEquals(List.of(0F, 1F), clip.times("right_arm", Kind.ROTATION));
		assertTrue(clip.delete("head", Kind.ROTATION, 0));
		assertTrue(clip.delete("head", Kind.SCALE, 0));
		assertNull(bone(clip, "head"));
		loaded(clip);
	}

	@Test
	void lengthStaysPutWhenTheFileHasNone() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"bones": {"head": {"rotation": {"0": [0, 0, 0], "0.8": [10, 0, 0]}}}}"""));
		assertTrue(clip.delete("head", Kind.ROTATION, 0.8F));
		assertEquals(0.8F, loaded(clip).length(), 1e-4);
	}

	@Test
	void easingLoopAndLength() {
		Clip clip = clip();
		assertTrue(clip.easing("right_arm", Kind.ROTATION, 1, Easing.EASE_OUT_BACK));
		clip.loop(Animation.Loop.HOLD);
		clip.length(1.5F);
		Animation animation = loaded(clip);
		assertEquals(Animation.Loop.HOLD, animation.loop());
		assertEquals(1.5F, animation.length(), 0);
		float alpha = Easing.EASE_OUT_BACK.apply(0.5F, Float.NaN);
		assertEquals(Math.toRadians(-90 * (1 - alpha)), sample(animation.bones().get("right_arm").rotation(), 0.75F).x, 1e-4);
		for (Easing easing : Easing.values()) {
			assertTrue(clip.easing("right_arm", Kind.ROTATION, 1, easing));
			assertEquals(easing, clip.easing("right_arm", Kind.ROTATION, 1));
			loaded(clip);
		}
	}

	@Test
	void undoAndRedoAreExact() {
		Clip clip = clip();
		JsonObject start = clip.json().deepCopy();
		clip.set("right_arm", Kind.ROTATION, 0.25F, 1, 2, 3);
		JsonObject one = clip.json().deepCopy();
		clip.startDrag();
		for (int i = 0; i < 20; i++) clip.set("right_arm", Kind.ROTATION, 0.25F, i, i, i);
		clip.endDrag();
		JsonObject two = clip.json().deepCopy();
		clip.startDrag();
		clip.endDrag();
		assertTrue(clip.dirty());
		clip.undo();
		assertEquals(one, clip.json());
		clip.undo();
		assertEquals(start, clip.json());
		assertFalse(clip.canUndo());
		assertFalse(clip.dirty());
		clip.redo();
		clip.redo();
		assertEquals(two, clip.json());
		assertFalse(clip.canRedo());
		clip.undo();
		clip.length(2);
		assertFalse(clip.canRedo());
	}

	@Test
	void eulerKeepsTheOrientation() {
		Random random = new Random(7);
		for (int i = 0; i < 5000; i++) {
			Vector3f current = angles(random, 360);
			Quaternionf wanted = new Quaternionf().rotationXYZ(random.nextFloat() * 7, random.nextFloat() * 7, random.nextFloat() * 7);
			if (i % 10 == 0) wanted.rotationZYX(random.nextFloat() * 6, i % 20 == 0 ? (float) Math.PI / 2 : (float) -Math.PI / 2, random.nextFloat() * 6);
			assertSameTurn(wanted, Euler.near(wanted, current, new Vector3f()));
		}
	}

	@Test
	void smallTurnsStayClose() {
		Random random = new Random(11);
		for (int i = 0; i < 5000; i++) {
			Vector3f angles = angles(random, 360);
			if (Math.abs(Math.cos(angles.y)) < 0.17) continue;
			Quaternionf turned = new Quaternionf().rotationAxis(0.01F, new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).normalize())
				.mul(new Quaternionf().rotationZYX(angles.z, angles.y, angles.x));
			Vector3f next = Euler.near(turned, angles, new Vector3f());
			assertSameTurn(turned, next);
			assertTrue(next.distance(angles) < 0.15, angles + " jumped to " + next);
		}
	}

	private static Vector3f angles(Random random, float range) {
		return new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).mul((float) Math.toRadians(range * 2));
	}

	private static void assertSameTurn(Quaternionf wanted, Vector3f angles) {
		float dot = Math.abs(wanted.dot(new Quaternionf().rotationZYX(angles.z, angles.y, angles.x)));
		assertEquals(1, dot, 1e-4, "wrong turn for " + angles);
	}

	@Test
	void draggingAPostOnlyKeyKeepsOnePose() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {"head": {"rotation": {"0": [0, 0, 0], "0.5": {"post": [5, 0, 0], "lerp_mode": "catmullrom"}, "1": [0, 0, 0]}}}}"""));
		clip.set("head", Kind.ROTATION, 0.5F, 10, 0, 0);
		clip.set("head", Kind.ROTATION, 0.5F, 40, 0, 0);
		Animation.Channel head = loaded(clip).bones().get("head").rotation();
		assertEquals(Math.toRadians(40), Math.abs(sample(head, 0.4999F).x), 0.01);
		assertEquals(Math.toRadians(40), Math.abs(sample(head, 0.5F).x), 0.01);
	}

	@Test
	void formulasThatNeedAnEntityDontCrash() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {"head": {"rotation": ["query.life_time * 10", 0, 0]}}}"""));
		assertArrayEquals(new float[3], clip.value("head", Kind.ROTATION, 0.5F));
	}

	@Test
	void clicksDontUseUpUndoSteps() {
		Clip clip = clip();
		for (int i = 0; i < 200; i++) clip.set("head", Kind.POSITION, 0, i + 1, 0, 0);
		clip.startDrag();
		clip.endDrag();
		for (int i = 0; i < 200; i++) clip.undo();
		assertFalse(clip.dirty());
	}

	@Test
	void easingOneKeyLeavesTheOtherSegmentsAlone() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 4, "bones": {"head": {"rotation": {
				"0": [0, 0, 0], "1": {"post": [50, 0, 0], "lerp_mode": "catmullrom"}, "2": [-20, 5, 0], "3": [40, 0, 9], "4": [0, 0, 0]}}}}"""));
		Animation.Channel before = loaded(clip).bones().get("head").rotation();
		assertEquals(Easing.CATMULLROM, clip.easing("head", Kind.ROTATION, 2));
		clip.easing("head", Kind.ROTATION, 1, Easing.EASE_IN_QUAD);
		Animation.Channel after = loaded(clip).bones().get("head").rotation();
		for (float time = 1; time <= 4; time += 0.05F) assertEquals(0, sample(before, time).distance(sample(after, time)), 1e-5, "at " + time);
		assertTrue(sample(before, 0.5F).distance(sample(after, 0.5F)) > 0.01);
		assertEquals(Easing.EASE_IN_QUAD, clip.easing("head", Kind.ROTATION, 1));
		assertEquals(Easing.CATMULLROM, clip.easing("head", Kind.ROTATION, 2));
		assertEquals(Easing.LINEAR, clip.easing("head", Kind.ROTATION, 3));
	}

	@Test
	void easingASplitKeyLeavesTheNextSegmentAlone() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 3, "bones": {"head": {"rotation": {
				"0": [0, 0, 0], "1": {"pre": [10, 0, 0], "post": [10, 0, 0], "lerp_mode": "catmullrom"}, "2": [30, 0, 0], "3": [30, 0, 0]}}}}"""));
		Animation.Channel before = loaded(clip).bones().get("head").rotation();
		clip.easing("head", Kind.ROTATION, 1, Easing.EASE_IN_QUAD);
		Animation.Channel after = loaded(clip).bones().get("head").rotation();
		for (float time = 1; time <= 3; time += 0.05F) assertEquals(0, sample(before, time).distance(sample(after, time)), 1e-5, "at " + time);
	}

	@Test
	void pastedPoseLooksTheSame() {
		Clip from = clip(), to = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {"left_leg": {"rotation": {"0": [30, 0, 0], "1": [60, 0, 0]}}}}"""));
		to.paste(from.pose(0.3F), 0.7F);
		Animation source = loaded(from), pasted = loaded(to);
		assertEquals(0, sample(source.bones().get("right_arm").rotation(), 0.3F).distance(sample(pasted.bones().get("right_arm").rotation(), 0.7F)), 1e-4);
		assertEquals(0, sample(source.bones().get("head").rotation(), 0.3F).distance(sample(pasted.bones().get("head").rotation(), 0.7F)), 1e-4);
		assertEquals(0, sample(pasted.bones().get("left_leg").rotation(), 0.7F).length(), 1e-6);
		assertFalse(pasted.bones().containsKey("body"));
		to.undo();
		assertFalse(to.dirty());
	}

	@Test
	void movingAllKeysIsOneStepOrNothing() {
		Clip clip = clip();
		List<Clip.Track> tracks = List.of(new Clip.Track("right_arm", Kind.ROTATION), new Clip.Track("right_arm", Kind.POSITION));
		assertTrue(clip.move(tracks, 0.5F, 0.6F));
		assertEquals(List.of(0F, 0.6F), clip.times("right_arm", Kind.POSITION));
		assertEquals(List.of(0F, 0.6F, 1F), clip.times("right_arm", Kind.ROTATION));
		// only the rotation has a key at 1
		assertFalse(clip.move(tracks, 0.6F, 1));
		assertEquals(List.of(0F, 0.6F), clip.times("right_arm", Kind.POSITION));
		clip.undo();
		assertFalse(clip.dirty());
	}

	@Test
	void easedKeysAwayFromTheEditKeepTheirSpline() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 5, "bones": {"head": {"rotation": {
				"0": [0, 0, 0], "1": [30, 0, 0], "2": {"vector": [-40, 0, 0], "easing": "none"},
				"3": {"post": [50, 0, 0], "lerp_mode": "catmullrom"}, "4": {"vector": [-20, 5, 0], "easing": "easeOutElastic"}, "5": [0, 0, 0]}}}}"""));
		Animation.Channel before = loaded(clip).bones().get("head").rotation();
		clip.easing("head", Kind.ROTATION, 1, Easing.EASE_IN_QUAD);
		Animation.Channel after = loaded(clip).bones().get("head").rotation();
		for (float time = 1; time <= 5; time += 0.05F) assertEquals(0, sample(before, time).distance(sample(after, time)), 1e-5, "at " + time);
		assertEquals(Easing.CATMULLROM, clip.easing("head", Kind.ROTATION, 3));
	}
}
