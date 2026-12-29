package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Blade;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class BladeSampler {
	// same transform as LivingEntityRenderer and PlayerRenderer.scale
	public static final Matrix4f ROOT = new Matrix4f().rotateY(Mth.PI).scale(-0.9375F, -0.9375F, 0.9375F).translate(0, -1.501F, 0);
	// the blade line on a held item, and on a bare arm
	static final Vector3f HILT = new Vector3f(-0.2F, -0.2F, 0), TIP = new Vector3f(0.5F, 0.5F, 0);
	static final Vector3f FOREARM = new Vector3f(0, 0.3F, 0), FIST = new Vector3f(0, 0.625F, 0);
	private static final FirstPerson.Hand RIGHT = new FirstPerson.Hand(), LEFT = new FirstPerson.Hand();
	private static final Shape[] SHAPES = new Shape[2];
	// right then left, weak so reloaded models drop out
	private static final List<Map<BakedModel, Map<Item, Drawn>>> LINES = List.of(new WeakHashMap<>(), new WeakHashMap<>());
	// how much of a motion is sideways, below the first it's a thrust, past the second the edge is all the way out
	private static final float THRUST = 0.3F, SIDEWAYS = 0.6F;
	// a pointed tip has its shoulder a few pixels down, and a diagonal sprite's steps are up to 1.5 long
	private static final float POINT = 3 / 16F, STEP = 1.5F / 16;

	private record Shape(BakedModel model, List<Vector3f> corners) {
	}

	public record Line(Vector3f base, Vector3f tip) {
	}

	// corners are only the ones ends() kept, in item model space like the line
	public record Drawn(Line line, List<Vector3f> corners) {
	}

	public static List<Blade> sample(AbstractClientPlayer player, InteractionHand hand, Animation animation, Map<String, Float> values,
									 float from, float to, int steps) {
		float start = animation.wrap(from);
		List<Float> times = new ArrayList<>();
		for (int i = 0; i <= steps; i++) times.add(start + (to - from) * i / steps);
		return sample(player, hand, animation, values, times);
	}

	public static List<Blade> tick(AbstractClientPlayer player, InteractionHand hand, @Nullable Animation animation,
								   Map<String, Float> values, int since) {
		float from = since / 20F;
		if (animation == null || animation.loop() == Animation.Loop.ONCE && from >= animation.length()) return List.of();
		return sample(player, hand, animation, values, from, from + 0.05F, 8);
	}

	public static List<Blade> sample(AbstractClientPlayer player, InteractionHand hand, Animation animation, Map<String, Float> values,
									 List<Float> times) {
		var renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(player);
		PlayerModel<AbstractClientPlayer> model = renderer.getModel();
		boolean main = hand == InteractionHand.MAIN_HAND, right = main == (player.getMainArm() == HumanoidArm.RIGHT);
		ItemStack item = player.getItemInHand(hand), other = main ? player.getOffhandItem() : player.getMainHandItem();
		// safe to overwrite, the renderer sets all of these again before drawing
		model.attackTime = 0;
		model.riding = false;
		model.crouching = false;
		model.swimAmount = 0;
		model.rightArmPose = armPose(right ? item : other);
		model.leftArmPose = armPose(right ? other : item);
		Matrix4f inHand = item.isEmpty() || item.getItem() instanceof BlockItem ? null : inHand(player, item, right);
		Animation held = animation.hold();
		List<Playing> playing = List.of(new Playing(held, 0, 1, 0, 0).with(null, values));
		List<Blade> swing = new ArrayList<>();
		for (float time : times) swing.add(blade(player, model, playing, time * 20, right, inHand));
		return swing;
	}

	private static HumanoidModel.ArmPose armPose(ItemStack held) {
		return held.isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
	}

	// ItemInHandLayer turns the item before the model's own display transform
	private static PoseStack turned(boolean right) {
		PoseStack pose = new PoseStack();
		pose.mulPose(Axis.XP.rotationDegrees(-90));
		pose.mulPose(Axis.YP.rotationDegrees(180));
		pose.translate((right ? 1 : -1) / 16F, 0.125F, -0.625F);
		return pose;
	}

	private static Matrix4f inHand(LivingEntity player, ItemStack item, boolean right) {
		PoseStack pose = turned(right);
		BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(item, player.level(), player, player.getId());
		model.applyTransform(right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, pose, !right);
		return pose.last().pose();
	}

	// same list instance while the model stays the same
	public static List<Vector3f> corners(LivingEntity holder, ItemStack held, boolean right) {
		if (held.isEmpty()) return new ArrayList<>();
		ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
		BakedModel model = renderer.getModel(held, holder.level(), holder, holder.getId());
		Shape last = SHAPES[right ? 0 : 1];
		if (last != null && last.model == model && !model.isCustomRenderer()) return last.corners;
		List<Vector3f> drawn = drawn(model, held, right);
		Matrix4f grip = new Matrix4f().scale(16).mul(gripped(holder, held, right));
		drawn.forEach(grip::transformPosition);
		SHAPES[right ? 0 : 1] = new Shape(model, drawn);
		return drawn;
	}

	// item model space, where HILT and TIP are
	private static List<Vector3f> drawn(BakedModel model, ItemStack held, boolean right) {
		List<Vector3f> drawn = new ArrayList<>();
		PoseStack turned = new PoseStack(), back = new PoseStack();
		// applyTransform can swap in a different model for the hand
		boolean sprite = !model.applyTransform(thirdPerson(right), turned, !right).isGui3d();
		// render() applies the hand transform again, cancel it out first
		back.mulPose(turned.last().pose().invert());
		// no glint, its wrapped buffer would hide the quads from Corners
		ItemStack plain = held.copy();
		plain.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
		Minecraft.getInstance().getItemRenderer().render(plain, thirdPerson(right), !right, back, layer -> new Corners(drawn, sprite),
			LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
		return drawn;
	}

	private static ItemDisplayContext thirdPerson(boolean right) {
		return right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
	}

	// the line along a held item, from how its model is drawn
	public static Drawn drawnLine(LivingEntity holder, ItemStack held, boolean right) {
		BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(held, holder.level(), holder, holder.getId());
		return LINES.get(right ? 0 : 1).computeIfAbsent(model, m -> new HashMap<>()).computeIfAbsent(held.getItem(), item -> {
			PoseStack display = new PoseStack();
			model.applyTransform(thirdPerson(right), display, !right);
			Matrix4f shown = display.last().pose();
			List<Vector3f> drawn = shown.determinant() == 0 ? List.of() : drawn(model, held, right);
			// a display scaled to nothing has no inverse, and some item renderers skip our buffer
			if (drawn.isEmpty()) return new Drawn(line(List.of(TIP), HILT, new Vector3f(0, 1, 0)), drawn);
			Matrix4f back = shown.invert(new Matrix4f());
			// +y after the display transform points forward out of the fist
			Line line = line(drawn, back.transformPosition(new Vector3f()), back.transformDirection(new Vector3f(0, 1, 0)));
			return new Drawn(line, ends(drawn, line));
		});
	}

	public static Line line(List<Vector3f> corners, Vector3f grip, Vector3f forward) {
		// the butt of a pole can reach further than its head
		List<Vector3f> ahead = corners.stream().filter(corner -> corner.sub(grip, new Vector3f()).dot(forward) >= 0).toList();
		if (ahead.isEmpty()) ahead = corners;
		Vector3f far = Collections.max(ahead, Comparator.comparingDouble(grip::distanceSquared));
		Vector3f axis = far.sub(grip, new Vector3f()).normalize();
		// nothing can reach further along the axis than the far corner
		float end = grip.distance(far);
		Vector3f tip = new Vector3f();
		int count = 0;
		for (Vector3f corner : ahead) {
			if (corner.sub(grip, new Vector3f()).dot(axis) < end - 1 / 16F) continue;
			tip.add(corner);
			count++;
		}
		tip.div(count);
		return new Line(grip.lerp(tip, 0.3F, new Vector3f()), tip);
	}

	// the few points the edge can pick from, four corners a quad in order
	public static List<Vector3f> ends(List<Vector3f> corners, Line line) {
		Vector3f axis = line.tip().sub(line.base(), new Vector3f()).normalize();
		float base = line.base().dot(axis), end = base;
		for (Vector3f corner : corners) end = Math.max(end, corner.dot(axis));
		Set<Vector3f> ends = new LinkedHashSet<>();
		// whole quads only, a custom renderer can leave loose vertices
		for (int i = 0; i < corners.size() / 4 * 4; i++) {
			Vector3f corner = corners.get(i), next = corners.get(i - i % 4 + (i + 1) % 4);
			// where this side of the quad crosses the base
			float below = corner.dot(axis) - base, above = next.dot(axis) - base;
			if (corner.dot(axis) >= end - POINT || below >= 0 && below <= STEP) ends.add(snapped(new Vector3f(corner)));
			if (below * above <= 0 && below != above) ends.add(snapped(corner.lerp(next, below / (below - above), new Vector3f())));
		}
		return List.copyOf(ends);
	}

	// so a shared side only counts once
	private static Vector3f snapped(Vector3f point) {
		return point.mul(4096).round().div(4096);
	}

	// a swing flat on to the blade still slides it across your screen, this is that part of it. eye is in item model space
	public static Vector3f seen(Vector3f motion, Line line, Vector3f eye) {
		Vector3f axis = line.tip().sub(line.base(), new Vector3f());
		Vector3f side = line.tip().sub(eye, new Vector3f()).cross(axis).normalize();
		return side.mul(motion.dot(side));
	}

	// the line moved out to the side of the item it moves away from, motion is in item model space and at most 1 long
	public static Line edge(List<Vector3f> ends, Line line, Vector3f motion) {
		Vector3f axis = line.tip().sub(line.base(), new Vector3f()).normalize();
		Vector3f side = axis.mul(-motion.dot(axis), new Vector3f()).add(motion);
		float share = side.length();
		// also catches no motion at all
		if (!(share > THRUST)) return line;
		side.normalize();
		float blend = (float) Mth.smoothstep(Math.min((share - THRUST) / (SIDEWAYS - THRUST), 1));

		float base = line.base().dot(axis), end = base;
		for (Vector3f point : ends) end = Math.max(end, point.dot(axis));
		Vector3f low = trailing(ends, axis, side, base - 0.001F, base + STEP, line.base());
		low.add(axis.mul(base - low.dot(axis), new Vector3f()));
		// leaning forward, so a straight edge still ends at the tip
		Vector3f tip = trailing(ends, axis, axis.mul(-0.5F, new Vector3f()).add(side), end - POINT, end, line.tip());
		return new Line(line.base().lerp(low, blend, new Vector3f()), line.tip().lerp(tip, blend, new Vector3f()));
	}

	// the middle of the points furthest against side, fading out over half a pixel, so it glides from corner to corner
	private static Vector3f trailing(List<Vector3f> points, Vector3f axis, Vector3f side, float from, float to, Vector3f none) {
		float least = Float.MAX_VALUE;
		for (Vector3f point : points) {
			float along = point.dot(axis);
			if (along >= from && along <= to) least = Math.min(least, point.dot(side));
		}
		Vector3f middle = new Vector3f();
		float total = 0;
		for (Vector3f point : points) {
			float along = point.dot(axis), off = (point.dot(side) - least) * 32;
			if (along < from || along > to || off >= 1) continue;
			float weight = 1 - (float) Mth.smoothstep(off);
			middle.fma(weight, point);
			total += weight;
		}
		return total == 0 ? new Vector3f(none) : middle.div(total);
	}

	public static Matrix4f gripped(LivingEntity holder, ItemStack held, boolean right) {
		return new Matrix4f().translate((right ? 1 : -1) / 16F, -0.625F, 0.125F).mul(inHand(holder, held, right));
	}

	private static Blade blade(AbstractClientPlayer player, PlayerModel<AbstractClientPlayer> model, List<Playing> playing, float ticks,
							   boolean right, Matrix4f inHand) {
		model.setupAnim(player, 0, 0, 0, 0, 0);
		List<Bone> touched = ModelAnimator.pose(model, player, playing, ticks, 0, new ArrayList<>());
		PoseStack pose = new PoseStack();
		pose.mulPose(ROOT);
		HumanoidArm side = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
		model.translateToHand(side, pose);
		ModelAnimator.restore(touched);
		ModelAnimator.poseHands(player, playing, ticks, 0, Map.of("right_item", RIGHT, "left_item", LEFT), Playing::animation);
		FirstPerson.Hand grip = right ? RIGHT : LEFT;
		if (grip.posed()) grip.grip(pose, side);
		if (inHand == null) return new Blade(point(player, pose, FOREARM), point(player, pose, FIST));
		pose.mulPose(inHand);
		return new Blade(point(player, pose, HILT), point(player, pose, TIP));
	}

	private static Vec3 point(AbstractClientPlayer player, PoseStack pose, Vector3f at) {
		Vec3 point = new Vec3(pose.last().pose().transformPosition(at, new Vector3f()));
		return point.subtract(0, player.getDefaultDimensions(Pose.STANDING).eyeHeight(), 0);
	}

	private BladeSampler() {
	}
}
