package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ReportedException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Illusioner;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

final class PreviewMob implements Preview {
	private final EntityType<?> type;
	@Nullable
	private final Entity entity;
	private final Map<String, Posed> posed = new HashMap<>();
	private Map<String, Bone> found = Map.of();
	private List<String> bones = List.of();
	@Nullable
	private Component problem;

	PreviewMob(EntityType<?> type, Level level) {
		this.type = type;
		entity = create(level);
		if (entity == null) {
			problem = Component.translatable("ucm.animator.mob.missing", type.getDescription());
			return;
		}
		entity.setYRot(0);
		entity.yRotO = 0;
		if (entity instanceof LivingEntity living) living.yBodyRot = living.yBodyRotO = living.yHeadRot = living.yHeadRotO = 0;
		if (entity instanceof Vindicator || entity instanceof Illusioner) ((Mob) entity).setAggressive(true);
		draw(AnimationScreen.NOTHING, 0, new PoseStack(), layer -> new Corners(new ArrayList<>()));
	}

	@Nullable
	private Entity create(Level level) {
		try {
			return type.create(level);
		} catch (RuntimeException | LinkageError e) {
			Constants.LOGGER.warn("The animation editor can't make a {}", EntityType.getKey(type), e);
			return null;
		}
	}

	@Override
	public List<String> bones() {
		return bones;
	}

	@Nullable
	@Override
	public Posed posed(String bone) {
		return posed.get(bone);
	}

	@Override
	public boolean isPosed() {
		return !posed.isEmpty();
	}

	@Nullable
	@Override
	public Component problem() {
		return problem;
	}

	@Override
	public void draw(Animation animation, float seconds, PoseStack pose, MultiBufferSource buffers) {
		if (problem != null) return;
		if (bones.contains("right_item")) ((LivingEntity) entity).setItemInHand(InteractionHand.MAIN_HAND, HeldItem.mob());
		float ticks = seconds * 20;
		Animation held = new Animation(animation.id(), animation.length(), Animation.Loop.HOLD, animation.override(), animation.bones());
		Playing playing = new Playing(held, entity.level().getGameTime(), 1, 0, 20, null, false, false);
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		try {
			ClientAnimations.preview(held, entity.getId(), playing, () -> measure(animation, MobPose.of(entity, () -> dispatcher.render(entity, 0, 0, 0, 0, ticks, pose, buffers, LightTexture.FULL_BRIGHT))));
		} catch (ReportedException e) {
			Constants.LOGGER.warn("The animation editor can't draw a {}", EntityType.getKey(type), e);
			posed.clear();
			problem = Component.translatable("ucm.animator.mob.broken", type.getDescription());
		} finally {
			dispatcher.setRenderShadow(true);
		}
	}

	private void measure(Animation animation, MobPose drawn) {
		if (drawn.bones() != found) {
			found = drawn.bones();
			Stream<String> parts = found.keySet().stream().sorted(Comparator.comparing((String bone) -> bone.equals("hat")).thenComparing(Comparator.naturalOrder()));
			bones = Stream.concat(parts, drawn.holdsItems() ? ModelAnimator.ITEMS.stream().sorted(Comparator.reverseOrder()) : Stream.empty()).distinct().toList();
		}
		posed.clear();
		drawn.parts().forEach((name, part) -> {
			MobPose.Values rest = animation.override() ? part.initial() : part.vanilla(), now = part.posed();
			posed.put(name, new Posed(part.parent(), rest.position(), rest.rotation(), new Vector3f(rest.scale()).sub(1, 1, 1), now.position(), now.rotation(), now.scale(), part.min(), part.max(), part.faces()));
		});
	}
}
