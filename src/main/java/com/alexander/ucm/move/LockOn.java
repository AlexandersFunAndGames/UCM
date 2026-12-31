package com.alexander.ucm.move;

import com.alexander.ucm.platform.PlatformHelper;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

// what a player is locked onto. only their own client hears of it
public final class LockOn {
	public static final int NOBODY = -1;
	public static final LockOn NONE = new LockOn(NOBODY, false);
	public static final StreamCodec<ByteBuf, LockOn> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, LockOn::target,
		ByteBufCodecs.BOOL, LockOn::lost,
		LockOn::new);
	// degrees, how far off the crosshair a target can be
	public static final float CONE = 60;
	private static final int HIDDEN = 40;

	private final int target;
	// the target died or left, the client may want another one
	private final boolean lost;
	private int hidden;

	private LockOn(int target, boolean lost) {
		this.target = target;
		this.lost = lost;
	}

	public int target() {
		return target;
	}

	public boolean lost() {
		return lost;
	}

	public static LockOn of(Player player) {
		return PlatformHelper.getInstance().lockOn(player);
	}

	@Nullable
	public static LivingEntity target(Player player) {
		LockOn lock = of(player);
		return !lock.lost && player.level().getEntity(lock.target) instanceof LivingEntity target && target.isAlive() ? target : null;
	}

	public static void lock(Player player, LivingEntity target) {
		PlatformHelper.getInstance().lockOn(player, new LockOn(target.getId(), false));
	}

	public static void letGo(Player player) {
		if (of(player) != NONE) PlatformHelper.getInstance().lockOn(player, NONE);
	}

	// from the key, anything can be in there
	public static void request(ServerPlayer player, int id) {
		if (id == NOBODY) {
			letGo(player);
			return;
		}
		double range = PlatformHelper.getInstance().lockOnRange();
		if (!player.isAlive() || player.isSpectator() || !(player.level().getEntity(id) instanceof LivingEntity target)) return;
		// locking again would start the hidden count over
		if (target == target(player)) return;
		// the client sees it where it was a moment ago
		if (Hits.canTarget(player, target) && !target.isInvisibleTo(player) && Hits.apart(player, target) <= range + Hits.SLACK
			&& (Hits.seen(player, target) || Hits.past(player, target).stream().anyMatch(box -> Hits.seen(player, box)))) lock(player, target);
	}

	public static void tick(Player player) {
		LockOn lock = of(player);
		if (lock.target == NOBODY || lock.lost) return;
		if (!player.isAlive() || player.isSpectator()) {
			letGo(player);
			return;
		}
		LivingEntity target = target(player);
		if (target == null) {
			PlatformHelper.getInstance().lockOn(player, new LockOn(lock.target, true));
			return;
		}
		lock.hidden = target.isInvisibleTo(player) || !Hits.seen(player, target) ? lock.hidden + 1 : 0;
		if (lock.hidden >= HIDDEN || Hits.apart(player, target) > PlatformHelper.getInstance().lockOnRange() * 1.25) letGo(player);
	}
}
