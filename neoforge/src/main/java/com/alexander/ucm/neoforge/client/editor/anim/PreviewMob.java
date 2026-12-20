package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.neoforge.client.anim.Bone;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.anim.GeckoAnimations;
import com.alexander.ucm.neoforge.client.anim.MobInputs;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.anim.RecordedAnimations;
import com.google.common.base.Suppliers;
import com.google.gson.JsonObject;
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
import net.neoforged.fml.ModList;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class PreviewMob implements Preview {
	private final EntityType<?> type;
	@Nullable
	private final Entity entity;
	private final Map<String, Posed> posed = new HashMap<>(), items = new HashMap<>();
	private Map<String, Bone> found = Map.of();
	private List<String> bones = List.of();
	private Map<String, String> parents = Map.of();
	private Set<String> doubles = Set.of();
	@Nullable
	private Component problem;
	@Nullable
	private Map<Animation.Original, Supplier<JsonObject>> originals;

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

	@Nullable
	@Override
	public Posed seen(String bone) {
		return items.getOrDefault(bone, posed.get(bone));
	}

	@Override
	public Map<String, String> parents() {
		return parents;
	}

	@Override
	public Set<String> doubles() {
		return doubles;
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
		if (animation.copyOf() != null && animation.copyOf().recorded()) {
			drawStance(animation, ticks, pose, buffers);
			return;
		}
		Animation held = animation.hold();
		draw(animation, held, new Playing(held, entity.level().getGameTime(), 1, 0, 20), ticks, pose, buffers);
	}

	private void drawStance(Animation animation, float ticks, PoseStack pose, MultiBufferSource buffers) {
		Animation held = new Animation(animation.id(), animation.length(), Animation.Loop.HOLD, animation.override(), animation.bones(), null, false);
		MobInputs inputs = MobInputs.of(entity);
		inputs.leaveOut(entity, null, 0);
		MobInputs.partialTick = 0;
		try {
			draw(animation, held, new Playing(held, entity.level().getGameTime() - 1, ticks, 0, 20), 0, pose, buffers);
		} finally {
			MobInputs.partialTick = Float.NaN;
			inputs.restore(entity);
		}
	}

	private void draw(Animation animation, Animation held, Playing playing, float partialTick, PoseStack pose, MultiBufferSource buffers) {
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		try {
			ClientAnimations.preview(held, entity.getId(), playing, () -> measure(animation, MobPose.of(entity, () -> dispatcher.render(entity, 0, 0, 0, 0, partialTick, pose, buffers, LightTexture.FULL_BRIGHT))));
		} catch (ReportedException e) {
			Constants.LOGGER.warn("The animation editor can't draw a {}", EntityType.getKey(type), e);
			posed.clear();
			problem = Component.translatable("ucm.animator.mob.broken", type.getDescription());
		} finally {
			dispatcher.setRenderShadow(true);
		}
	}

	@Override
	public Map<Animation.Original, Supplier<JsonObject>> originals() {
		if (entity == null) return Map.of();
		if (originals != null) return originals;
		originals = new LinkedHashMap<>();
		if (ModList.get().isLoaded("geckolib")) GeckoAnimations.originals(entity).forEach((original, json) -> originals.put(original, () -> json));
		if (originals.isEmpty()) RecordedAnimations.originals(entity).forEach(original -> originals.put(original, Suppliers.memoize(() -> RecordedAnimations.json(entity, original.animation()))));
		return originals;
	}

	private void measure(Animation animation, MobPose drawn) {
		if (drawn.bones() != found) {
			found = drawn.bones();
			parents = drawn.parents();
			doubles = drawn.doubles();
			Stream<String> parts = found.keySet().stream().sorted(Comparator.comparing((String bone) -> bone.equals("hat") || doubles.contains(bone)).thenComparing(Comparator.naturalOrder()));
			bones = Stream.concat(parts, drawn.holdsItems() ? ModelAnimator.ITEMS.stream().sorted(Comparator.reverseOrder()) : Stream.empty()).distinct().toList();
		}
		posed.clear();
		items.clear();
		drawn.parts().forEach((name, part) -> posed.put(name, posed(part, animation.override())));
		drawn.items().forEach((name, part) -> items.put(name, posed(part, false)));
	}

	private static Posed posed(MobPose.Part part, boolean override) {
		MobPose.Values rest = override ? part.initial() : part.vanilla(), now = part.posed();
		return new Posed(part.parent(), rest.position(), rest.rotation(), new Vector3f(rest.scale()).sub(1, 1, 1), now.position(), now.rotation(), now.scale(), part.min(), part.max(), part.faces());
	}
}
