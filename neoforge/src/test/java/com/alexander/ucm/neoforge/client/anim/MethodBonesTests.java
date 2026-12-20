package com.alexander.ucm.neoforge.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import mod.azure.azurelib.common.model.AzBakedModel;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.model.AzBoneMetadata;
import mod.azure.azurelib.common.util.client.RenderUtils;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MethodBonesTests {
	// same methods as geckolib's GeoBone and BoneSnapshot, setters mark the bone like GeoBone
	public static class FakeBone {
		private final String name;
		private final List<FakeBone> children = new ArrayList<>();
		private final Snapshot initial = new Snapshot();
		private float rotX, rotY, rotZ, posX, posY, posZ, scaleX = 1, scaleY = 1, scaleZ = 1;
		private boolean rotationChanged, positionChanged, scaleChanged;

		FakeBone(String name) {
			this.name = name;
		}

		public String getName() { return name; }
		public List<FakeBone> getChildBones() { return children; }
		public Snapshot getInitialSnapshot() { return initial; }
		public float getRotX() { return rotX; }
		public float getRotY() { return rotY; }
		public float getRotZ() { return rotZ; }
		public float getPosX() { return posX; }
		public float getPosY() { return posY; }
		public float getPosZ() { return posZ; }
		public float getScaleX() { return scaleX; }
		public float getScaleY() { return scaleY; }
		public float getScaleZ() { return scaleZ; }
		public void setRotX(float v) { rotX = v; rotationChanged = true; }
		public void setRotY(float v) { rotY = v; rotationChanged = true; }
		public void setRotZ(float v) { rotZ = v; rotationChanged = true; }
		public void setPosX(float v) { posX = v; positionChanged = true; }
		public void setPosY(float v) { posY = v; positionChanged = true; }
		public void setPosZ(float v) { posZ = v; positionChanged = true; }
		public void setScaleX(float v) { scaleX = v; scaleChanged = true; }
		public void setScaleY(float v) { scaleY = v; scaleChanged = true; }
		public void setScaleZ(float v) { scaleZ = v; scaleChanged = true; }
		public boolean hasRotationChanged() { return rotationChanged; }
		public boolean hasPositionChanged() { return positionChanged; }
		public boolean hasScaleChanged() { return scaleChanged; }
		public void markRotationAsChanged() { rotationChanged = true; }
		public void markPositionAsChanged() { positionChanged = true; }
		public void markScaleAsChanged() { scaleChanged = true; }
		public void resetStateChanges() { rotationChanged = positionChanged = scaleChanged = false; }
	}

	public static class Snapshot {
		public float getRotX() { return 0.1F; }
		public float getRotY() { return 0; }
		public float getRotZ() { return 0; }
	}

	public static class FakeModel {
		private final List<FakeBone> roots = new ArrayList<>();

		public List<FakeBone> topLevelBones() { return roots; }
	}

	// geckolib wants rad(-30) + initial rotation and position 2 from blockbench [30, 0, 0] and [0, 2, 0]
	@Test
	void geckolibAxes() {
		FakeBone head = new FakeBone("head");
		head.rotX = 0.3F;
		head.posY = 1;
		Bone bone = bone(head);
		bone.save();
		float rad = 30 * Mth.DEG_TO_RAD;

		bone.blend(Bone.ROTATION, rad, 0, 0, 1);
		bone.blend(Bone.POSITION, 0, -2, 0, 1);
		assertEquals(0.1F - rad, head.rotX, 1e-6);
		assertEquals(2, head.posY, 1e-6);

		bone.restore();
		bone.add(Bone.ROTATION, rad, 0, 0);
		bone.add(Bone.POSITION, 0, -2, 0);
		bone.add(Bone.SCALE, 0.5F, 0, 0);
		assertEquals(0.3F - rad, head.rotX, 1e-6);
		assertEquals(3, head.posY, 1e-6);
		assertEquals(1.5F, head.scaleX, 1e-6);
	}

	// azurelib also wants rad(-x) rad(-y) rad(z) on the initial rotation, position is absolute
	@Test
	void azurelibAxes() {
		AzBone head = new AzBone(new AzBoneMetadata(false, 0.0, false, "head", null, false));
		head.setRotX(0.1F);
		head.saveInitialSnapshot();
		head.setRotX(0.3F);
		head.setPosY(1);
		head.resetStateChanges();
		Bone bone = new MethodBones().bones(new AzBakedModel(List.of(head))).get("head");
		bone.save();
		float rad = 30 * Mth.DEG_TO_RAD;

		bone.blend(Bone.ROTATION, rad, 0, 0, 1);
		bone.blend(Bone.POSITION, 0, -2, 0, 1);
		assertEquals(0.1F - rad, head.getRotX(), 1e-6);
		assertEquals(2, head.getPosY(), 1e-6);

		bone.restore();
		assertEquals(0.3F, head.getRotX());
		assertEquals(1, head.getPosY());
		assertFalse(head.hasRotationChanged());
		assertFalse(head.hasPositionChanged());
	}

	// azurelib's own matrices and the editor's have to agree
	@Test
	void drawnWhereTheLibraryDrawsIt() {
		AzBone head = new AzBone(new AzBoneMetadata(false, 0.0, false, "head", null, false));
		head.updatePivot(3, 20, -2);
		head.updateRotation(0.4F, -0.7F, 0.2F);
		head.updatePosition(1, 2, 3);
		head.updateScale(1.5F, 1, 0.5F);
		head.saveInitialSnapshot();
		AzBakedModel model = new AzBakedModel(List.of(head));
		PoseStack pose = new PoseStack();
		pose.translate(1, 2, 3);
		pose.mulPose(new Matrix4f().rotateXYZ(0.3F, 0.5F, 0.1F));
		Vector3f corner = new Vector3f(0.3F, 1.5F, -0.2F);

		MobPose drawn = MobPose.of(null, () -> {
			MobPose.start(model, null);
			MobPose.drawn(head, pose, new Vector3f(head.getPivotX(), head.getPivotY(), head.getPivotZ()), List.of(new Vector3f(corner)));
		});
		MobPose.Part part = drawn.parts().get("head");
		RenderUtils.prepMatrixForBone(pose, head);
		Vector3f there = pose.last().pose().transformPosition(new Vector3f(corner));
		assertTrue(there.distance(drawn(part).transformPosition(new Vector3f(part.min()).div(16))) < 1e-4, there.toString());
		assertEquals(part.min(), part.max());
	}

	static Matrix4f drawn(MobPose.Part part) {
		MobPose.Values at = part.posed();
		return new Matrix4f(part.parent()).translate(new Vector3f(at.position()).div(16)).rotateZYX(at.rotation().z, at.rotation().y, at.rotation().x).scale(at.scale());
	}

	@Test
	void restoreKeepsMarkers() {
		FakeBone head = new FakeBone("head");
		head.rotX = 0.3F;
		head.positionChanged = true;
		Bone bone = bone(head);
		bone.save();
		bone.blend(Bone.ROTATION, 1, 1, 1, 1);
		bone.blend(Bone.SCALE, 2, 2, 2, 1);
		bone.restore();
		assertEquals(0.3F, head.rotX);
		assertEquals(1, head.scaleX);
		assertFalse(head.rotationChanged);
		assertFalse(head.scaleChanged);
		assertTrue(head.positionChanged);
	}

	@Test
	void detect() {
		FakeBone body = new FakeBone("body");
		body.children.add(new FakeBone("head"));
		Map<String, Bone> bones = new MethodBones().bones(model(body));
		assertEquals(2, bones.size());
		assertTrue(bones.containsKey("head"));
		assertNull(new MethodBones().bones(new Object()));
	}

	private static Bone bone(FakeBone fake) {
		return new MethodBones().bones(model(fake)).get(fake.name);
	}

	private static FakeModel model(FakeBone bone) {
		FakeModel model = new FakeModel();
		model.roots.add(bone);
		return model;
	}
}
