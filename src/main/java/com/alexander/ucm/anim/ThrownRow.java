package com.alexander.ucm.anim;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.move.ThrownWeapon;
import com.alexander.ucm.platform.PlatformHelper;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// a thrown weapon can outlive the animation
public final class ThrownRow implements ThrownWeapon.Thrower {
	private static final Map<Player, ThrownRow> OUT = new HashMap<>();
	private final Player owner;
	private final ThrownWeapon weapon;
	// a reload makes new rows, so keep the id and index
	private final ResourceLocation animation;
	private final int index;
	private final Playing playing;
	private final long pass;
	private final Map<String, Object> given;

	private ThrownRow(Player owner, Playing playing, HitboxRow row, long pass, Map<String, Object> given) {
		this.owner = owner;
		this.pass = pass;
		this.given = given;
		animation = playing.animation().id();
		this.playing = playing;
		index = row.index();
		weapon = new ThrownWeapon(owner, row.hit(), this);
	}

	static void start(Player player, Playing playing, HitboxRow row, long pass, Map<String, Object> given) {
		if (player.isSpectator() || Hits.held(player, InteractionHand.MAIN_HAND).isEmpty() || threw(player)) return;
		ThrownRow thrown = new ThrownRow(player, playing, row, pass, given);
		if (player.level().addFreshEntity(thrown.weapon)) OUT.put(player, thrown);
	}

	@Nullable
	public static ThrownWeapon out(Player player) {
		ThrownRow thrown = OUT.get(player);
		if (thrown == null) return null;
		if (thrown.weapon.lasts() && thrown.hitbox() != null) return thrown.weapon;
		thrown.weapon.discard();
		OUT.remove(player);
		return null;
	}

	public static boolean threw(Player player) {
		return out(player) != null;
	}

	public static void recall(Player player) {
		ThrownWeapon weapon = out(player);
		if (weapon != null) weapon.recall();
	}

	@Nullable
	private AnimationHitbox hitbox() {
		AnimationHitbox hitbox = Animator.hitbox(animation, index);
		if (hitbox == null) return null;
		HitboxRow row = playing.row(hitbox);
		return row == null || row.hit().thrown() == null ? null : hitbox;
	}

	@Override
	public boolean flying(ThrownWeapon weapon) {
		return out(owner) == weapon;
	}

	@Override
	public boolean canHit(LivingEntity target, Vec3 from) {
		HitboxRow row = playing.row(hitbox());
		return row.canTarget(owner, target) && (row.throughWalls() || Hits.seen(owner, from, target.getBoundingBox()));
	}

	@Override
	public void met(List<LivingEntity> targets, IntSet struck, Vec3 way, Strike strike) {
		if (targets.isEmpty()) return;
		AnimationHitbox hitbox = hitbox();
		Map<String, Object> values = Scripts.current().animationValues().getOrDefault(animation, AnimationValues.NONE).with(given);
		for (LivingEntity target : targets) {
			// earlier actions can kill the thrower or remove the weapon
			if (!flying(weapon)) return;
			if (!playing.row(hitbox).canTarget(owner, target) || !struck.add(target.getId())) continue;
			Animator.thrownHit(owner, animation, playing.number(), pass, target);
			hitbox.run(owner, target, struck.size() == 1, way, strike, values, PlatformHelper.getInstance().stepBudget());
		}
	}

	static void forget(Entity entity) {
		OUT.remove(entity);
	}

	static void clear() {
		OUT.clear();
	}
}
