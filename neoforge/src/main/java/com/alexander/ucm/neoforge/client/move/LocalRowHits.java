package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.neoforge.AnimationHitPayload;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

// the server only runs a player's hitbox rows for hits reported from here, thrown ones it does alone
final class LocalRowHits {
	record Struck(int row, long pass) {
	}

	private record Swing(List<Blade> blades, float pitch, float reach, double seconds) {
		private Strike strike(LocalPlayer player, List<LivingEntity> found) {
			Map<Integer, AABB> boxes = new HashMap<>();
			found.forEach(target -> boxes.put(target.getId(), target.getBoundingBox()));
			return Strike.of(player.getEyePosition(), pitch, player.getYRot(), Hits.scaled(player, blades), reach, seconds, boxes);
		}
	}

	// the last pass that hit someone
	@Nullable
	static Pass check(LocalPlayer player, Playing playing, List<Pass> passes, Map<Struck, IntSet> struck) {
		if (player.isSpectator()) return null;
		Pass hit = null;
		Animation animation = playing.animation();
		struck.keySet().removeIf(old -> old.pass() < passes.getFirst().index());
		for (Pass pass : passes) {
			for (HitboxRow row : ClientAnimations.hitboxes(playing)) {
				if (!row.out(pass)) continue;
				Struck key = new Struck(row.index(), pass.index());
				IntSet done = struck.getOrDefault(key, IntSet.of());
				Predicate<LivingEntity> wanted = e -> !done.contains(e.getId()) && Hits.targetable(player, e) && row.canHit(player, e);
				Swing swing = row.blade() ? swing(player, playing, row, pass) : null;
				List<LivingEntity> found = swing == null ? Hits.targets(player, row.path(pass), wanted)
					: LocalMoves.bladed(player, swing.pitch, row.hit(), swing.reach, swing.blades, wanted);
				if (found.isEmpty()) continue;
				Strike strike = swing == null ? Strike.NONE : swing.strike(player, found);
				List<Integer> targets = found.stream().map(LivingEntity::getId).toList();
				struck.computeIfAbsent(key, k -> new IntOpenHashSet()).addAll(targets);
				PacketDistributor.sendToServer(new AnimationHitPayload(animation.id(), playing.number(), row.index(), targets, strike));
				hit = pass;
			}
		}
		return hit;
	}

	static void release(LocalPlayer player, Playing playing, List<Pass> passes) {
		if (player.isSpectator() || player.getMainHandItem().isEmpty() || EmptyHands.has(player)) return;
		for (Pass pass : passes) {
			for (HitboxRow row : ClientAnimations.hitboxes(playing)) {
				if (row.leaves(pass)) EmptyHands.threw(player);
			}
		}
	}

	private static Swing swing(LocalPlayer player, Playing playing, HitboxRow row, Pass pass) {
		Move.Hit hit = row.hit();
		float from = (float) Math.max(pass.from(), row.from()), to = (float) Math.min(pass.to(), row.to());
		InteractionHand hand = Hits.hand(player, hit.hand());
		List<Blade> blades = BladeSampler.sample(player, hand, playing.animation(), playing.values(player.level().getGameTime()), from, to, Math.max(1, Mth.ceil((to - from) * 160)));
		return new Swing(blades, playing.tilt(player.getXRot()), Hits.reach(player, ClientMoves.moves().weapon(player), hit), (to - from) / playing.speed());
	}

	private LocalRowHits() {
	}
}
