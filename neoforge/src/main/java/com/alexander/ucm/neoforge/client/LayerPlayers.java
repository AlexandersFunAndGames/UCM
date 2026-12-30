package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.neoforge.api.client.LayerPlayer;
import com.alexander.ucm.neoforge.api.client.Playing;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class LayerPlayers {
	private static final Map<ResourceLocation, LayerPlayer> players = new ConcurrentHashMap<>();

	public static void register(ResourceLocation type, LayerPlayer player) {
		if (players.putIfAbsent(type, player) != null) throw new IllegalStateException("layer type " + type + " already has a player");
	}

	// null when nothing plays the type or there's nothing to stop later
	@Nullable
	public static Runnable play(EffectFile.Custom layer, EffectLife life, @Nullable Entity entity, Vec3 position, @Nullable Entity source,
			boolean held, float since) {
		LayerPlayer player = players.get(layer.type());
		return player == null ? null : player.play(new Played(layer.data(), entity, position, source, held, since, life));
	}

	private record Played(Object data, @Nullable Entity entity, Vec3 position, @Nullable Entity source, boolean held, float since, EffectLife life)
			implements Playing {
		@Override
		public float value(String name) {
			return life.value(name);
		}
	}
}
