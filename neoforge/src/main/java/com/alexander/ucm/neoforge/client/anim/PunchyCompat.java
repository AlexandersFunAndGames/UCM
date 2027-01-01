package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import punchy.api.PunchyApi;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

public final class PunchyCompat {
	private static final Side RIGHT = new Side(HumanoidArm.RIGHT), LEFT = new Side(HumanoidArm.LEFT);
	private static boolean vanilla;
	@Nullable
	private static MultiBufferSource layer;

	private record Rest(Matrix4f arm, Matrix4f grip) {
	}

	private static final class Side {
		private final HumanoidArm arm;
		private final Matrix4f bodyArm = new Matrix4f(), bodyItem = new Matrix4f();
		private final Matrix4f grip = new Matrix4f();
		private final Map<Item, Rest> rests = new HashMap<>();
		private final HeldItem armBlend = new HeldItem(), itemBlend = new HeldItem();
		private final HeldItem armRest = new HeldItem(), itemRest = new HeldItem();
		private final Matrix4f held = new Matrix4f();
		@Nullable
		private Item gripped;
		@Nullable
		private Item lastItem;
		private long swapTick;
		private boolean moves, posed, resting;

		private Side(HumanoidArm arm) {
			this.arm = arm;
		}

		private boolean left() {
			return arm == HumanoidArm.LEFT;
		}

		private boolean isEmpty(LivingEntity player) {
			return arm == player.getMainArm() ? EmptyHands.has(player) : EmptyHands.off(player);
		}

		private ItemStack stack(LivingEntity player) {
			if (isEmpty(player)) return ItemStack.EMPTY;
			return player.getItemInHand(arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
		}

		private boolean drawsItem(LivingEntity player) {
			return moves && gripped == stack(player).getItem();
		}
	}

	private static Side side(boolean left) {
		return left ? LEFT : RIGHT;
	}

	public static void register() {
		// if Punchy leaves one hand to vanilla take both, one alone cannot follow the body
		PunchyApi.leaveHandsToMinecraft(Constants.MOD_ID, (player, mainHand) -> vanilla && FirstPerson.on());
		PunchyApi.externalArmPose(Constants.MOD_ID, (player, left, partialTick, arm) -> pose((LocalPlayer) player, side(left), arm));
		PunchyApi.hideLayers(Constants.MOD_ID, (player, left) -> {
			Side side = side(left);
			return side.drawsItem((LocalPlayer) player) || side.isEmpty((LocalPlayer) player) ? PunchyApi.LAYER_ITEM : 0;
		});
		PunchyApi.offArmVisibility(Constants.MOD_ID, player -> EmptyHands.off((LocalPlayer) player) ? Boolean.FALSE : null);
		PunchyApi.onFrame(Constants.MOD_ID, "start", (partialTick, pass) -> start(partialTick));
		PunchyApi.onFrame(Constants.MOD_ID, "end", (partialTick, pass) -> {
			LocalPlayer player = Minecraft.getInstance().player;
			for (HumanoidArm arm : HumanoidArm.values()) {
				Side side = side(arm == HumanoidArm.LEFT);
				if (!side.moves) readGrip(player, side);
				else if (side.posed && side.drawsItem(player)) drawItem(player, side, partialTick);
			}
		});
	}

	private static void start(float partialTick) {
		LocalPlayer player = Minecraft.getInstance().player;
		vanilla = PunchyApi.handOwner(true).equals("minecraft");
		PunchyApi.State state = PunchyApi.state();
		boolean active = draws();
		FirstPerson.sample(player, partialTick, new PoseStack());
		for (HumanoidArm arm : HumanoidArm.values()) {
			Side side = side(arm == HumanoidArm.LEFT);
			side.posed = false;
			Item item = side.stack(player).getItem();
			if (item != side.lastItem) side.swapTick = state.tick();
			side.lastItem = item;
			// clips turn the item in the hand too, and a swap takes a tick to start its clip
			side.resting = state.clipOn(side.left()) == null && state.tick() > side.swapTick + 1;
			side.moves = active && !(item instanceof MapItem)
				&& (FirstPerson.on() || FirstPerson.arm(arm) != null || FirstPerson.item(arm) != null);
		}
	}

	static boolean draws() {
		if (Minecraft.getInstance().options.hideGui || !PunchyApi.isActive()) return false;
		String owner = PunchyApi.handOwner(true);
		return owner.equals("punchy") || owner.equals("hidden");
	}

	public static void seeThrough(Runnable hands, MultiBufferSource buffers) {
		if (!SeeThrough.on() || !FirstPerson.on() && FirstPerson.handsWeight() == 0) {
			hands.run();
			return;
		}
		layer = SeeThrough.begin(buffers);
		hands.run();
		SeeThrough.arms(new PoseStack(), PunchyCompat::shoulder);
		SeeThrough.endHands();
		layer = null;
	}

