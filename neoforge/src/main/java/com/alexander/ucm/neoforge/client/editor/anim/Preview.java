package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

interface Preview {
	record Posed(Matrix4f parent, Vector3f restPosition, Vector3f restRotation, Vector3f restScale, Vector3f position, Vector3f rotation, Vector3f scale, Vector3f min, Vector3f max, Supplier<List<Vector3f>> faces) {
		Matrix4f matrix() {
			return new Matrix4f(parent).translate(position.x / 16, position.y / 16, position.z / 16)
				.rotate(new Quaternionf().rotationZYX(rotation.z, rotation.y, rotation.x)).scale(scale);
		}
	}

	List<String> bones();

	@Nullable
	Posed posed(String bone);

	@Nullable
	default Posed seen(String bone) {
		return posed(bone);
	}

	Map<String, String> parents();

	default Set<String> doubles() {
		return Set.of();
	}

	boolean isPosed();

	@Nullable
	Entity entity();

	void draw(Animation animation, float seconds, PoseStack pose, MultiBufferSource buffers);

	@Nullable
	default Component problem() {
		return null;
	}

	default Map<Animation.Original, Supplier<JsonObject>> originals() {
		return Map.of();
	}

	static Component name(String bone) {
		return Component.translatableWithFallback("ucm.animator.bone." + bone, bone);
	}
}
