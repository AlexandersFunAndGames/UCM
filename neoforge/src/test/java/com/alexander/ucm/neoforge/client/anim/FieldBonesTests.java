package com.alexander.ucm.neoforge.client.anim;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldBonesTests {
	static class FakeBox {
		float rotationPointX, rotationPointY = 5, rotationPointZ;
		float rotateAngleX = 0.1F, rotateAngleY, rotateAngleZ;
		float xScale = 1, yScale = 1, zScale = 1;
		float defaultRotationX = 0.2F, defaultRotationY, defaultRotationZ;
		float defaultPositionX, defaultPositionY = 4, defaultPositionZ;
		String boxName = "";
		List<FakeBox> childModels = new ArrayList<>();
	}

	static class BareBox {
		float rotationPointX, rotationPointY = 5, rotationPointZ;
		float rotateAngleX = 0.1F, rotateAngleY, rotateAngleZ;
	}

	static class Point {
		float x, y, z;
	}

	static class FakeModel {
		FakeBox head = new FakeBox();
		FakeBox alias = head;
		BareBox tail = new BareBox();
		Point point = new Point();
		Object empty;
	}

	static class TabulaModel {
		Map<String, FakeBox> cubes = new HashMap<>();
		List<FakeBox> rootBoxes = new ArrayList<>();
		Map<String, String> textures = Map.of("body", "x");
		FakeBox[] segments = {new FakeBox()};
		FakeBox neck = new FakeBox();
	}

	@Test
	void boxBone() {
		FakeBox box = new FakeBox();
		Bone bone = new FieldBones.BoxBone(FieldBones.Family.of(FakeBox.class).orElseThrow(), box);
		bone.save();

		bone.add(Bone.ROTATION, 0.5F, 0, 0);
		bone.add(Bone.POSITION, 0, 2, 0);
		bone.add(Bone.SCALE, 0.5F, 0, 0);
		assertEquals(0.6F, box.rotateAngleX, 1e-6);
		assertEquals(7, box.rotationPointY, 1e-6);
		assertEquals(1.5F, box.xScale, 1e-6);

		bone.blend(Bone.ROTATION, 1, 0, 0, 0.5F);
		bone.blend(Bone.POSITION, 0, 1, 0, 1);
		bone.blend(Bone.SCALE, 2, 1, 1, 0.5F);
		assertEquals(0.9F, box.rotateAngleX, 1e-6);
		assertEquals(5, box.rotationPointY, 1e-6);
		assertEquals(1.75F, box.xScale, 1e-6);
		assertEquals(1, box.yScale, 1e-6);

		bone.restore();
		assertEquals(0.1F, box.rotateAngleX);
		assertEquals(5, box.rotationPointY);
		assertEquals(1, box.xScale);
	}

	@Test
	void bareBone() {
		BareBox box = new BareBox();
		Bone bone = new FieldBones.BoxBone(FieldBones.Family.of(BareBox.class).orElseThrow(), box);
		bone.save();

		bone.blend(Bone.ROTATION, 1, 0, 0, 0.5F);
		bone.blend(Bone.POSITION, 0, 1, 0, 1);
		bone.add(Bone.SCALE, 1, 1, 1);
		assertEquals(0.55F, box.rotateAngleX, 1e-6);
		assertEquals(1, box.rotationPointY, 1e-6);

		bone.restore();
		assertEquals(0.1F, box.rotateAngleX);
		assertEquals(5, box.rotationPointY);
	}

	@Test
	void detect() {
		assertTrue(FieldBones.Family.of(Point.class).isEmpty());

		FakeModel model = new FakeModel();
		model.head.boxName = "jaw";
		Map<String, Bone> bones = new FieldBones().bones(model);
		assertEquals(Set.of("head", "alias", "jaw", "tail"), bones.keySet());
		assertSame(bones.get("head"), bones.get("jaw"));
		assertSame(bones.get("head"), bones.get("alias"));
	}

	@Test
	void containers() {
		TabulaModel model = new TabulaModel();
		FakeBox body = new FakeBox();
		FakeBox neck = new FakeBox();
		FakeBox unnamed = new FakeBox();
		neck.boxName = "neck";
		body.childModels.add(neck);
		body.childModels.add(unnamed);
		neck.childModels.add(body);
		model.cubes.put("body", body);
		model.rootBoxes.add(body);
		model.segments[0].boxName = "tail";
		Map<String, Bone> bones = new FieldBones().bones(model);
		assertEquals(Set.of("body", "neck", "tail"), bones.keySet());

		Bone field = new FieldBones().bones(model).get("neck");
		field.save();
		field.add(Bone.ROTATION, 1, 0, 0);
		assertEquals(1.1F, model.neck.rotateAngleX, 1e-6);
		assertEquals(0.1F, neck.rotateAngleX, 1e-6);
	}
}
