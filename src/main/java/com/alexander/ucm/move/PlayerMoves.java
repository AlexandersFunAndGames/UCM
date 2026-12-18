package com.alexander.ucm.move;

import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.platform.PlatformHelper;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PlayerMoves {
	public static final int FADE = 3;
	private static final int SLACK = 2;
	private static final Map<Player, State> STATES = new HashMap<>();

	private static final class State {
		private final Map<ResourceLocation, Long> ready = new HashMap<>();
		private final IntSet hit = new IntOpenHashSet();
		@Nullable
		private Timeline timeline;
		@Nullable
		private ResourceLocation animation;
		@Nullable
		private Weapon weapon;
		private int next;
		private long ended;
		private long started;
		private int sequence;
	}

	public static boolean start(Player player, Move move, int index, int sequence) {
		if (!player.isAlive() || player.isSpectator() || Hits.stunned(player)) return false;
		Weapon weapon = Scripts.current().moves().weapon(player.getMainHandItem());
		if (weapon == null || !weapon.has(move, index)) return false;
		State state = STATES.computeIfAbsent(player, p -> new State());
		long now = player.level().getGameTime();
		if (state.ready.getOrDefault(move.id(), 0L) - SLACK > now) return false;
		boolean chained = index == state.next && weapon == state.weapon && (state.timeline != null || now - state.ended <= weapon.comboReset() + SLACK);
		if (index != 0 && !chained) return false;
		if (state.timeline != null) {
			if (!state.timeline.comboOpen(SLACK)) return false;
			end(player, state);
		}
		state.timeline = new Timeline(move, player.getAttributeValue(Attributes.ATTACK_SPEED));
		state.weapon = weapon;
		state.next = index + 1;
		state.started = now;
		state.sequence = sequence;
		state.hit.clear();
		player.resetAttackStrengthTicker();
		phaseStarted(player, state);
		return true;
	}

	public static void tick(Player player) {
		State state = STATES.get(player);
		if (state == null || state.timeline == null) return;
		if (!player.isAlive()) {
			end(player, state);
			return;
		}
		if (Scripts.current().moves().weapon(player.getMainHandItem()) != state.weapon) {
			cancel(player, state);
			state.next = 0;
			return;
		}
		if (state.started == player.level().getGameTime()) return;
		if (state.timeline.advance()) phaseStarted(player, state);
		if (state.timeline.done()) end(player, state);
	}

	public static void hit(Player player, int sequence, int phase, List<Integer> targets) {
		if (!player.isAlive() || player.isSpectator()) return;
		State state = STATES.get(player);
		if (state == null || state.timeline == null || state.sequence != sequence || !state.timeline.near(phase, SLACK)) return;
		Move.Hit hit = state.timeline.move().phases().get(phase).hit();
		if (hit == null) return;
		Vec3 eye = player.getEyePosition();
		AABB self = player.getBoundingBox();
		for (int id : targets) {
			if (!(player.level().getEntity(id) instanceof LivingEntity target) || !Hits.canTarget(player, target)) continue;
			if (!Hits.inside(hit, eye, player.getYRot(), self, target.getBoundingBox().inflate(Hits.SLACK)) || !Hits.seen(player, target) || !state.hit.add(id)) continue;
			Hits.attack(player, target, hit);
		}
	}

	public static void interrupt(Player player) {
		State state = STATES.get(player);
		if (state == null || state.timeline == null) return;
		end(player, state);
		state.next = 0;
	}

	@Nullable
	public static Timeline timeline(Player player) {
		State state = STATES.get(player);
		return state == null ? null : state.timeline;
	}

	private static void phaseStarted(Player player, State state) {
		ResourceLocation id = state.timeline.phase().animation();
		if (id == null) return;
		if (state.animation != null && !state.animation.equals(id)) Animator.stopToOthers(player, state.animation, FADE);
		Animator.playToOthers(player, Scripts.current().animation(id), FADE);
		state.animation = id;
	}

	private static void end(Player player, State state) {
		Move move = state.timeline.move();
		state.ended = player.level().getGameTime();
		if (move.cooldown() > 0) state.ready.put(move.id(), state.ended + move.cooldown());
		if (state.animation != null) Animator.stopToOthers(player, state.animation, FADE);
		state.timeline = null;
		state.animation = null;
	}

	private static void cancel(Player player, State state) {
		end(player, state);
		if (player instanceof ServerPlayer serverPlayer) PlatformHelper.getInstance().cancelMove(serverPlayer, state.sequence);
	}

	public static void endAll() {
		STATES.forEach((player, state) -> {
			if (state.timeline != null) cancel(player, state);
		});
	}

	public static void forget(Player player) {
		STATES.remove(player);
	}

	private PlayerMoves() {
	}
}
