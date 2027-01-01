package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.move.DragTip;
import com.alexander.ucm.move.Touch;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.alexander.ucm.neoforge.client.move.EmptyHands;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// a weapon with "drag" trails behind its holder with the tip on the ground
public final class DraggedWeapon {
	// by identity, the editor's preview player has your id
	private static final Map<Entity, DraggedWeapon> DRAGGED = new IdentityHashMap<>();
	private static final int LONGEST_JUMP = 10, REST = 3;
	// where model parts have the ground, in blocks
	private static final float SOLE = 1.501F;

	private final LivingEntity holder;
	private final AnchorPoints.Spot fist, point;
	private final Matrix4f body = new Matrix4f();
	private Weapon.Drag drag;
	private DragTip last, tip;
	private double length;
	private float weight, weightO;
	private int air, still, sinceTouch;
	@Nullable
	private Runnable effect;
	// what this frame draws, height is the ground under the tip above the feet
	private float share, angle, height;

	private DraggedWeapon(LivingEntity holder, Weapon.Drag drag) {
		this.holder = holder;
		this.drag = drag;
		// until it was drawn once
		length = holder.getBbHeight() * 0.65;
		tip = last = DragTip.start(hand(holder.position(), holder.yBodyRot), holder.yBodyRot);
		fist = EffectStage.GAME.anchors.follow(holder, InteractionHand.MAIN_HAND, EffectFile.Anchor.Point.HAND, EffectFile.Edge.MIDDLE);
		point = EffectStage.GAME.anchors.follow(holder, InteractionHand.MAIN_HAND, EffectFile.Anchor.Point.BLADE_TIP, EffectFile.Edge.MIDDLE);
	}

