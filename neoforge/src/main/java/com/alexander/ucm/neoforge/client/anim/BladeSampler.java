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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class BladeSampler {
	// same transform as LivingEntityRenderer and PlayerRenderer.scale
	public static final Matrix4f ROOT = new Matrix4f().rotateY(Mth.PI).scale(-0.9375F, -0.9375F, 0.9375F).translate(0, -1.501F, 0);
	private static final FirstPerson.Hand RIGHT = new FirstPerson.Hand(), LEFT = new FirstPerson.Hand();
	private static final Shape[] SHAPES = new Shape[2];

	private record Shape(BakedModel model, List<Vector3f> corners) {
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
	private static Matrix4f inHand(LivingEntity player, ItemStack item, boolean right) {
		PoseStack pose = new PoseStack();
		pose.mulPose(Axis.XP.rotationDegrees(-90));
		pose.mulPose(Axis.YP.rotationDegrees(180));
		pose.translate((right ? 1 : -1) / 16F, 0.125F, -0.625F);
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
		ItemDisplayContext hand = right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
		List<Vector3f> drawn = new ArrayList<>();
		PoseStack turned = new PoseStack(), back = new PoseStack();
		// applyTransform can swap in a different model for the hand
		boolean sprite = !model.applyTransform(hand, turned, !right).isGui3d();
		// render() applies the hand transform again, cancel it out first
		back.mulPose(turned.last().pose().invert());
		// no glint, its wrapped buffer would hide the quads from Corners
		ItemStack plain = held.copy();
		plain.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
		renderer.render(plain, hand, !right, back, layer -> new Corners(drawn, sprite), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
		Matrix4f grip = new Matrix4f().scale(16).mul(gripped(holder, held, right));
		drawn.forEach(grip::transformPosition);
		SHAPES[right ? 0 : 1] = new Shape(model, drawn);
		return drawn;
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
		if (inHand == null) return new Blade(point(player, pose, 0, 0.3F, 0), point(player, pose, 0, 0.625F, 0));
		pose.mulPose(inHand);
		return new Blade(point(player, pose, -0.2F, -0.2F, 0), point(player, pose, 0.5F, 0.5F, 0));
	}

	private static Vec3 point(AbstractClientPlayer player, PoseStack pose, float x, float y, float z) {
		Vec3 point = new Vec3(pose.last().pose().transformPosition(new Vector3f(x, y, z)));
		return point.subtract(0, player.getDefaultDimensions(Pose.STANDING).eyeHeight(), 0);
	}

	private BladeSampler() {
	}
}
