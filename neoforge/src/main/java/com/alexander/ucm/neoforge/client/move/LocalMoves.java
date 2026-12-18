package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.move.Timeline;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.MoveHitPayload;
import com.alexander.ucm.neoforge.MoveStartPayload;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LocalMoves {
	private static final Map<ResourceLocation, Long> READY = new HashMap<>();
	@Nullable
	private static Timeline timeline;
	@Nullable
	private static ResourceLocation animation;
	@Nullable
	private static Weapon weapon;
	@Nullable
	private static List<Move> list;
	@Nullable
	private static Move queued;
	private static int queuedIndex;
	private static int combo;
	private static long ended;
	private static int sequence;
	private static float yaw;
	private static float pitch;

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.isPaused()) return;
		if (timeline != null) {
			if (!player.isAlive() || ClientMoves.moves().weapon(player.getMainHandItem()) != weapon) {
				drop(player);
			} else {
				if (timeline.advance()) phaseStarted(player);
				if (timeline.done()) finish(player);
			}
		}
		boolean stunned = Hits.stunned(player);
		if (!stunned && (!handles(mc) || player.isUsingItem())) return;
		Weapon held = ClientMoves.moves().weapon(player.getMainHandItem());
		while (mc.options.keyAttack.consumeClick()) {
			if (!stunned) click(player, held);
		}
	}

	public static boolean handles(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player.isSpectator() || ClientMoves.moves().weapon(player.getMainHandItem()) == null) return false;
		if (mc.hitResult instanceof EntityHitResult hit) return Hits.fighter(hit.getEntity());
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return true;
		return mc.level.getBlockState(hit.getBlockPos()).getCollisionShape(mc.level, hit.getBlockPos()).isEmpty();
	}

	private static void click(LocalPlayer player, Weapon held) {
		if (queued != null || timeline != null && !timeline.phase().combo()) return;
		long now = player.level().getGameTime();
		List<Move> current = held.combo(state(player));
		if (current != list || timeline == null && now - ended > held.comboReset()) combo = 0;
		weapon = held;
		list = current;
		int index = combo % current.size();
		Move move = current.get(index);
		if (READY.getOrDefault(move.id(), 0L) > now) return;
		combo = index + 1;
		if (timeline == null) {
			start(player, move, index);
		} else {
			queued = move;
			queuedIndex = index;
		}
	}

	private static Weapon.State state(LocalPlayer player) {
		if (!player.onGround() && !player.isInWater()) return Weapon.State.AIR;
		if (player.isSprinting()) return Weapon.State.SPRINT;
		return player.isShiftKeyDown() ? Weapon.State.SNEAK : Weapon.State.ATTACK;
	}

	private static void start(LocalPlayer player, Move move, int index) {
		if (Hits.stunned(player) || READY.getOrDefault(move.id(), 0L) > player.level().getGameTime()) return;
		timeline = new Timeline(move, player.getAttributeValue(Attributes.ATTACK_SPEED));
		player.resetAttackStrengthTicker();
		PacketDistributor.sendToServer(new MoveStartPayload(move.id(), index, ++sequence));
		phaseStarted(player);
	}

	private static void phaseStarted(LocalPlayer player) {
		Move.Phase phase = timeline.phase();
		yaw = player.getYRot();
		pitch = player.getXRot();
		if (phase.animation() != null) {
			if (animation != null && !animation.equals(phase.animation())) ClientAnimations.stop(player.level().getGameTime(), player.getId(), animation, PlayerMoves.FADE);
			ClientAnimations.play(player.level(), new AnimationPlayPayload(player.getId(), phase.animation(), 0, 1, PlayerMoves.FADE, PlayerMoves.FADE));
			animation = phase.animation();
		}
		if (phase.movement() != null) player.addDeltaMovement(impulse(player, phase.movement()));
		if (phase.hit() == null || Hits.stunned(player)) return;
		List<Integer> targets = Hits.targets(player, phase.hit()).stream().map(Entity::getId).toList();
		if (!targets.isEmpty()) PacketDistributor.sendToServer(new MoveHitPayload(sequence, timeline.index(), targets));
	}

	private static Vec3 impulse(LocalPlayer player, Move.Movement movement) {
		float angle = (movement.body() ? player.yBodyRot : player.getYRot()) * Mth.DEG_TO_RAD;
		Vec3 flat = new Vec3(-Mth.sin(angle), 0, Mth.cos(angle));
		Vec3 forward = movement.body() ? flat : player.getLookAngle();
		Vec3 right = new Vec3(-flat.z, 0, flat.x);
		Vec3 push = movement.impulse();
		return forward.scale(push.x).add(0, push.y, 0).add(right.scale(push.z));
	}

	private static void finish(LocalPlayer player) {
		Move move = timeline.move();
		long now = player.level().getGameTime();
		if (move.cooldown() > 0) READY.put(move.id(), now + move.cooldown());
		stop(player);
		ended = now;
		if (queued == null) return;
		Move next = queued;
		queued = null;
		start(player, next, queuedIndex);
	}

	private static void stop(LocalPlayer player) {
		if (animation != null) ClientAnimations.stop(player.level().getGameTime(), player.getId(), animation, PlayerMoves.FADE);
		timeline = null;
		animation = null;
	}

	private static void drop(LocalPlayer player) {
		stop(player);
		queued = null;
		combo = 0;
	}

	public static void cancel(int echoed) {
		if (timeline != null && echoed == sequence) drop(Minecraft.getInstance().player);
	}

	public static void stunned() {
		drop(Minecraft.getInstance().player);
	}

	public static void input(Input input) {
		if (Hits.stunned(Minecraft.getInstance().player)) {
			input.forwardImpulse = 0;
			input.leftImpulse = 0;
			input.jumping = false;
			return;
		}
		if (timeline == null || timeline.phase().movement() == null) return;
		float scale = timeline.phase().movement().input();
		input.forwardImpulse *= scale;
		input.leftImpulse *= scale;
		if (scale == 0) input.jumping = false;
	}

	public static void holdTurn() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || timeline == null || timeline.phase().movement() == null || timeline.phase().movement().turn()) return;
		player.setYRot(yaw);
		player.setXRot(pitch);
	}

	@Nullable
	public static Timeline timeline() {
		return timeline;
	}

	public static void reset() {
		READY.clear();
		timeline = null;
		animation = null;
		weapon = null;
		list = null;
		queued = null;
		combo = 0;
		ended = 0;
	}

	private LocalMoves() {
	}
}
