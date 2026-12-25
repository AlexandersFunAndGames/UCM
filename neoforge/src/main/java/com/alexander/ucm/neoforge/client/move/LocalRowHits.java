package com.alexander.ucm.neoforge.client.move;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.AnimationHitPayload;
import com.alexander.ucm.neoforge.client.anim.BladeSampler;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

// the server only runs a player's hitbox rows for hits reported from here, thrown ones it does alone
final class LocalRowHits {
	record Struck(int row, long pass) {
	}

	static void check(LocalPlayer player, Playing playing, List<Pass> passes, Map<Struck, IntSet> struck) {
		if (player.isSpectator()) return;
		Animation animation = playing.animation();
		struck.keySet().removeIf(old -> old.pass() < passes.getFirst().index());
		for (Pass pass : passes) {
			for (HitboxRow row : ClientAnimations.hitboxes(playing)) {
				if (!row.out(pass)) continue;
				Struck key = new Struck(row.index(), pass.index());
				IntSet done = struck.getOrDefault(key, IntSet.of());
				Predicate<LivingEntity> wanted = e -> !done.contains(e.getId()) && Hits.targetable(player, e) && row.canHit(player, e);
				List<LivingEntity> found = row.blade() ? blade(player, playing, row, pass, wanted) : Hits.targets(player, row.path(pass), wanted);
				if (found.isEmpty()) continue;
				List<Integer> targets = found.stream().map(LivingEntity::getId).toList();
				struck.computeIfAbsent(key, k -> new IntOpenHashSet()).addAll(targets);
				PacketDistributor.sendToServer(new AnimationHitPayload(animation.id(), playing.number(), row.index(), targets));
			}
		}
	}

	static void release(LocalPlayer player, Playing playing, List<Pass> passes) {
		if (player.isSpectator() || player.getMainHandItem().isEmpty() || EmptyHands.has(player)) return;
		for (Pass pass : passes) {
			for (HitboxRow row : ClientAnimations.hitboxes(playing)) {
				if (row.leaves(pass)) EmptyHands.threw(player);
			}
		}
	}

	private static List<LivingEntity> blade(LocalPlayer player, Playing playing, HitboxRow row, Pass pass, Predicate<LivingEntity> wanted) {
		Move.Hit hit = row.hit();
		float from = (float) Math.max(pass.from(), row.from()), to = (float) Math.min(pass.to(), row.to());
		InteractionHand hand = Hits.hand(player, hit.hand());
		List<Blade> swing = BladeSampler.sample(player, hand, playing.animation(), playing.values(), from, to, Math.max(1, Mth.ceil((to - from) * 160)));
		return LocalMoves.bladed(player, playing.tilt(player.getXRot()), hit, Hits.reach(player, ClientMoves.moves().weapon(player), hit), swing, wanted);
	}

	private LocalRowHits() {
	}
}
