package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

record Pose(Animation animation, float seconds, int phase, Vec3 spot) {
	PoseStack stack() {
		Vector3f at = ThirdPersonView.ahead(spot);
		PoseStack stack = new PoseStack();
		stack.translate(at.x, at.y, at.z);
		return stack;
	}
}
