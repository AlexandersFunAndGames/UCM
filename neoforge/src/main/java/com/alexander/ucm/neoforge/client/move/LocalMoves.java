package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.mixin.KeyMappingAccessor;
import com.alexander.ucm.mixin.MultiPlayerGameModeAccessor;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Carry;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.move.Timeline;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.AnimationPlayPayload;
import com.alexander.ucm.neoforge.MoveBranchPayload;
import com.alexander.ucm.neoforge.MoveHitPayload;
import com.alexander.ucm.neoforge.MoveKeyPayload;
import com.alexander.ucm.neoforge.MoveLandPayload;
import com.alexander.ucm.neoforge.MoveRecallPayload;
import com.alexander.ucm.neoforge.MoveReleasePayload;
import com.alexander.ucm.neoforge.MoveStartPayload;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.FirstPerson;
import com.alexander.ucm.platform.PlatformHelper;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntRBTreeSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSortedSet;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public final class LocalMoves {
	public static final KeyMapping[] KEYS = IntStream.rangeClosed(1, 4)
		.mapToObj(i -> new KeyMapping("key.ucm.move_" + i, InputConstants.UNKNOWN.getValue(), "key.categories.ucm"))
		.toArray(KeyMapping[]::new);
	private static final Map<ResourceLocation, Long> READY = new HashMap<>();
	private static final Map<Integer, IntSet> HIT = new HashMap<>();
	private static final IntSortedSet HIT_PHASES = new IntRBTreeSet();
	private static final LongArrayList LANDED = new LongArrayList();
	private static final Carry CARRY = new Carry();
	@Nullable
	private static Timeline timeline;
	@Nullable
	private static ResourceLocation animation;
	@Nullable
	private static Weapon weapon;
	@Nullable
	private static List<Move> list;
	private static int early = -1;
	private static int combo;
	private static long ended;
	private static int sequence;
	private static int played;
	private static int running;
	private static long busyUntil;
	@Nullable
	private static Move replaced;
	private static boolean jumped;
	private static boolean following;
	private static boolean floats;
	private static Vec3 reached = Vec3.ZERO;
	private static Vec3 aimed = Vec3.ZERO;
	private static int aimedTick;
	private static float heading;
	private static float yaw;
	private static float pitch;
	private static int held;
	private static int released;
	private static boolean holdUsed;
	private static boolean using;
	private static boolean usePressed;
	private static float[] sent = new float[0];
	private static boolean thrown;
	private static int thrownBy;
	private static boolean outBefore;
	private static boolean useTaken;

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.isPaused()) return;
		((MultiPlayerGameModeAccessor) mc.gameMode).ucm$ensureHasSentCarriedItem();
		EmptyHands.tick(player);
		boolean down = mc.options.keyAttack.isDown();
		released = down ? 0 : held;
		held = down ? held + 1 : 0;
		if (!down) holdUsed = false;
		usePressed = mc.options.keyUse.isDown() && !using;
		using = mc.options.keyUse.isDown();
		if (!using) useTaken = false;
		if (usePressed && EmptyHands.canRecall()) {
			PacketDistributor.sendToServer(new MoveRecallPayload());
			usePressed = false;
			useTaken = true;
		}
		if (player.onGround() && player.getDeltaMovement().y <= 0) jumped = false;
		if (timeline != null) {
			if (!player.isAlive() || ClientMoves.moves().weapon(player) != weapon) {
				drop(player);
			} else {
				if (timeline.phase().land() && (player.onGround() || player.isInLiquid())) {
					timeline.land(timeline.index());
					PacketDistributor.sendToServer(new MoveLandPayload(running, timeline.index()));
				}
				if (timeline.advance()) phaseStarted(player);
				else if (!timeline.done()) {
					follow(player);
					hits(player);
				}
				if (timeline.done()) {
					LocalRows.report(player, animation);
					finish(player);
				}
			}
		}
		if (ClientMoves.moves().weapon(player) != weapon) busyUntil = 0;
		boolean waiting = waiting(player);
		if (timeline != null && !waiting) branch(player);
		if (early >= 0 && open()) {
			int kept = early;
			early = -1;
			Weapon held = heldWithMoves(player);
			if (kept > 0) key(player, kept);
			else if (held != null && !player.isUsingItem()) click(player, held);
		}
		for (int i = 0; i < KEYS.length; i++) {
			while (KEYS[i].consumeClick()) {
				if (!waiting) key(player, i + 1);
			}
		}
		if (!waiting && (player.isUsingItem() || ((KeyMappingAccessor) mc.options.keyAttack).ucm$getClickCount() == 0 || !handles(mc))) return;
		Weapon held = heldWithMoves(player);
		while (mc.options.keyAttack.consumeClick()) {
			if (!waiting && held != null) click(player, held);
		}
	}

	public static boolean waiting(LocalPlayer player) {
		return Hits.stunned(player) || player.level().getGameTime() < busyUntil;
	}

	@Nullable
	private static Weapon heldWithMoves(LocalPlayer player) {
		Weapon held = ClientMoves.moves().weapon(player);
		return held != null && held.hasMoves() ? held : null;
	}

	public static boolean handles(Minecraft mc) {
		LocalPlayer player = mc.player;
		Weapon held = heldWithMoves(player);
		if (player.isSpectator()) return false;
		if (EmptyHands.has(player)) return true;
		return held != null && swings(mc, () -> enemyNear(player, held));
	}

	static boolean swings(Minecraft mc, BooleanSupplier enemyNear) {
		if (mc.hitResult instanceof EntityHitResult hit) return Hits.fighter(hit.getEntity() instanceof PartEntity<?> part ? part.getParent() : hit.getEntity());
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return true;
		if (UCMClientConfig.SWING_THROUGH_GRASS.get() && mc.level.getBlockState(hit.getBlockPos()).getCollisionShape(mc.level, hit.getBlockPos()).isEmpty()) return true;
		return !mc.gameMode.isDestroying() && UCMClientConfig.ATTACK_NEAR_ENEMIES.get() && enemyNear.getAsBoolean();
	}

	private static boolean enemyNear(LocalPlayer player, Weapon held) {
		for (Move.Phase phase : held.combo(state(player)).get(0).phases()) {
			for (Move.Hit hit : phase.hits()) {
				for (LivingEntity target : Hits.targets(player, near(player, held, hit))) {
					if (Hits.seen(player, target)) return true;
				}
			}
		}
		return false;
	}

	static List<Move.Area> near(LocalPlayer player, @Nullable Weapon held, Move.Hit hit) {
		float reach = switch (hit.area().shape()) {
			case BLADE -> Hits.reach(player, held, hit);
			case THROWN -> Math.min(hit.area().range(), (float) player.entityInteractionRange());
			default -> 0;
		};
		return reach == 0 ? hit.path(hit.after(), hit.before()) : List.of(new Move.Area(Move.Shape.ARC, reach, 90, Vec3.ZERO, Vec3.ZERO, 0));
	}

	private static void branch(LocalPlayer player) {
		long now = player.level().getGameTime();
		for (int phase : HIT_PHASES) {
			if (hitBranch(player, phase, now)) return;
		}
		List<Move.Branch> branches = timeline.phase().branches();
		float at = timeline.progress(timeline.index(), 0);
		for (int i = 0; i < branches.size(); i++) {
			Move.Branch branch = branches.get(i);
			if (at < branch.after() || at > branch.before() || !fired(player, branch.on()) || !meets(player, branch, now)) continue;
			Move move = branch.move() == null ? null : ClientMoves.moves().move(branch.move());
			if (move != null && refused(player, move, now)) continue;
			switch (branch.on()) {
				case CLICK -> Minecraft.getInstance().options.keyAttack.consumeClick();
				case HOLD -> holdUsed = true;
				case KEY_1, KEY_2, KEY_3, KEY_4 -> key(branch.on()).consumeClick();
				case USE -> useTaken = move != null;
			}
			take(player, timeline.index(), i, move);
			return;
		}
	}

	private static boolean hitBranch(LocalPlayer player, int phase, long now) {
		List<Move.Branch> branches = timeline.move().phases().get(phase).branches();
		float at = sent[phase];
		for (int i = 0; i < branches.size(); i++) {
			Move.Branch branch = branches.get(i);
			if (branch.on() != Move.Trigger.HIT || at < branch.after() || at > branch.before() || !meets(player, branch, now)) continue;
			Move move = branch.move() == null ? null : ClientMoves.moves().move(branch.move());
			if (move != null && refused(player, move, now)) continue;
			take(player, phase, i, move);
			return true;
		}
		return false;
	}

	private static void take(LocalPlayer player, int phase, int branch, @Nullable Move move) {
		LocalRows.report(player, animation);
		int from = running;
		running = ++sequence;
		PacketDistributor.sendToServer(new MoveBranchPayload(from, phase, branch, running, played));
		if (move == null) {
			replaced = timeline.move();
			finish(player);
			return;
		}
		int kept = combo;
		replace(player);
		combo = kept;
		run(player, move);
	}

	private static KeyMapping key(Move.Trigger on) {
		return KEYS[on.ordinal() - Move.Trigger.KEY_1.ordinal()];
	}

	private static boolean fired(LocalPlayer player, Move.Trigger on) {
		return switch (on) {
			case CLICK -> !player.isUsingItem() && ((KeyMappingAccessor) Minecraft.getInstance().options.keyAttack).ucm$getClickCount() > 0;
			case HOLD -> held > 0 && !holdUsed;
			case RELEASE -> released > 0;
			case USE -> usePressed;
			case KEY_1, KEY_2, KEY_3, KEY_4 -> !player.isUsingItem() && ((KeyMappingAccessor) key(on)).ucm$getClickCount() > 0;
			case HIT -> false;
			case LAND -> player.onGround() || player.isInLiquid();
		};
	}

	private static boolean meets(LocalPlayer player, Move.Branch branch, long now) {
		Move.Conditions c = branch.conditions();
		boolean falling = !player.onGround() && player.fallDistance > 0 && player.getDeltaMovement().y < 0;
		return (c.ground() == null || c.ground() == player.onGround())
			&& (c.sprinting() == null || c.sprinting() == player.isSprinting())
			&& (c.sneaking() == null || c.sneaking() == player.isShiftKeyDown())
			&& (c.falling() == null || c.falling() == falling)
			&& (branch.on() == Move.Trigger.RELEASE ? released : held) >= c.held()
			&& (c.recentHits() == 0 || recentHits(now, c.within()) >= c.recentHits());
	}

	private static int recentHits(long now, int within) {
		int count = 0;
		for (int i = LANDED.size() - 1; i >= 0 && LANDED.getLong(i) > now - within; i--) count++;
		return count;
	}

	private static boolean weaponBranch(LocalPlayer player, Weapon held, Move.Trigger on) {
		long now = player.level().getGameTime();
		for (int i = 0; i < held.branches().size(); i++) {
			Move.Branch branch = held.branches().get(i);
			if (branch.on() != on || !meets(player, branch, now)) continue;
			Move move = ClientMoves.moves().move(branch.move());
			if (blocked(player, move, now)) continue;
			LocalRows.report(player, animation);
			replace(player);
			weapon = held;
			running = ++sequence;
			PacketDistributor.sendToServer(new MoveBranchPayload(0, 0, i, running, played));
			run(player, move);
			return true;
		}
		return false;
	}

	private static boolean open() {
		return timeline == null || timeline.phase().combo();
	}

	private static boolean cooling(Move move, long now) {
		return READY.getOrDefault(move.id(), 0L) > now || timeline != null && move.cooldown() > 0 && timeline.move().id().equals(move.id());
	}

	private static boolean blocked(LocalPlayer player, Move move, long now) {
		return EmptyHands.has(player) || refused(player, move, now);
	}

	private static boolean refused(LocalPlayer player, Move move, long now) {
		return cooling(move, now) || !PlatformHelper.getInstance().canStart(player, move);
	}

	private static void click(LocalPlayer player, Weapon held) {
		if (!open()) {
			if (timeline.move().earlyClicks()) early = 0;
			return;
		}
		if (weaponBranch(player, held, Move.Trigger.CLICK)) return;
		long now = player.level().getGameTime();
		List<Move> current = held.combo(state(player));
		if (current != list || timeline == null && now - ended > held.comboReset()) combo = 0;
		weapon = held;
		list = current;
		int index = combo % current.size();
		Move move = current.get(index);
		if (blocked(player, move, now)) return;
		LocalRows.report(player, animation);
		replace(player);
		combo = index + 1;
		running = ++sequence;
		PacketDistributor.sendToServer(new MoveStartPayload(move.id(), index, running, played));
		run(player, move);
	}

	private static void key(LocalPlayer player, int number) {
		Weapon held = heldWithMoves(player);
		if (held == null || player.isSpectator() || player.isUsingItem()) return;
		Move move = held.keys().get(number);
		if (!open()) {
			if (move != null && timeline.move().earlyClicks()) early = number;
			return;
		}
		if (weaponBranch(player, held, Move.Trigger.values()[Move.Trigger.KEY_1.ordinal() + number - 1])) return;
		if (move == null || blocked(player, move, player.level().getGameTime())) return;
		LocalRows.report(player, animation);
		replace(player);
		weapon = held;
		running = ++sequence;
		PacketDistributor.sendToServer(new MoveKeyPayload(move.id(), number, running, played));
		run(player, move);
	}

	private static Weapon.State state(LocalPlayer player) {
		if (!player.onGround() && !player.isInWater()) return jumped && player.getDeltaMovement().y > 0 && !player.getAbilities().flying && !player.isFallFlying() ? Weapon.State.JUMP : Weapon.State.AIR;
		if (player.isSprinting()) return Weapon.State.SPRINT;
		return player.isShiftKeyDown() ? Weapon.State.SNEAK : Weapon.State.ATTACK;
	}

	public static void play(ResourceLocation id, int number) {
		LocalPlayer player = Minecraft.getInstance().player;
		played = number;
		busyUntil = 0;
		Move move = ClientMoves.moves().move(id);
		if (move == null) return;
		replace(player);
		weapon = ClientMoves.moves().weapon(player);
		running = -number;
		run(player, move);
	}

	private static void replace(LocalPlayer player) {
		replaced = timeline == null ? null : timeline.move();
		if (replaced != null && replaced.cooldown() > 0) READY.put(replaced.id(), player.level().getGameTime() + replaced.cooldown());
		drop(player);
	}

	private static void run(LocalPlayer player, Move move) {
		timeline = new Timeline(move, Hits.attackSpeed(player, move));
		player.resetAttackStrengthTicker();
		HIT.clear();
		HIT_PHASES.clear();
		sent = new float[move.phases().size()];
		thrown = false;
		outBefore = running > 0 && EmptyHands.has(player);
		boolean model = UCMClientConfig.FIRST_PERSON_MODEL.get() && FirstPerson.allowed(player);
		if (move.phases().stream().noneMatch(phase -> phase.model() ? model : phase.firstPerson() != null)) swingArm(player, Hits.hand(player, move.hand()));
		phaseStarted(player);
	}

	static void swingArm(LocalPlayer player, InteractionHand hand) {
		if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		player.swing(player.getItemInHand(hand).isEmpty() ? InteractionHand.MAIN_HAND : hand, false);
	}

	private static void phaseStarted(LocalPlayer player) {
		Move.Phase phase = timeline.phase();
		yaw = player.getYRot();
		pitch = player.getXRot();
		ResourceLocation played = phase.played();
		if (played != null) {
			if (animation != null && !animation.equals(played)) ClientAnimations.stop(player.level().getGameTime(), player.getId(), animation, PlayerMoves.FADE);
			ClientAnimations.play(player.level(), new AnimationPlayPayload(player.getId(), played, 0, 1, PlayerMoves.FADE, PlayerMoves.END_FADE, Optional.ofNullable(phase.firstPerson()), phase.model(), true, running));
			animation = played;
		}
		if (phase.sound() != null) phase.sound().play(player);
		if (phase.land() && player.getAbilities().flying) {
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}
		if (following) settle(player);
		LocalRows.settle(player);
		reached = aimed = Vec3.ZERO;
		if (phase.movement() != null) {
			heading = heading(player, phase.movement());
			floats = phase.movement().floats(player.onGround());
			start(player, phase.movement(), heading);
		}
		follow(player);
		hits(player);
	}

	static float heading(LocalPlayer player, Move.Movement movement) {
		return movement.body() ? player.yBodyRot : player.getYRot();
	}

	static void start(LocalPlayer player, Move.Movement movement, float heading) {
		if (movement.reset()) player.setDeltaMovement(Vec3.ZERO);
		player.addDeltaMovement(movement.push(heading, player.getXRot()));
	}

	private static void follow(LocalPlayer player) {
		Move.Movement movement = timeline.phase().movement();
		float from = timeline.progress(timeline.index(), 0);
		if (movement == null || !movement.moves(from)) {
			if (following) settle(player);
			return;
		}
		if (player.tickCount != aimedTick) reached = aimed;
		aimedTick = player.tickCount;
		aimed = movement.at(timeline.progress(timeline.index(), 1));
		go(player, Move.Movement.turned(aimed.subtract(reached), heading), floats);
		following = true;
	}

	static void go(LocalPlayer player, Vec3 way, boolean floats) {
		player.setDeltaMovement(way.x, floats ? way.y : player.getDeltaMovement().y, way.z);
	}

	private static void settle(LocalPlayer player) {
		settle(player, floats);
		following = false;
	}

	static void settle(LocalPlayer player, boolean floats) {
		player.setDeltaMovement(0, floats ? 0 : player.getDeltaMovement().y, 0);
	}

	static boolean following() {
		return following;
	}

	private static void hits(LocalPlayer player) {
		List<Move.Hit> hits = timeline.phase().hits();
		if (hits.isEmpty() || Hits.stunned(player)) return;
		List<Integer> targets = new ArrayList<>();
		int phase = timeline.index();
		IntSet struck = HIT.computeIfAbsent(timeline.move().round(phase), round -> new IntOpenHashSet());
		float since = timeline.progress(phase, 0), until = timeline.progress(phase, 1);
		Map<InteractionHand, List<Blade>> swings = new EnumMap<>(InteractionHand.class);
		int freeze = 0;
		float shake = 0;
		for (Move.Hit hit : hits) {
			if (!hit.active(since, until)) continue;
			if (hit.thrown() != null) {
				release(player, phase, since);
				continue;
			}
			boolean blade = hit.area().shape() == Move.Shape.BLADE;
			float reach = blade ? Hits.reach(player, weapon, hit) : 0;
			List<Blade> swing = blade ? swings.computeIfAbsent(Hits.hand(player, hit.hand()), hand -> swing(player, hand, phase)) : List.of();
			List<LivingEntity> found = !blade ? Hits.targets(player, hit.path(Math.max(since, hit.after()), Math.min(until, hit.before())))
				: bladed(player, hit, reach, swing, e -> Hits.canTarget(player, e));
			for (LivingEntity target : found) {
				if (targets.size() == Hits.MAX_TARGETS) break;
				if (struck.contains(target.getId()) || !Hits.seen(player, target)) continue;
				struck.add(target.getId());
				targets.add(target.getId());
				freeze = Math.max(freeze, hit.freeze());
				shake = Math.max(shake, hit.shake());
			}
		}
		if (targets.isEmpty()) return;
		sent[phase] = since;
		HitFeedback.hit(freeze, shake);
		PacketDistributor.sendToServer(new MoveHitPayload(running, phase, targets));
	}

	static List<LivingEntity> bladed(LocalPlayer player, Move.Hit hit, float reach, List<Blade> swing, Predicate<LivingEntity> wanted) {
		if (swing.isEmpty()) return List.of();
		return Hits.struck(player, swing, reach, e -> Hits.along(player, hit, reach, e.getBoundingBox(), 0) && wanted.test(e));
	}

	private static void release(LocalPlayer player, int phase, float since) {
		if (thrown) return;
		thrown = true;
		boolean out = EmptyHands.has(player);
		if (player.getMainHandItem().isEmpty() || out && outBefore) return;
		thrownBy = running;
		sent[phase] = since;
		if (out) return;
		EmptyHands.threw(player);
		PacketDistributor.sendToServer(new MoveReleasePayload(running, phase));
	}

	public static void landed(int sequence, int phase, int hits, int freeze, float shake) {
		boolean current = timeline != null && sequence == running;
		if (current) HIT_PHASES.add(phase);
		if (current || sequence == thrownBy) HitFeedback.interrupted(freeze, shake);
		long now = Minecraft.getInstance().player.level().getGameTime();
		for (int i = 0; i < hits; i++) LANDED.add(now);
		int old = 0;
		while (old < LANDED.size() && LANDED.getLong(old) <= now - Moves.MAX_TICKS) old++;
		LANDED.removeElements(0, old);
	}

	private static List<Blade> swing(LocalPlayer player, InteractionHand hand, int phase) {
		int swing = timeline.move().swing(phase);
		return BladeSampler.tick(player, hand, ClientAnimations.animation(timeline.move().phases().get(swing).animation()), timeline.since(swing));
	}

	private static void finish(LocalPlayer player) {
		Move move = timeline.move();
		long now = player.level().getGameTime();
		if (move.cooldown() > 0) READY.put(move.id(), now + move.cooldown());
		if (following) settle(player);
		stop(player);
		ended = now;
	}

	public static void jumped() {
		jumped = true;
	}

	public static void carry(int sequence, int target) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (!(player.level().getEntity(target) instanceof LivingEntity taken)) return;
		if (timeline != null && sequence == running) CARRY.add(player, taken);
		LocalRows.carry(player, sequence, taken);
	}

	public static void carryAlong() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && !mc.isPaused()) CARRY.tick(mc.player, timeline != null && timeline.phase().carry(), timeline != null && timeline.move().carries(timeline.index()));
	}

	private static void stop(LocalPlayer player) {
		CARRY.clear();
		following = false;
		if (animation != null) ClientAnimations.stop(player.level().getGameTime(), player.getId(), animation, PlayerMoves.END_FADE);
		timeline = null;
		animation = null;
	}

	public static void interrupt() {
		if (timeline != null) replace(Minecraft.getInstance().player);
	}

	private static void drop(LocalPlayer player) {
		if (following) settle(player);
		stop(player);
		early = -1;
		combo = 0;
	}

	public static void cancel(int echoed, int left) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (echoed == running || left == 0) busyUntil = player.level().getGameTime() + left;
		if (echoed == thrownBy) EmptyHands.stopWaiting();
		if (echoed != running) return;
		if (left > 0 && replaced != null && replaced.cooldown() > 0) READY.put(replaced.id(), busyUntil + replaced.cooldown());
		if (timeline != null) drop(player);
	}

	public static void stunned() {
		LocalAttacks.stunned();
		following = false;
		busyUntil = 0;
		EmptyHands.stopWaiting();
		drop(Minecraft.getInstance().player);
	}

	public static void input(Input input) {
		if (Hits.stunned(Minecraft.getInstance().player)) {
			input.forwardImpulse = 0;
			input.leftImpulse = 0;
			input.jumping = false;
			return;
		}
		if (LocalRows.out) slow(input, LocalRows.input, LocalRows.following);
		else if (timeline != null && timeline.phase().movement() != null) slow(input, timeline.phase().movement().input(), following);
	}

	private static void slow(Input input, float scale, boolean following) {
		input.forwardImpulse *= scale;
		input.leftImpulse *= scale;
		if (scale == 0 || following) input.jumping = false;
	}

	public static void holdTurn() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) return;
		if (LocalRows.out) {
			if (!LocalRows.locked) return;
			player.setYRot(LocalRows.yaw);
			player.setXRot(LocalRows.pitch);
		} else if (timeline != null && timeline.phase().movement() != null && !timeline.phase().movement().turn()) {
			player.setYRot(yaw);
			player.setXRot(pitch);
		}
	}

	public static boolean blocksUse() {
		return useTaken;
	}

	@Nullable
	public static Timeline timeline() {
		return timeline;
	}

	public static boolean landing() {
		return timeline != null && timeline.landing(PlayerMoves.SLACK, PlayerMoves.SLACK);
	}

	public static void respawned() {
		LANDED.clear();
		busyUntil = 0;
	}

	public static void reset() {
		READY.clear();
		CARRY.clear();
		LANDED.clear();
		HIT_PHASES.clear();
		useTaken = false;
		held = 0;
		released = 0;
		holdUsed = false;
		using = false;
		usePressed = false;
		following = false;
		timeline = null;
		animation = null;
		weapon = null;
		list = null;
		early = -1;
		combo = 0;
		ended = 0;
		busyUntil = 0;
		thrownBy = 0;
		EmptyHands.clear();
		HitFeedback.reset();
		CameraRows.reset();
	}

	private LocalMoves() {
	}
}
