package com.alexander.ucm;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Hinge;
import com.alexander.ucm.editor.anim.Hinge.Joint;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HingeTests {
	private static final Vector3f HIPS = new Vector3f(0, 12, 0);
	// a mob renderer flips the model and scales it down
	private static final Matrix4f MODEL = new Matrix4f().scale(-0.9375F, -0.9375F, 0.9375F).translate(0, -1.5F, 0);
	private static final Map<String, Vector3f> RESTS = Map.of("body", new Vector3f(), "head", new Vector3f(), "right_arm", new Vector3f(-5, 2, 0),
		"strap", new Vector3f(3, 4, -1));

	private final Clip clip = Clip.emptyForMob(ResourceLocation.parse("test:hinge"), "lean");
	private final Hinge hinge = new Hinge(clip, "body", HIPS, List.of("head", "right_arm", "strap"), List.of(), this::pose, new HashMap<>());
	// face sits two levels under the body
	private final Hinge holding = new Hinge(clip, "body", HIPS, List.of(), List.of("face"), this::pose, new HashMap<>());
	private float swing;

	private Map<String, Joint> pose(float time) {
		Map<String, Joint> joints = new HashMap<>();
		RESTS.forEach((bone, rest) -> {
			float[] moved = clip.value(bone, Kind.POSITION, time), turned = clip.value(bone, Kind.ROTATION, time);
			Vector3f restTurn = bone.equals("right_arm") ? new Vector3f(-0.75F + swing * Mth.sin(time * 6), 0, 0) : new Vector3f();
			Matrix4f parent = bone.equals("strap") ? new Matrix4f(MODEL).translate(0.2F, 0, 0.1F).rotateZYX(0.4F, -0.3F, 0.9F).scale(1.5F) : MODEL;
			joints.put(bone, new Joint(parent, rest, restTurn, new Vector3f(moved[0], -moved[1], moved[2]).add(rest),
				new Vector3f(turned).mul(Mth.DEG_TO_RAD).add(restTurn)));
		});
		child(joints, "neck", "body", new Vector3f(0, -2, 0), time);
		child(joints, "face", "neck", new Vector3f(0, -4, 1), time);
		return joints;
	}

	private void child(Map<String, Joint> joints, String bone, String above, Vector3f rest, float time) {
		Joint up = joints.get(above);
		Matrix4f parent = new Matrix4f(up.parent()).translate(new Vector3f(up.position()).div(16)).rotateZYX(up.rotation().z, up.rotation().y,
			up.rotation().x);
		float[] moved = clip.value(bone, Kind.POSITION, time), turned = clip.value(bone, Kind.ROTATION, time);
		joints.put(bone, new Joint(parent, rest, new Vector3f(), new Vector3f(moved[0], -moved[1], moved[2]).add(rest),
			new Vector3f(turned).mul(Mth.DEG_TO_RAD)));
	}

	private void turn(float time, float x, float y, float z) {
		hinge.set(pose(time), Kind.ROTATION, time, new Vector3f(x, y, z));
	}

	private Vector3f hips(float time) {
		return matrix("body", time).transformPosition(new Vector3f(HIPS).div(16)).mul(16 / 0.9375F);
	}

	private Matrix4f matrix(String bone, float time) {
		Joint joint = pose(time).get(bone);
		return new Matrix4f(joint.parent()).translate(new Vector3f(joint.position()).div(16)).rotateZYX(joint.rotation().z, joint.rotation().y,
			joint.rotation().x);
	}

	private void assertAlong(Map<String, Matrix4f> before, float time, float most) {
		before.forEach((bone, was) -> {
			Matrix4f now = matrix("body", time).invert().mul(matrix(bone, time));
			assertEquals(0, now.getTranslation(new Vector3f()).distance(was.getTranslation(new Vector3f())) * 16, most, bone + " moved at " + time);
			Quaternionf off = was.getUnnormalizedRotation(new Quaternionf()).conjugate().mul(now.getUnnormalizedRotation(new Quaternionf()));
			assertEquals(0, Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(off.w)))), 1, bone + " turned at " + time);
		});
	}

	private Map<String, Matrix4f> along(float time) {
		Map<String, Matrix4f> along = new HashMap<>();
		for (String bone : hinge.along()) along.put(bone, matrix("body", time).invert().mul(matrix(bone, time)));
		return along;
	}

	@Test
	void turnsAroundThePointAndTakesTheOthersAlong() {
		JsonObject before = clip.json().deepCopy();
		Vector3f hips = hips(0);
		Map<String, Matrix4f> along = along(0);
		for (Vector3f to : List.of(new Vector3f(50, 0, 0), new Vector3f(50, 30, -20), new Vector3f(-80, 100, 10), new Vector3f(270, 0, 0))) {
			turn(0, to.x, to.y, to.z);
			assertEquals(0, hips(0).distance(hips), 0.05);
			assertAlong(along, 0, 0.05F);
			assertEquals(to.x, clip.value("body", Kind.ROTATION, 0)[0], 0.001);
		}
		assertEquals(270, clip.value("head", Kind.ROTATION, 0)[0], 1, "the head takes the same way around");
		hinge.set(pose(0), Kind.POSITION, 0, new Vector3f(3, -4, 5));
		assertAlong(along, 0, 0.05F);
		for (int i = 0; i < 5; i++) clip.undo();
		assertEquals(before, clip.json());
	}

	@Test
	void theKeysAroundStayAsTheyWere() {
		clip.set("body", Kind.ROTATION, 0, 0, 0, 0);
		clip.set("body", Kind.ROTATION, 1, 10, 0, 0);
		clip.set("head", Kind.ROTATION, 0.25F, 0, 20, 0);
		Map<String, Matrix4f> start = Map.of("body", matrix("body", 0), "head", matrix("head", 0), "strap", matrix("strap", 0)),
			end = Map.of("body", matrix("body", 1), "head", matrix("head", 1), "strap", matrix("strap", 1));
		turn(0.5F, 60, 0, 0);
		start.forEach((bone, was) -> assertTrue(matrix(bone, 0).equals(was, 1e-3F), bone));
		end.forEach((bone, was) -> assertTrue(matrix(bone, 1).equals(was, 1e-3F), bone));
	}

	@Test
	void bakedKeysKeepThePointAndTheOthersInPlace() {
		for (Easing easing : List.of(Easing.LINEAR, Easing.EASE_IN_OUT_CUBIC)) {
			while (clip.canUndo()) clip.undo();
			turn(0, 0, 0, 0);
			turn(0.5F, 80, 15, 0);
			turn(1, -20, 0, 30);
			clip.easing("body", Kind.ROTATION, 0.5F, easing);
			clip.easing("body", Kind.ROTATION, 1, easing);
			Vector3f hips = hips(0);
			Map<String, Matrix4f> along = along(0);
			List<Float> turns = clip.times("body", Kind.ROTATION);
			JsonObject before = clip.json().deepCopy();
			assertTrue(hips(0.25F).distance(hips) > 0.5, "nothing to bake");

			assertNull(hinge.bake(List.of(0F, 0.5F, 1F)));
			for (float time = 0; time <= 1; time += 0.01F) {
				assertEquals(0, hips(time).distance(hips), 0.2, easing + " at " + time);
				assertAlong(along, time, 0.2F);
			}
			assertEquals(turns, clip.times("body", Kind.ROTATION));
			assertEquals(easing, clip.easing("body", Kind.ROTATION, 0.5F));
			JsonObject baked = clip.json().deepCopy();
			hinge.bake(hinge.times());
			assertEquals(baked, clip.json(), "baked twice");
			clip.undo();
			assertEquals(before, clip.json());
		}
	}

	@Test
	void bakingAgainFollowsAChange() {
		swing = 0.3F;
		turn(0, 0, 0, 0);
		turn(0.5F, 80, 0, 0);
		clip.set("head", Kind.ROTATION, 0.2F, 40, 30, 0);
		Vector3f hips = hips(0);
		assertNull(hinge.bake(hinge.times()));
		int keys = clip.keys().size();
		turn(0.5F, 40, 0, 0);
		assertEquals(List.of(0F, 0.5F), hinge.times());
		assertNull(hinge.bake(hinge.times()));
		for (float time = 0; time <= 0.5F; time += 0.01F) assertEquals(0, hips(time).distance(hips), 0.2, "at " + time);
		assertTrue(clip.keys().size() <= keys, "old keys are still there");
		assertEquals(40, clip.value("head", Kind.ROTATION, 0.2F)[0], 12, "the head's own key came back first");
	}

	private void assertHeld(Matrix4f was, float time, float most) {
		Matrix4f now = matrix("face", time);
		assertEquals(0, now.getTranslation(new Vector3f()).distance(was.getTranslation(new Vector3f())), most, "moved at " + time);
		Quaternionf off = was.getUnnormalizedRotation(new Quaternionf()).conjugate().mul(now.getUnnormalizedRotation(new Quaternionf()));
		assertEquals(0, Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(off.w)))), 1, "turned at " + time);
	}

	@Test
	void aStillBoneStaysWhereItWas() {
		Matrix4f face = matrix("face", 0), body = matrix("body", 0);
		for (Vector3f to : List.of(new Vector3f(50, 0, 0), new Vector3f(-80, 100, 10), new Vector3f(270, 0, 0))) {
			holding.set(pose(0), Kind.ROTATION, 0, to);
			assertFalse(matrix("body", 0).equals(body, 1e-3F), "the body turned");
			assertHeld(face, 0, 1e-3F);
		}
		holding.set(pose(0), Kind.POSITION, 0, new Vector3f(3, -4, 5));
		assertHeld(face, 0, 1e-3F);

		while (clip.canUndo()) clip.undo();
		holding.set(pose(0), Kind.ROTATION, 0, new Vector3f());
		holding.set(pose(0.5F), Kind.ROTATION, 0.5F, new Vector3f(80, 15, 0));
		holding.set(pose(1), Kind.ROTATION, 1, new Vector3f(-20, 0, 30));
		assertNull(holding.bake(holding.times()));
		for (float time = 0; time <= 1; time += 0.01F) assertHeld(face, time, 0.2F / 16);
	}

	@Test
	void aBoneInBetweenStillCarriesTheStillBone() {
		clip.set("neck", Kind.ROTATION, 0, 0, 0, 0);
		clip.set("neck", Kind.ROTATION, 0.5F, 60, 0, 0);
		clip.set("neck", Kind.ROTATION, 1, 0, 0, 0);
		List<Matrix4f> nod = new ArrayList<>();
		for (int i = 0; i <= 20; i++) nod.add(matrix("face", i / 20F));
		holding.set(pose(0), Kind.ROTATION, 0, new Vector3f());
		holding.set(pose(1), Kind.ROTATION, 1, new Vector3f(80, 15, 0));
		assertNull(holding.bake(holding.times()));
		for (int i = 0; i <= 20; i++) assertHeld(nod.get(i), i / 20F, 0.2F / 16);
	}

	@Test
	void theKeysAroundAStillBoneStayAsTheyWere() {
		clip.set("body", Kind.ROTATION, 0, 0, 0, 0);
		clip.set("body", Kind.ROTATION, 1, 10, 0, 0);
		clip.set("face", Kind.ROTATION, 0.25F, 0, 20, 0);
		Matrix4f start = matrix("face", 0), end = matrix("face", 1);
		holding.set(pose(0.5F), Kind.ROTATION, 0.5F, new Vector3f(60, 0, 0));
		assertTrue(matrix("face", 0).equals(start, 1e-3F));
		assertTrue(matrix("face", 1).equals(end, 1e-3F));
	}

	@Test
	void stepsStayAsTheyAre() {
		turn(0, 0, 0, 0);
		turn(0.5F, 80, 0, 0);
		clip.easing("head", Kind.ROTATION, 0.5F, Easing.STEP);
		JsonObject before = clip.json().deepCopy();
		assertEquals("step", hinge.bake(hinge.times()));
		assertEquals(before, clip.json());
	}
}
