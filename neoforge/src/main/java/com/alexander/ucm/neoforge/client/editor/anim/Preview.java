package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.neoforge.client.anim.MobPose;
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
	record Posed(Matrix4f parent, Vector3f restPosition, Vector3f restRotation, Vector3f restScale,
		Vector3f position, Vector3f rotation, Vector3f scale,
		Vector3f min, Vector3f max, Supplier<List<Vector3f>> faces) {
		static Posed of(Animation animation, String bone, MobPose.Part part) {
			MobPose.Values initial = part.initial(), vanilla = part.vanilla(), under = part.under(), now = part.posed();
			Vector3f position = rest(animation, bone, Kind.POSITION, initial.position(), vanilla.position(), under.position());
			Vector3f rotation = rest(animation, bone, Kind.ROTATION, initial.rotation(), vanilla.rotation(), under.rotation());
			Vector3f scale = rest(animation, bone, Kind.SCALE, initial.scale(), vanilla.scale(), under.scale()).sub(1, 1, 1);
			return new Posed(part.parent(), position, rotation, scale, now.position(), now.rotation(), now.scale(),
				part.min(), part.max(), part.faces());
		}

		// override drops the vanilla pose, unkeyed channels keep what plays along
		private static Vector3f rest(Animation animation, String bone, Kind kind, Vector3f initial, Vector3f vanilla, Vector3f under) {
			if (!animation.overrides(bone)) return new Vector3f(under);
			Animation.Bone keys = animation.bones().get(bone);
			if (keys != null && kind.of(keys) != null) return new Vector3f(initial);
			return new Vector3f(initial).add(under).sub(vanilla);
		}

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

	default Set<String> outer() {
		return Set.of();
	}

	boolean isPosed();

	@Nullable
	Entity entity();

	void draw(List<Animation> along, Animation animation, float seconds, PoseStack pose, MultiBufferSource buffers);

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
