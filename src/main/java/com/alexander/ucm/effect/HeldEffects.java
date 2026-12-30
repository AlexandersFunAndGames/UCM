package com.alexander.ucm.effect;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.platform.PlatformHelper;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

// the effects that run on an entity until something stops them, by effect id
public record HeldEffects(Map<ResourceLocation, Held> running) {
	public static final HeldEffects NONE = new HeldEffects(Map.of());
	public static final Codec<HeldEffects> CODEC = Codec.unboundedMap(ResourceLocation.CODEC, Held.CODEC).xmap(HeldEffects::load, HeldEffects::running);

	// start is in game time
	public record Held(Map<String, Float> values, long start) {
		private static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING, Codec.FLOAT).fieldOf("values").forGetter(Held::values),
			Codec.LONG.fieldOf("start").forGetter(Held::start)
		).apply(i, Held::new));
	}

	// commands and spawn eggs can write anything in here
	private static HeldEffects load(Map<ResourceLocation, Held> saved) {
		Scripts scripts = Scripts.current();
		Map<ResourceLocation, Held> running = new HashMap<>();
		saved.forEach((id, held) -> {
			// the pack may have lost the file since
			if (!scripts.effectFiles().contains(id.withPrefix(EffectFile.EFFECTS))) return;
			// null when the file has an error, keep it until that's fixed
			EffectFile file = scripts.effects().get(id);
			Map<String, Float> values = new HashMap<>();
			held.values.forEach((name, value) -> {
				boolean known = file != null ? file.values().defaults().containsKey(name) : values.size() < 32 && name.length() <= 64;
				if (known && Float.isFinite(value)) values.put(name, value);
			});
			running.put(id, new Held(values, held.start));
		});
		return new HeldEffects(running);
	}

	public static boolean playing(Entity entity, ResourceLocation id) {
		return PlatformHelper.getInstance().heldEffects(entity).running.containsKey(id);
	}

	public static void start(Entity entity, ResourceLocation id, Map<String, Float> values) {
		if (!playing(entity, id) && !PlatformHelper.getInstance().canStartEffect(entity, id, values)) return;
		HeldEffects held = PlatformHelper.getInstance().heldEffects(entity);
		Held old = held.running.get(id), now = new Held(values, old == null ? entity.level().getGameTime() : old.start);
		if (now.equals(old)) return;
		Map<ResourceLocation, Held> running = new HashMap<>(held.running);
		running.put(id, now);
		PlatformHelper.getInstance().setHeldEffects(entity, new HeldEffects(running));
	}

	public static void stop(Entity entity, ResourceLocation id) {
		Map<ResourceLocation, Held> running = new HashMap<>(PlatformHelper.getInstance().heldEffects(entity).running);
		if (running.remove(id) == null) return;
		PlatformHelper.getInstance().setHeldEffects(entity, new HeldEffects(running));
		PlatformHelper.getInstance().effectStopped(entity, id);
	}

	public static void stopAll(Entity entity) {
		Map<ResourceLocation, Held> running = PlatformHelper.getInstance().heldEffects(entity).running;
		if (running.isEmpty()) return;
		PlatformHelper.getInstance().setHeldEffects(entity, NONE);
		running.keySet().forEach(id -> PlatformHelper.getInstance().effectStopped(entity, id));
	}

	// sends ages, the client's clock can be a few ticks off
	public void write(FriendlyByteBuf buf, long now) {
		Map<ResourceLocation, Held> loaded = new HashMap<>(running);
		loaded.keySet().retainAll(Scripts.current().effects().keySet());
		buf.writeMap(loaded, FriendlyByteBuf::writeResourceLocation, (b, held) -> {
			PlayedEffect.writeValues(b, held.values);
			b.writeVarLong(Math.max(0, now - held.start));
		});
	}

	public static HeldEffects read(FriendlyByteBuf buf, long now) {
		return new HeldEffects(buf.readMap(FriendlyByteBuf::readResourceLocation, b -> new Held(PlayedEffect.readValues(b), now - b.readVarLong())));
	}
}