	public static void tick() {
		if (!ClientMoves.anyDrags()) {
			clear();
			return;
		}
		for (Entity entity : Minecraft.getInstance().level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || !living.onGround() || DRAGGED.containsKey(living)) continue;
			Weapon.Drag drag = wanted(living);
			if (drag != null) DRAGGED.put(living, new DraggedWeapon(living, drag));
		}
		DRAGGED.values().removeIf(dragged -> !dragged.move());
	}

	public static void clear() {
		DRAGGED.values().forEach(DraggedWeapon::stop);
		DRAGGED.clear();
	}

	// null when it holds its weapon like always
	@Nullable
	private static Weapon.Drag wanted(LivingEntity holder) {
		Weapon weapon = ClientMoves.moves().weapon(holder);
		if (weapon == null || weapon.drag() == null || busy(holder)) return null;
		boolean on = switch (weapon.drag().when()) {
			case ALWAYS -> true;
			case MOVING -> holder.walkAnimation.speed() > 0.1F;
			case SPRINTING -> holder.isSprinting();
		};
		return on ? weapon.drag() : null;
	}

	private static boolean busy(LivingEntity holder) {
		Minecraft minecraft = Minecraft.getInstance();
		if (holder == minecraft.getCameraEntity() && minecraft.options.getCameraType().isFirstPerson()) return true;
		if (holder instanceof ArmorStand || holder.isUsingItem() || holder.swinging || holder.isPassenger() || holder.isDeadOrDying() || EmptyHands.has(holder)) return true;
		if (holder.getPose() != Pose.STANDING && holder.getPose() != Pose.CROUCHING) return true;
		if (!(minecraft.getEntityRenderDispatcher().getRenderer(holder) instanceof LivingEntityRenderer<?, ?> renderer)
			|| !(renderer.getModel() instanceof HumanoidModel<?>)) return true;
		List<Playing> playing = ClientAnimations.playing(holder.getId(), holder.level().getGameTime());
		if (playing == null) return false;
		String side = holder.getMainArm() == HumanoidArm.RIGHT ? "right" : "left";
		for (Playing p : playing) {
			if (!p.firstPersonOnly() && (p.animation().bones().containsKey(side + "_arm") || p.animation().bones().containsKey(side + "_item"))) return true;
		}
		return false;
	}

	private boolean left() {
		return holder.getMainArm() == HumanoidArm.LEFT;
	}

	// about where a lowered fist is, the drawn one moves with the tip and would shake it
	private Vec3 hand(Vec3 feet, float bodyYaw) {
		float tall = holder.getBbHeight();
		return feet.add(new Vec3((left() ? 0.19 : -0.19) * tall, 0.41 * tall, -0.12 * tall).yRot(-bodyYaw * Mth.DEG_TO_RAD));
	}

	// false once it's back in its normal hold
	private boolean move() {
		Weapon.Drag wanted = wanted(holder);
		air = holder.onGround() ? 0 : air + 1;
		boolean on = wanted != null && air <= LONGEST_JUMP;
		if (wanted != null && !wanted.equals(drag)) {
			stopEffect();
			drag = wanted;
		}
		weightO = weight;
		weight = Mth.clamp(weight + (on ? 0.2F : -0.2F), 0, 1);
		if (holder.isRemoved() || weight == 0 && weightO == 0) {
			stop();
			return false;
		}
		if (fist.drawn() && point.drawn()) length = fist.world().distanceTo(point.world());
		Vec3 hand = hand(holder.position(), holder.yBodyRot);
		boolean jumped = tip.at().distanceTo(hand) > length + 3;
		if (jumped) tip = DragTip.start(hand, holder.yBodyRot);
		CollisionContext context = CollisionContext.of(holder);
		last = tip;
		tip = tip.step(hand, holder.getY(), holder.yBodyRot, left(), length, drag.side(),
			pos -> holder.level().getBlockState(pos).getCollisionShape(holder.level(), pos, context));
		if (jumped) last = tip;
		scrape(on);
		return true;
	}

	private void scrape(boolean on) {
		Vec3 moved = tip.at().subtract(last.at());
		float speed = (float) moved.length() * 20;
		boolean scrapes = on && weight == 1 && tip.scrapes() && speed > 1;
		still = scrapes ? 0 : still + 1;
		if (scrapes && effect == null && drag.effect() != null) effect = ClientEffects.holdHere(drag.effect(), holder);
		if (!on || still > REST) stopEffect();

		sinceTouch++;
		if (!scrapes || drag.touch() == null || sinceTouch < Math.round(drag.every() * 20) || !UCMClientConfig.BLADE_CONTACT.get()) return;
		sinceTouch = 0;
		Vec3 at = point.drawn() ? point.world() : tip.at();
		Touch touch = new Touch(at, new Vec3(0, 1, 0), moved.normalize(), speed, BlockPos.containing(at.subtract(0, 0.15, 0)));
		ClientEffects.touch(drag.touch(), holder, InteractionHand.MAIN_HAND, touch, Map.of());
	}

	private void stopEffect() {
		if (effect != null) effect.run();
		effect = null;
	}

	private void stop() {
		stopEffect();
		fist.stop();
		point.stop();
	}

	// before the entities draw
	public static void frame(float partialTick) {
		DRAGGED.values().forEach(dragged -> dragged.place(partialTick));
	}

	private void place(float partialTick) {
		Vec3 feet = holder.getPosition(partialTick), end = last.at().lerp(tip.at(), partialTick);
		float yaw = Mth.rotLerp(partialTick, holder.yBodyRotO, holder.yBodyRot);
		angle = (float) DragTip.angle(end.subtract(hand(feet, yaw)), yaw, left());
		// crouching players are drawn a bit lower
		double lowered = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(holder).getRenderOffset(holder, partialTick).y;
		height = (float) (end.y - feet.y - lowered);
		share = (float) Mth.smoothstep(Mth.lerp(partialTick, weightO, weight));
	}

	@Nullable
	private static DraggedWeapon drawn(Entity entity) {
		return DRAGGED.isEmpty() || entity == FirstPerson.drawing ? null : DRAGGED.get(entity);
	}

	// down and a bit back, further back while the blade swings past behind the legs
	@Nullable
	static List<Bone> arm(Object model, Entity entity, boolean animated, @Nullable List<Bone> touched) {
		DraggedWeapon dragged = drawn(entity);
		if (dragged == null || !(model instanceof HumanoidModel<?> human)) return touched;
		List<Bone> moved = touched == null ? new ArrayList<>() : touched;
		ModelPart arm = dragged.left() ? human.leftArm : human.rightArm;
		ModelAnimator.touch(arm, moved);
		// the rest of the walk swing keeps it alive
		float weight = dragged.share * 0.9F, out = Mth.sin(dragged.angle);
		arm.xRot = Mth.lerp(weight, arm.xRot, 0.35F + 0.45F * Math.max(0, -out));
		arm.yRot = Mth.lerp(weight, arm.yRot, 0);
		arm.zRot = Mth.lerp(weight, arm.zRot, (0.12F + 0.15F * out) * (dragged.left() ? -1 : 1));
		// pose() does it after the animations
		if (!animated && model instanceof PlayerModel<?> player) ModelAnimator.outerLayers(player, moved);
		return moved;
	}

	public static void body(Entity entity, PoseStack pose) {
		DraggedWeapon dragged = drawn(entity);
		if (dragged != null) dragged.body.set(pose.last().pose());
	}

	// pose is the hand's, turns the item in the fist so its tip ends up on the ground
	public static void item(LivingEntity entity, ItemStack stack, HumanoidArm side, PoseStack pose) {
		DraggedWeapon dragged = drawn(entity);
		if (dragged != null && side == entity.getMainArm()) dragged.turn(stack, side == HumanoidArm.RIGHT, pose);
	}

	private void turn(ItemStack stack, boolean right, PoseStack pose) {
		// all of it in model space, so it's the same in the inventory and in shadows
		Matrix4f hand = body.invert(new Matrix4f()).mul(pose.last().pose());
		Vector3f grip = new Vector3f(right ? -1 / 16F : 1 / 16F, 0.625F, -0.125F);
		Vector3f blade = BladeSampler.inHand(holder, stack, right).transformPosition(BladeSampler.drawnLine(holder, stack, right).line().tip(), new Vector3f());
		hand.transformDirection(blade.sub(grip));
		float far = blade.length();
		float drop = SOLE - height / body.getScale(new Vector3f()).y - hand.transformPosition(grip, new Vector3f()).y;
		float flat = (float) DragTip.flat(drop, far), sin = Mth.sin(angle) * (right ? -1 : 1), cos = Mth.cos(angle);
		Vector3f way = new Vector3f(sin * flat, (float) DragTip.down(drop, far), cos * flat);
		// tipping it over sideways only, so the edge stays down
		Matrix3f turn = facing(way, new Vector3f(cos, 0, -sin)).mul(facing(blade, new Vector3f(1, 0, 0)).transpose());
		Matrix3f space = new Matrix3f(hand);
		Quaternionf turned = space.invert(new Matrix3f()).mul(turn).mul(space).getNormalizedRotation(new Quaternionf());
		pose.translate(grip.x, grip.y, grip.z);
		pose.mulPose(new Quaternionf().slerp(turned, share));
		pose.translate(-grip.x, -grip.y, -grip.z);
	}

	private static Matrix3f facing(Vector3f along, Vector3f side) {
		Vector3f y = along.normalize(new Vector3f());
		Vector3f x = y.mul(-side.dot(y), new Vector3f()).add(side).normalize();
		return new Matrix3f(x, y, x.cross(y, new Vector3f()));
	}
}