	private static void shoulder(HumanoidArm arm, PoseStack pose) {
		Matrix4f drawn = new Matrix4f();
		if (!PunchyApi.armMatrix(arm == HumanoidArm.LEFT, drawn)) drawn.translation(0, 0, 100);
		pose.mulPose(RenderSystem.getModelViewMatrix().invert(new Matrix4f()));
		pose.mulPose(drawn.rotateZ((float) Math.PI));
	}

	// grab matrices while the model is posed, the hands draw after the level
	static void body(ArmedModel model, PoseStack pose, FirstPerson.Hand rightItem, FirstPerson.Hand leftItem) {
		for (HumanoidArm arm : HumanoidArm.values()) {
			boolean left = arm == HumanoidArm.LEFT;
			Side side = side(left);
			pose.pushPose();
			model.translateToHand(arm, pose);
			side.bodyArm.set(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()).rotateZ((float) Math.PI);
			FirstPerson.Hand item = left ? leftItem : rightItem;
			if (item.posed()) item.grip(pose, arm);
			pose.mulPose(Axis.XP.rotationDegrees(-90));
			pose.mulPose(Axis.YP.rotationDegrees(180));
			pose.translate((left ? -1 : 1) / 16F, 0.125F, -0.625F);
			side.bodyItem.set(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
			pose.popPose();
		}
	}

	private static float pose(LocalPlayer player, Side side, Matrix4f arm) {
		Rest rest = side.rests.get(side.stack(player).getItem());
		if (rest != null && side.resting) rest.arm.set(arm);
		if (!side.moves) return 0;
		float body = FirstPerson.on() ? FirstPerson.moveWeight(player) : 0;
		FirstPerson.Hand armKeys = FirstPerson.arm(side.arm), itemKeys = FirstPerson.item(side.arm);
		PoseStack moved = new PoseStack();
		Matrix4f item = arm.mul(side.grip, new Matrix4f());
		if (rest != null) {
			float weight = Math.min(FirstPerson.handsWeight() + body, 1);
			if (weight == 0 || weight == 1) {
				side.armRest.lastTurn.identity();
				side.itemRest.lastTurn.identity();
			}
			item = side.itemRest.between(item, rest.arm.mul(rest.grip, new Matrix4f()), weight);
			arm.set(side.armRest.between(arm, rest.arm, weight));
			// or the fade out goes back to the old clip
			if (weight == 1) side.grip.set(rest.grip);
		}
		if (armKeys != null) armKeys.shoulder(moved, side.arm);
		moved.last().pose().mul(arm, arm);
		// before Punchy's arm matrix is applied, the keys are camera relative
		if (itemKeys != null) {
			Vector3f pivot = pivot(player, side, item);
			itemKeys.transform(moved, pivot.x, pivot.y, pivot.z);
		}
		moved.last().pose().mul(item, side.held);
		// reset so every fade takes the short way, a spin before it does not count
		if (body == 0 || body == 1) {
			side.armBlend.lastTurn.identity();
			side.itemBlend.lastTurn.identity();
		}
		if (body > 0) {
			arm.set(side.armBlend.between(arm, side.bodyArm, body));
			side.held.set(side.itemBlend.between(side.held, side.bodyItem, body));
		}
		side.posed = side.held.isFinite();
		return arm.isFinite() ? 1 : 0;
	}

	private static Vector3f pivot(LocalPlayer player, Side side, Matrix4f item) {
		ItemStack stack = side.stack(player);
		boolean left = side.left();
		ItemDisplayContext firstPerson = left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
		ItemDisplayContext thirdPerson = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
		Matrix4f first = FirstPerson.display(player, stack, firstPerson, left);
		Matrix4f third = FirstPerson.display(player, stack, thirdPerson, left);
		Vector3f spot = third.mul(first.invert()).getTranslation(new Vector3f());
		return item.transformPosition(spot.isFinite() ? spot : spot.zero());
	}

	private static void drawItem(LocalPlayer player, Side side, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		PoseStack pose = new PoseStack();
		pose.mulPose(RenderSystem.getModelViewMatrix().invert(new Matrix4f()));
		pose.mulPose(side.held);
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		// Punchy draws items with the third person display
		ItemDisplayContext context = side.left() ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
		SeeThrough.item(player, side.stack(player), context, side.left(), pose);
		EffectStage.GAME.anchors.item(player, side.stack(player), context, side.left(), pose);
		int light = mc.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
		mc.gameRenderer.itemInHandRenderer.renderItem(player, side.stack(player), context, side.left(), pose, layer == null ? buffers : layer, light);
		buffers.endBatch();
	}

	private static void readGrip(LocalPlayer player, Side side) {
		Matrix4f arm = new Matrix4f(), item = new Matrix4f();
		side.gripped = PunchyApi.armMatrix(side.left(), arm) && PunchyApi.itemMatrix(side.left(), item) ? side.stack(player).getItem() : null;
		if (side.gripped == null) return;
		side.grip.set(arm.invert(new Matrix4f())).mul(item);
		if (side.resting) side.rests.computeIfAbsent(side.gripped, i -> new Rest(arm, new Matrix4f())).grip.set(side.grip);
	}

	private PunchyCompat() {
	}
}
