package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.attack.AttackBlockers;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.MoveRecallPayload;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public final class LocalMoves {
	public static final KeyMapping[] KEYS = IntStream.rangeClosed(1, 4)
		.mapToObj(i -> new KeyMapping("key.ucm.move_" + i, InputConstants.UNKNOWN.getValue(), "key.categories.ucm"))
		.toArray(KeyMapping[]::new);
	private static boolean using;
	private static boolean useTaken;

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.isPaused()) return;
		EmptyHands.tick(player);
		boolean usePressed = mc.options.keyUse.isDown() && !using;
		using = mc.options.keyUse.isDown();
		if (!using) useTaken = false;
		if (usePressed && EmptyHands.canRecall()) {
			PacketDistributor.sendToServer(new MoveRecallPayload());
			useTaken = true;
		}
		for (KeyMapping key : KEYS) drain(key);
		if (Hits.stunned(player) || !player.isUsingItem() && handles(mc)) drain(mc.options.keyAttack);
	}

	private static void drain(KeyMapping key) {
		while (key.consumeClick());
	}

	public static boolean handles(Minecraft mc) {
		return !mc.player.isSpectator() && EmptyHands.has(mc.player) && AttackBlockers.allows(mc.player);
	}

	static boolean swings(Minecraft mc, BooleanSupplier enemyNear) {
		if (mc.hitResult instanceof EntityHitResult hit) return Hits.fighter(hit.getEntity() instanceof PartEntity<?> part ? part.getParent() : hit.getEntity());
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return true;
		if (UCMClientConfig.SWING_THROUGH_GRASS.get() && mc.level.getBlockState(hit.getBlockPos()).getCollisionShape(mc.level, hit.getBlockPos()).isEmpty()) return true;
		return !mc.gameMode.isDestroying() && UCMClientConfig.ATTACK_NEAR_ENEMIES.get() && enemyNear.getAsBoolean();
	}

	static List<Move.Area> near(LocalPlayer player, @Nullable Weapon held, Move.Hit hit) {
		float reach = switch (hit.area().shape()) {
			case BLADE -> Hits.reach(player, held, hit);
			case THROWN -> Math.min(hit.area().range(), (float) player.entityInteractionRange());
			default -> 0;
		};
		return reach == 0 ? hit.path(0, 1) : List.of(new Move.Area(Move.Shape.ARC, reach, 90, Vec3.ZERO, Vec3.ZERO, 0, 0));
	}

	static void swingArm(LocalPlayer player, InteractionHand hand) {
		if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		// an empty off hand arm never gets drawn
		player.swing(player.getItemInHand(hand).isEmpty() ? InteractionHand.MAIN_HAND : hand, false);
	}

	static float heading(LocalPlayer player, Move.Movement movement) {
		return movement.body() ? player.yBodyRot : player.getYRot();
	}

	static void start(LocalPlayer player, Move.Movement movement, float heading) {
		if (movement.reset()) player.setDeltaMovement(Vec3.ZERO);
		player.addDeltaMovement(movement.push(heading, player.getXRot()));
	}

	static void go(LocalPlayer player, Vec3 way, boolean floats) {
		player.setDeltaMovement(way.x, floats ? way.y : player.getDeltaMovement().y, way.z);
	}

	static void settle(LocalPlayer player, boolean floats) {
		player.setDeltaMovement(0, floats ? 0 : player.getDeltaMovement().y, 0);
	}

	static List<LivingEntity> bladed(LocalPlayer player, float pitch, Move.Hit hit, float reach, List<Blade> swing, Predicate<LivingEntity> wanted) {
		if (swing.isEmpty()) return List.of();
		return Hits.struck(player, pitch, swing, reach, e -> Hits.along(player, hit, reach, e.getBoundingBox(), 0) && wanted.test(e));
	}

	public static void stunned() {
		LocalAttacks.stunned();
		EmptyHands.stopWaiting();
	}

	public static void input(Input input) {
		if (Hits.stunned(Minecraft.getInstance().player)) {
			input.forwardImpulse = 0;
			input.leftImpulse = 0;
			input.jumping = false;
			return;
		}
		if (!LocalRows.out) return;
		input.forwardImpulse *= LocalRows.input;
		input.leftImpulse *= LocalRows.input;
		if (LocalRows.input == 0 || LocalRows.following) input.jumping = false;
	}

	// the mouse turns you every frame, the lock has to hold every frame too
	public static void holdTurn() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !LocalRows.out || !LocalRows.locked) return;
		player.setYRot(LocalRows.yaw);
		player.setXRot(LocalRows.pitch);
	}

	public static boolean blocksUse() {
		return useTaken;
	}

	public static void reset() {
		useTaken = false;
		using = false;
		EmptyHands.clear();
		HitFeedback.reset();
		CameraRows.reset();
	}

	private LocalMoves() {
	}
}
