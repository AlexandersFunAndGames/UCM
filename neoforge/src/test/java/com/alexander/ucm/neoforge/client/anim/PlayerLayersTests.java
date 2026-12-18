package com.alexander.ucm.neoforge.client.anim;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PlayerLayersTests {
	private static PlayerModel<Player> model() {
		return new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot(), false);
	}

	private static Bone touch(Bone bone, List<Bone> touched) {
		bone.save();
		touched.add(bone);
		return bone;
	}

	@Test
	void sleevesFollowTheirArms() {
		PlayerModel<Player> model = model();
		model.rightSleeve.xRot = 0.3F;
		float legX = model.leftPants.x;
		List<Bone> touched = new ArrayList<>();
		touch(ModelPartBones.bone(model.rightArm), touched).add(Bone.ROTATION, 1, 0.5F, 0);
		touch(ModelPartBones.bone(model.rightLeg), touched).add(Bone.POSITION, 0, 2, 0);
		touch(ModelPartBones.bone(model.head), touched).add(Bone.SCALE, 0.5F, 0.5F, 0.5F);
		touch(ModelPartBones.bone(model.body), touched).add(Bone.ROTATION, 0, 0.7F, 0);

		ModelAnimator.outerLayers(model, touched);

		assertEquals(model.rightArm.xRot, model.rightSleeve.xRot, 1e-6);
		assertEquals(model.rightArm.yRot, model.rightSleeve.yRot, 1e-6);
		assertEquals(model.rightLeg.y, model.rightPants.y, 1e-6);
		assertEquals(model.head.xScale, model.hat.xScale, 1e-6);
		assertEquals(model.body.yRot, model.jacket.yRot, 1e-6);
		assertEquals(legX, model.leftPants.x, 1e-6);
		assertNotEquals(0.3F, model.rightSleeve.xRot);

		ModelAnimator.restore(touched);

		assertEquals(0.3F, model.rightSleeve.xRot, 1e-6);
		assertEquals(0, model.rightArm.xRot, 1e-6);
		assertEquals(model.rightLeg.y, model.rightPants.y, 1e-6);
		assertEquals(1, model.head.xScale, 1e-6);
		assertEquals(1, model.hat.xScale, 1e-6);
		assertEquals(0, model.jacket.yRot, 1e-6);
	}

	@Test
	void animatedSleeveKeepsItsOwnPose() {
		PlayerModel<Player> model = model();
		List<Bone> touched = new ArrayList<>();
		touch(ModelPartBones.bone(model.rightArm), touched).add(Bone.ROTATION, 1, 0, 0);
		touch(ModelPartBones.bone(model.rightSleeve), touched).add(Bone.ROTATION, 0, 0, 2);

		ModelAnimator.outerLayers(model, touched);

		assertEquals(0, model.rightSleeve.xRot, 1e-6);
		assertEquals(2, model.rightSleeve.zRot, 1e-6);
		assertEquals(2, touched.size());
	}
}
