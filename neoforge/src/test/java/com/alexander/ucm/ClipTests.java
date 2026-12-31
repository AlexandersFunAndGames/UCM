package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Euler;
import com.alexander.ucm.editor.anim.Rows;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

	@Test
	void valuesUseTheTestValues() {
		Clip clip = new Clip(FILE, "animation.hurt", json("""
			{"bones": {"head": {"rotation": ["q.health * 2", 0, 0]}, "body": {"rotation": ["q.health + q.life_time", 0, 0]}}}"""));
		Map<String, Float> tests = new HashMap<>();
		clip.viewer(null, Map::of, tests);
		assertEquals(0, clip.value("head", Kind.ROTATION, 0)[0]);
		tests.put("health", 5F);
		assertEquals(10, clip.value("head", Kind.ROTATION, 0)[0]);
		assertEquals(0, clip.value("body", Kind.ROTATION, 0)[0], "no entity to read the life time of");
		tests.remove("health");
		assertEquals(0, clip.value("head", Kind.ROTATION, 0)[0]);
	}

	@Test
	void mirroringPutsTheRightArmOnTheLeft() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {
				"right_arm": {"rotation": {"0.5": [-100, 30, 20]}, "position": {"0.5": [-1, 2, -3]}},
				"body": {"rotation": {"0.5": ["math.sin(query.anim_time) * 40", "-(q.health)", 5]}}
			}}"""));
		List<String> bones = List.of("body", "right_arm", "left_arm");
		JsonObject before = clip.json().deepCopy();
		Vector3f right = hand(clip, "right_arm", -5);
		Clip.Mirrored mirrored = clip.mirror(clip.keys(), bones);
		Vector3f left = hand(clip, "left_arm", 5);
		assertArrayEquals(new float[] {-right.x, right.y, right.z}, new float[] {left.x, left.y, left.z}, 1e-4F);
		assertEquals(List.of(), clip.times("right_arm", Kind.ROTATION));
		assertEquals(0, mirrored.formulas());
		String[] body = clip.formulas("body", Kind.ROTATION, 0.5F);
		assertEquals("math.sin(query.anim_time) * 40", body[0]);
		assertEquals("q.health", body[1]);
		loaded(clip);
		clip.mirror(mirrored.keys(), bones);
		for (String bone : List.of("right_arm", "body")) {
			for (Kind kind : Kind.values()) assertArrayEquals(new Clip(FILE, "animation.swing", before).value(bone, kind, 0.5F), clip.value(bone, kind, 0.5F));
		}
		clip.undo();
		clip.undo();
		assertEquals(before, clip.json());
	}

	@Test
	void mirroringKeepsAKeySmoothedByTheOneBeforeIt() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {"right_arm": {"rotation": {"0": {"post": [0, 0, 0], "lerp_mode": "catmullrom"}, "0.5": [-90, 0, 0]}}}}"""));
		clip.mirror(List.of(new Clip.Key(new Clip.Track("right_arm", Kind.ROTATION), 0.5F)), List.of("right_arm", "left_arm"));
		assertEquals(Easing.CATMULLROM, clip.easing("left_arm", Kind.ROTATION, 0.5F));
	}

	@Test
	void mirroringAPoseLeavesTheItem() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {"right_arm": {"rotation": [-90, 10, 0]}, "right_item": {"rotation": [0, 45, 0]}}}"""));
		clip.mirrorPose(0, List.of("right_arm", "left_arm", "right_item", "left_item"), Set.of("right_item", "left_item"));
		assertArrayEquals(new float[] {-90, -10, 0}, clip.value("left_arm", Kind.ROTATION, 0));
		assertArrayEquals(new float[] {0, 0, 0}, clip.value("right_arm", Kind.ROTATION, 0));
		assertArrayEquals(new float[] {0, 45, 0}, clip.value("right_item", Kind.ROTATION, 0));
		clip.undo();
		assertEquals(List.of(), clip.times("left_arm", Kind.ROTATION));
	}

	@Test
	void stickingTakesTheNearestWithinReach() {
		List<Float> targets = List.of(0.2F, 0.5F, 0.56F);
		assertEquals(0.56F, Clip.stick(0.54F, 0.05F, targets));
		assertEquals(0.2F, Clip.stick(0.18F, 0.05F, targets));
		assertTrue(Float.isNaN(Clip.stick(0.35F, 0.05F, targets)), "nothing near");
		assertTrue(Float.isNaN(Clip.stick(0.501F, 0, targets)), "free");
	}

	@Test
	void rowsPasteIntoAShorterAnimation() {
		Rows from = new Rows(FILE, "animation.swing", json("""
			{"movement": [{"from": 0.2, "to": 1.2, "keyframes": {"0.7": [1, 0, 0], "1.2": [2, 0, 0]}}]}"""), 2);
		Rows into = new Rows(FILE, "animation.short", new JsonObject(), 0.5F);
		Rows.Spot pasted = into.paste(from.copied(from.rows().getFirst().spot()), 0.3F);
		assertEquals(0, into.row(pasted).from());
		assertEquals(0.5F, into.row(pasted).to());
		assertEquals(List.of(0.25F, 0.5F), into.row(pasted).keys());
		into.undo();
		assertEquals(List.of(), into.rows());
	}

	// the hand of an arm in model space, pivot and offsets the way the model applies them
	private static Vector3f hand(Clip clip, String bone, float pivot) {
		Animation.Bone keys = loaded(clip).bones().get(bone);
		Vector3f rotation = sample(keys.rotation(), 0.5F), position = sample(keys.position(), 0.5F);
		return new Vector3f(Math.signum(pivot), 10, 0).rotate(new Quaternionf().rotationZYX(rotation.z, rotation.y, rotation.x))
			.add(position).add(pivot, 2, 0);
	}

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

	private static Clip.Key key(String bone, Kind kind, float time) {
		return new Clip.Key(new Clip.Track(bone, kind), time);
	}

	private static JsonElement bone(Clip clip, String name) {
		return clip.json().getAsJsonObject("bones").get(name);
	}

	@Test
	void settingAValueOnlyTouchesThatChannel() {
		Clip clip = clip();
		JsonObject before = clip.json().deepCopy();
		clip.set("right_arm", Kind.ROTATION, 0.25F, 30, 60, -45);
		clip.set("right_arm", Kind.ROTATION, 0.5F, -80, 0, 0);
		assertEquals(List.of(0F, 0.25F, 0.5F, 1F), clip.times("right_arm", Kind.ROTATION));
		Vector3f at = sample(loaded(clip).bones().get("right_arm").rotation(), 0.25F);
		assertEquals(Math.toRadians(30), at.x, 1e-4);
		assertEquals(Math.toRadians(60), at.y, 1e-4);
		assertEquals(Math.toRadians(-45), at.z, 1e-4);
		assertEquals(Easing.EASE_IN_QUAD, clip.easing("right_arm", Kind.ROTATION, 0.5F));
		assertEquals(before.getAsJsonObject("bones").getAsJsonObject("right_arm").get("position"),
			bone(clip, "right_arm").getAsJsonObject().get("position"));
		assertEquals(before.getAsJsonObject("bones").get("head"), bone(clip, "head"));
		assertEquals(before.getAsJsonObject("bones").get("body"), bone(clip, "body"));
	}

	@Test
	void valuesComeBackInFileUnits() {
		Clip clip = clip();
		clip.set("left_arm", Kind.POSITION, 0.5F, 1, 2, 3);
		assertEquals(-2, sample(loaded(clip).bones().get("left_arm").position(), 0.5F).y, 1e-4);
		assertArrayEquals(new float[] {1, 2, 3}, clip.value("left_arm", Kind.POSITION, 0.5F), 1e-4F);
		assertArrayEquals(new float[] {0, 0, 0}, clip.value("right_leg", Kind.ROTATION, 0.5F), 0);
		assertArrayEquals(new float[] {1, 1, 1}, clip.value("right_leg", Kind.SCALE, 0.5F), 0);
		assertArrayEquals(new float[] {1.5F, 1.5F, 1.5F}, clip.value("head", Kind.SCALE, 0.5F), 0);
	}

	@Test
	void aStaticPoseBecomesKeys() {
		Clip clip = clip();
		clip.set("head", Kind.ROTATION, 0.5F, 40, 0, 0);
		Animation.Channel head = loaded(clip).bones().get("head").rotation();
		assertEquals(Math.toRadians(10), sample(head, 0).x, 1e-4);
		assertEquals(Math.toRadians(40), sample(head, 0.5F).x, 1e-4);
	}

	@Test
	void splitKeysKeepTheirFirstHalf() {
		Clip clip = clip();
		clip.set("right_arm", Kind.POSITION, 0.5F, 7, 8, 9);
		JsonObject key = bone(clip, "right_arm").getAsJsonObject().getAsJsonObject("position").getAsJsonObject("0.5");
		assertEquals(JsonParser.parseString("[1, 2, 3]"), key.get("pre"));
		assertEquals(7, sample(loaded(clip).bones().get("right_arm").position(), 0.5F).x, 1e-4);
	}

	@Test
	void aFormulaStaysOnItsAxis() {
		Clip clip = clip();
		String formula = "10 * math.sin(q.anim_time * 360)";
		assertNull(clip.type("right_arm", Kind.ROTATION, 0.5F, 1, formula, Set.of()));
		JsonObject key = bone(clip, "right_arm").getAsJsonObject().getAsJsonObject("rotation").getAsJsonObject("0.5");
		assertEquals(JsonParser.parseString("[-90, \"" + formula + "\", 0]"), key.get("vector"));
		assertEquals(formula, clip.formulas("right_arm", Kind.ROTATION, 0.5F)[1]);
		JsonObject before = clip.json().deepCopy();
		assertNotNull(clip.type("right_arm", Kind.ROTATION, 0.5F, 0, "q.nothing", Set.of()));
		assertEquals(before, clip.json());
	}

	@Test
	void sharedAndSplitKeysTakeOneAxis() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {
				"head": {"scale": "1 + q.anim_time"},
				"right_arm": {"position": {"0.5": {"pre": [1, 2, 3], "post": ["q.anim_time", 5, 6]}}}
			}}"""));
		assertNull(clip.type("head", Kind.SCALE, 0, 1, "2", Set.of()));
		assertNull(clip.type("right_arm", Kind.POSITION, 0.5F, 2, "7", Set.of()));
		assertEquals(json("""
			{"scale": {"0": ["1 + q.anim_time", 2, "1 + q.anim_time"]}}"""), bone(clip, "head"));
		assertEquals(json("""
			{"position": {"0.5": {"pre": [1, 2, 3], "post": ["q.anim_time", 5, 7]}}}"""), bone(clip, "right_arm"));
	}

	@Test
	void keysMoveAndDelete() {
		Clip clip = clip();
		assertEquals(List.of(key("right_arm", Kind.ROTATION, 0.3F)), clip.move(List.of(key("right_arm", Kind.ROTATION, 0.5F)), List.of(0.3F)));
		assertEquals(List.of(0F, 0.3F, 1F), clip.times("right_arm", Kind.ROTATION));
		assertEquals(Easing.EASE_IN_QUAD, clip.easing("right_arm", Kind.ROTATION, 0.3F));
		assertEquals(List.of(), clip.move(List.of(key("right_arm", Kind.ROTATION, 0.3F)), List.of(1F)));
		clip.delete(List.of(key("right_arm", Kind.ROTATION, 0.3F)));
		assertEquals(List.of(0F, 1F), clip.times("right_arm", Kind.ROTATION));
		clip.delete(List.of(key("head", Kind.ROTATION, 0)));
		clip.delete(List.of(key("head", Kind.SCALE, 0)));
		assertNull(bone(clip, "head"));
		loaded(clip);
	}

	@Test
	void lengthStaysPutWhenTheFileHasNone() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"bones": {"head": {"rotation": {"0": [0, 0, 0], "0.8": [10, 0, 0]}}}}"""));
		clip.delete(List.of(key("head", Kind.ROTATION, 0.8F)));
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
			// near 90 degrees of y the other two axes swap
			if (Math.abs(Math.cos(angles.y)) < 0.17) continue;
			Quaternionf turned = new Quaternionf().rotationAxis(0.01F,
				new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).normalize())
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
			{"animation_length": 1, "bones": {"head": {"rotation": {"0": [0, 0, 0], "0.5": {"post": [5, 0, 0], "lerp_mode": "catmullrom"},
				"1": [0, 0, 0]}}}}"""));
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
		to.undo();
		assertFalse(to.dirty());
	}

	@Test
	void movingAllKeysIsOneStepOrNothing() {
		Clip clip = clip();
		List<Clip.Key> moved = clip.move(List.of(key("right_arm", Kind.ROTATION, 0.5F), key("right_arm", Kind.POSITION, 0.5F)), List.of(0.6F, 0.6F));
		assertEquals(List.of(0F, 0.6F), clip.times("right_arm", Kind.POSITION));
		assertEquals(List.of(0F, 0.6F, 1F), clip.times("right_arm", Kind.ROTATION));
		assertEquals(List.of(), clip.move(moved, List.of(1F, 1F)));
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
		// 2 is before a catmullrom key, "none" doesn't turn that off
		assertEquals(Easing.CATMULLROM, clip.easing("head", Kind.ROTATION, 3));
	}

	@Test
	void onlyNewMobAnimationsReplaceThePose() {
		Clip mob = Clip.emptyForMob(FILE, "animation.slam");
		assertTrue(mob.animation().override());
		assertFalse(Clip.empty(FILE, "animation.slam").animation().override());
		mob.override(false);
		assertFalse(mob.animation().override() || mob.json().getAsJsonObject().has("override_previous_animation"));
		mob.undo();
		assertTrue(mob.animation().override());
	}

	@Test
	void bonePoseModesAreOneUndoStepEach() {
		Rows rows = new Rows(FILE, "animation.slam", new JsonObject(), 1);
		rows.pose("head", "add");
		assertEquals(json("{\"poses\": {\"head\": \"add\"}}"), rows.json());
		assertEquals(Map.of("head", false), rows.poses());
		rows.pose("head", null);
		assertEquals(new JsonObject(), rows.json());
		assertTrue(rows.poses().isEmpty());
		rows.undo();
		assertEquals(Map.of("head", false), rows.poses());
		rows.undo();
		assertTrue(rows.poses().isEmpty() && !rows.canUndo());
	}

	@Test
	void copiedKeysKeepTheirEasing() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 2, "bones": {
				"right_arm": {"rotation": {
					"0": [0, 0, 0], "0.5": {"vector": [-90, 10, 0], "easing": "easeInBack", "easingArgs": [3]},
						"1.0": {"post": [0, 0, 0], "lerp_mode": "catmullrom"}, "2.0": [5, 0, 0]
				}},
				"head": {"rotation": {"0": [0, 0, 0], "0.5": {"vector": [20, 0, 0], "lerp_mode": "step"}, "1.0": [40, 0, 0]}}
			}}"""));
		clip.paste(clip.pose(0.5F), 1.5F);
		assertEquals(Easing.byName("easeInBack"), clip.easing("right_arm", Kind.ROTATION, 1.5F));
		assertEquals(3, clip.easingArg("right_arm", Kind.ROTATION, 1.5F));
		assertArrayEquals(new float[] {-90, 10, 0}, clip.value("right_arm", Kind.ROTATION, 1.5F), 0.001F);
		assertEquals("step",
			clip.json().getAsJsonObject("bones").getAsJsonObject("head")
			.getAsJsonObject("rotation").getAsJsonObject("1.5").get("lerp_mode").getAsString());

		clip.paste(clip.pose(0), 0.5F);
		assertEquals(Easing.LINEAR, clip.easing("right_arm", Kind.ROTATION, 0.5F));
		clip.paste(clip.pose(0), 1.5F);
		assertEquals(Easing.LINEAR, clip.easing("right_arm", Kind.ROTATION, 1.5F));
		assertEquals(Easing.CATMULLROM, clip.easing("right_arm", Kind.ROTATION, 1));
		clip.undo();
		clip.undo();
		assertEquals(Easing.byName("easeInBack"), clip.easing("right_arm", Kind.ROTATION, 0.5F));

		clip.paste(clip.pose(0.25F), 0.5F);
		assertEquals(Easing.byName("easeInBack"), clip.easing("right_arm", Kind.ROTATION, 0.5F));
	}

	@Test
	void resetTakesEveryKeyOfTheBoneToRest() {
		Clip clip = clip();
		clip.reset(List.of(key("right_arm", Kind.ROTATION, 0.5F), key("right_arm", Kind.POSITION, 0.5F)));
		Animation.Channel position = loaded(clip).bones().get("right_arm").position();
		for (float time = 0; time <= 1; time += 0.05F) assertEquals(0, sample(position, time).length(), 1e-6, "at " + time);
		assertArrayEquals(new float[3], clip.value("right_arm", Kind.ROTATION, 0.5F));
		assertEquals(Easing.EASE_IN_QUAD, clip.easing("right_arm", Kind.ROTATION, 0.5F));
	}

	@Test
	void keysMoveOverEachOther() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 2, "bones": {
				"head": {"rotation": {"0": [0, 0, 0], "0.5": [10, 0, 0], "1.0": {"vector": [20, 0, 0], "easing": "easeOutQuad"}, "2.0": [0, 0, 0]}},
				"body": {"position": {"0.75": [1, 0, 0]}}
			}}"""));
		List<Clip.Key> keys = List.of(key("head", Kind.ROTATION, 0.5F), key("head", Kind.ROTATION, 1), key("body", Kind.POSITION, 0.75F));
		List<Clip.Key> moved = clip.move(keys, List.of(1F, 1.5F, 1.25F));
		assertEquals(List.of(key("head", Kind.ROTATION, 1), key("head", Kind.ROTATION, 1.5F), key("body", Kind.POSITION, 1.25F)), moved);
		assertEquals(List.of(0F, 1F, 1.5F, 2F), clip.times("head", Kind.ROTATION));
		assertEquals(10, clip.value("head", Kind.ROTATION, 1)[0], 1e-3);
		assertEquals(Easing.EASE_OUT_QUAD, clip.easing("head", Kind.ROTATION, 1.5F));
		assertEquals(List.of(), clip.move(moved, List.of(1.5F, 2F, 1.75F)));
		assertEquals(List.of(1.25F), clip.times("body", Kind.POSITION));
		assertEquals(List.of(), clip.move(List.of(key("head", Kind.ROTATION, 0.7F)), List.of(0.8F)));
		clip.undo();
		assertFalse(clip.dirty() || clip.canUndo());
	}

	@Test
	void copiedKeysPasteWithTheirDistance() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {
				"head": {"rotation": {"0.2": [5, 0, 0], "0.5": {"vector": [10, 0, 0], "easing": "easeInBack", "easingArgs": [3]}}},
				"body": {"position": {"0.3": {"vector": [1, 0, 0], "lerp_mode": "step"}}}
			}}"""));
		List<Clip.Key> pasted = clip.pasteKeys(clip.copyKeys(clip.keys()), null, 0.8F);
		assertEquals(3, pasted.size());
		assertEquals(List.of(0.2F, 0.5F, 0.8F, 1.1F), clip.times("head", Kind.ROTATION));
		assertEquals(List.of(0.3F, 0.9F), clip.times("body", Kind.POSITION));
		assertEquals(Easing.EASE_IN_BACK, clip.easing("head", Kind.ROTATION, 1.1F));
		assertEquals(3, clip.easingArg("head", Kind.ROTATION, 1.1F));
		assertTrue(clip.holds("body", Kind.POSITION, 0.9F));
		assertEquals(1.1F, loaded(clip).length(), 1e-4);
		clip.undo();
		assertFalse(clip.dirty() || clip.canUndo());
	}

	@Test
	void pastingFromAnotherMobAddsNoBonesThisOneLacks() {
		Clip from = clip(), to = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 1, "bones": {"tail": {"rotation": {"0": [30, 0, 0]}}}}"""));
		Set<String> model = Set.of("tail", "head"), leftOut = new HashSet<>();
		to.paste(to.fitting(from.pose(0.3F), Clip.Track::bone, model, leftOut), 0.5F);
		to.pasteKeys(to.fitting(from.copyKeys(from.keys()), key -> key.track().bone(), model, leftOut), null, 0.7F);
		assertEquals(model, loaded(to).bones().keySet());
		assertTrue(leftOut.contains("right_arm"));
		assertFalse(leftOut.contains("head"));
	}

	@Test
	void keysOfOneBonePasteOntoThePickedOne() {
		Clip clip = clip();
		clip.pasteKeys(clip.copyKeys(List.of(key("right_arm", Kind.ROTATION, 0.5F))), "left_arm", 0.25F);
		assertEquals(List.of(0.25F), clip.times("left_arm", Kind.ROTATION));
		assertEquals(-90, clip.value("left_arm", Kind.ROTATION, 0.25F)[0], 1e-3);
		assertEquals(List.of(0F, 0.5F, 1F), clip.times("right_arm", Kind.ROTATION));
	}

	@Test
	void editingSeveralKeysIsOneStep() {
		Clip clip = clip();
		assertEquals(9, clip.keys().size());
		List<Clip.Key> keys = List.of(key("right_arm", Kind.ROTATION, 1), key("right_arm", Kind.ROTATION, 0.5F), key("right_arm", Kind.POSITION, 0.5F));
		clip.easing(keys, Easing.STEP);
		for (Clip.Key key : keys) assertEquals(Easing.STEP, clip.easing("right_arm", key.track().kind(), key.time()));
		clip.undo();
		clip.reset(keys);
		assertArrayEquals(new float[3], clip.value("right_arm", Kind.ROTATION, 0.5F));
		assertArrayEquals(new float[3], clip.value("right_arm", Kind.POSITION, 0.5F));
		clip.undo();
		clip.delete(keys);
		assertEquals(List.of(0F), clip.times("right_arm", Kind.ROTATION));
		clip.undo();
		assertFalse(clip.dirty() || clip.canUndo());
	}

	@Test
	void severalSmoothKeysCanAllTurnLinear() {
		Clip clip = new Clip(FILE, "animation.swing", json("""
			{"animation_length": 2, "bones": {"head": {"rotation": {
				"0": {"post": [0, 0, 0], "lerp_mode": "catmullrom"}, "1": {"post": [30, 0, 0], "lerp_mode": "catmullrom"},
					"2": {"post": [10, 0, 0], "lerp_mode": "catmullrom"}}}}}"""));
		List<Clip.Key> keys = new ArrayList<>(clip.keys());
		Collections.reverse(keys);
		clip.easing(keys, Easing.LINEAR);
		for (Clip.Key key : keys) assertEquals(Easing.LINEAR, clip.easing("head", Kind.ROTATION, key.time()));
		assertEquals(15, clip.value("head", Kind.ROTATION, 0.5F)[0], 1e-3);
	}

	@Test
	void aSavedClipStillUndoesUntilItsFileChanges() {
		Clip clip = clip();
		clip.set(Map.of(key("head", Kind.ROTATION, 0), new Vector3f(20, 0, 0)));
		clip.saved(clip.json().deepCopy());
		assertTrue(clip.hasHistory());
		assertFalse(clip.outdated(json(clip.json().toString())));
		assertTrue(clip.outdated(json(SWING)));
		assertTrue(clip.outdated(null));
		clip.undo();
		assertEquals(json(SWING), clip.json());
		assertTrue(clip.dirty());
		// unsaved work counts as current, saving asks about it
		assertFalse(clip.outdated(null));
	}
}
