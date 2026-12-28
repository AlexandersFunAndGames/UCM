package com.alexander.ucm.script.node;

import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;

public final class Cracks {
	// clients drop a crack that isn't sent again for 400 ticks
	private static final int REFRESH = 200;
	private static final Map<At, Crack> ACTIVE = new HashMap<>();

	static void show(ServerLevel level, BlockPos pos, int stage, double seconds) {
		At at = new At(level, pos);
		if (stage < 0) ACTIVE.remove(at);
		else ACTIVE.put(at, new Crack(stage, level.getServer().getTickCount() + (long) Math.ceil(seconds * 20)));
		level.destroyBlockProgress(breakerId(pos), pos, stage);
	}

	static void clear(ServerLevel level, BlockPos pos) {
		if (ACTIVE.remove(new At(level, pos)) != null) level.destroyBlockProgress(breakerId(pos), pos, -1);
	}

	public static void tick(MinecraftServer server) {
		if (ACTIVE.isEmpty()) return;
		long now = server.getTickCount();
		ACTIVE.entrySet().removeIf(entry -> {
			At at = entry.getKey();
			Crack crack = entry.getValue();
			boolean done = now >= crack.ends;
			if (done || (crack.ends - now) % REFRESH == 0) at.level.destroyBlockProgress(breakerId(at.pos), at.pos, done ? -1 : crack.stage);
			return done;
		});
	}

	public static void forget(ServerLevel level) {
		ACTIVE.keySet().removeIf(at -> at.level == level);
	}

	public static void forgetAll() {
		ACTIVE.clear();
	}

	// negative so it can't be an entity's id
	private static int breakerId(BlockPos pos) {
		return -1 - ((int) HashCommon.mix(pos.asLong()) >>> 1);
	}

	private record At(ServerLevel level, BlockPos pos) {
	}

	private record Crack(int stage, long ends) {
	}
}
