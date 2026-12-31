package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.mixin.LivingEntityRendererAccessor;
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
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class PreviewMob implements Preview {
	private final EntityType<?> type;
	private final Drafts drafts;
	@Nullable
	private final Entity entity;
	private final Map<String, Posed> posed = new HashMap<>(), items = new HashMap<>();
	private final Map<EquipmentSlot, ItemStack> armor = new EnumMap<>(EquipmentSlot.class);
	private Map<String, Bone> found = Map.of();
	private List<String> bones = List.of();
	private Map<String, String> parents = Map.of();
	private Set<String> doubles = Set.of(), outer = Set.of();
	@Nullable
	private Component problem;
	@Nullable
	private Map<Animation.Original, Supplier<JsonObject>> originals;
	// stops reading the bones, the picker tiles only draw
	boolean bare;

	PreviewMob(EntityType<?> type, Level level, Drafts drafts) {
		this.type = type;
		this.drafts = drafts;
		entity = create(type, level);
		if (entity == null) {
			problem = Component.translatable("ucm.animator.mob.missing", type.getDescription());
			return;
		}
		entity.setYRot(0);
		entity.yRotO = 0;
		if (entity instanceof LivingEntity living) {
			living.yBodyRot = living.yBodyRotO = living.yHeadRot = living.yHeadRotO = 0;
			// before the first draw dresses it
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && !living.getItemBySlot(slot).isEmpty()) armor.put(slot, living.getItemBySlot(slot));
			}
		}
		// only the renderer knows the model, draw once. glint needs its own consumer
		draw(List.of(), AnimationScreen.NOTHING, 0, new PoseStack(), layer -> new Corners(new ArrayList<>()));
	}

	@Nullable
	static Entity create(EntityType<?> type, Level level) {
		try {
			return type.create(level);
		} catch (RuntimeException | LinkageError e) {
			// some mods' entities crash when created on the client
			Constants.LOGGER.warn("The animation editor can't make a {}", EntityType.getKey(type), e);
			return null;
		}
	}

	// only vanilla renderers are easy to tell, geckolib and the like keep the button
	Map<EquipmentSlot, ItemStack> armor() {
		return armor;
	}

	boolean showsArmor() {
		if (!(entity instanceof LivingEntity)) return false;
		Object renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
		return !(renderer instanceof LivingEntityRendererAccessor living) || living.ucm$layers().stream().anyMatch(HumanoidArmorLayer.class::isInstance);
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
	public Set<String> outer() {
		return outer;
	}

	@Override
	public boolean isPosed() {
		return !posed.isEmpty();
	}

	@Nullable
	@Override
	public Entity entity() {
		return entity;
	}

	@Nullable
	@Override
	public Component problem() {
		return problem;
	}

	@Override
	public void draw(List<Animation> along, Animation animation, float seconds, PoseStack pose, MultiBufferSource buffers) {
		if (problem != null) return;
		if (bones.contains("right_item")) ((LivingEntity) entity).setItemInHand(InteractionHand.MAIN_HAND, HeldItem.mob());
		if (entity instanceof LivingEntity living) WornArmor.dress(living, type);
		float ticks = seconds * 20;
		if (isRecorded(animation) || along.stream().anyMatch(PreviewMob::isRecorded)) drawStance(along, animation, ticks, pose, buffers);
		else draw(animation, playing(along, animation, entity.level().getGameTime(), 1), ticks, pose, buffers);
	}

	private static boolean isRecorded(Animation animation) {
		return animation.copyOf() != null && animation.copyOf().recorded();
	}

	private List<Playing> playing(List<Animation> along, Animation animation, long start, float speed) {
		return Stream.concat(along.stream(), Stream.of(animation.hold()))
			.map(each -> isRecorded(each) ? new Animation(each.id(), each.length(), each.loop(), each.override(), each.bones(), null, false, false, null, each.poses()) : each)
			.map(each -> new Playing(each, start, speed, 0, 20).with(null, drafts.values(each.id()))).toList();
	}

	// recorded copies need the mob frozen at time 0, or idle moves too
	private void drawStance(List<Animation> along, Animation animation, float ticks, PoseStack pose, MultiBufferSource buffers) {
		MobInputs inputs = MobInputs.of(entity);
		inputs.leaveOut(entity, null, 0);
		MobInputs.partialTick = 0;
		try {
			// partialTick stays 0, so start one tick ago at speed = ticks
			draw(animation, playing(along, animation, entity.level().getGameTime() - 1, ticks), 0, pose, buffers);
		} finally {
			MobInputs.partialTick = Float.NaN;
			inputs.restore(entity);
		}
	}

	private void draw(Animation animation, List<Playing> playing, float partialTick, PoseStack pose, MultiBufferSource buffers) {
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		dispatcher.setRenderShadow(false);
		try {
			Runnable render = () -> dispatcher.render(entity, 0, 0, 0, 0, partialTick, pose, buffers, LightTexture.FULL_BRIGHT);
			ClientAnimations.preview(entity.getId(), playing, drafts.tests, () -> {
				if (bare) render.run();
				else measure(animation, MobPose.of(entity, render));
			});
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
		if (originals.isEmpty()) RecordedAnimations.originals(entity).forEach(
			original -> originals.put(original, Suppliers.memoize(() -> RecordedAnimations.json(entity, original.animation()))));
		return originals;
	}

	private void measure(Animation animation, MobPose drawn) {
		if (drawn.bones() != found) {
			found = drawn.bones();
			parents = drawn.parents();
			doubles = drawn.doubles();
			outer = drawn.outer();
			Stream<String> parts = found.keySet().stream()
				.sorted(Comparator.comparing((String bone) -> bone.equals("hat") || doubles.contains(bone)).thenComparing(Comparator.naturalOrder()));
			bones = Stream.concat(parts,
				drawn.holdsItems() ? ModelAnimator.ITEMS.stream().sorted(Comparator.reverseOrder()) : Stream.empty()).distinct().toList();
		}
		posed.clear();
		items.clear();
		drawn.parts().forEach((name, part) -> posed.put(name, Posed.of(animation, name, part)));
		drawn.items().forEach((name, part) -> items.put(name, Posed.of(animation, name, part)));
	}
}
