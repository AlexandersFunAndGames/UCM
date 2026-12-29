package com.alexander.ucm.anim.molang;

import com.google.common.collect.MapMaker;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

public final class SentQuery {
	private static final Map<Entity, Map<ResourceLocation, SentQuery>> SENT = new MapMaker().weakKeys().makeMap();

	private final boolean flag;
	private float before, now, next;
	private int tick;

	public SentQuery(float value, boolean flag, int tick) {
		this.flag = flag;
		this.tick = tick;
		before = now = next = value;
	}

	public static void set(Entity entity, ResourceLocation id, float value, boolean flag) {
		Map<ResourceLocation, SentQuery> values = SENT.computeIfAbsent(entity, e -> new HashMap<>());
		SentQuery known = values.get(id);
		if (known == null || known.flag != flag) values.put(id, new SentQuery(value, flag, entity.tickCount));
		else known.set(value, entity.tickCount);
	}

	static float get(Entity entity, ResourceLocation id, float partialTick) {
		Map<ResourceLocation, SentQuery> values = SENT.get(entity);
		SentQuery sent = values == null ? null : values.get(id);
		return sent == null ? 0 : sent.at(entity.tickCount, partialTick);
	}

	public static void forget(Entity entity) {
		SENT.remove(entity);
	}

	public static void clear() {
		SENT.clear();
	}

	public void set(float value, int tick) {
		// nothing read it lately, an old value would show at the start of a play
		if (tick - this.tick > 1) before = now = value;
		else advance(tick);
		next = value;
		this.tick = tick;
	}

	public float at(int tick, float partialTick) {
		advance(tick);
		return flag ? next : Mth.lerp(partialTick, before, now);
	}

	// packets come mid tick, so a new value waits for the next one
	private void advance(int tick) {
		if (tick == this.tick) return;
		before = tick - this.tick == 1 ? now : next;
		now = next;
		this.tick = tick;
	}
}
