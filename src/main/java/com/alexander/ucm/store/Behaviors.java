package com.alexander.ucm.store;

import com.alexander.ucm.Constants;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Behaviors {
	private static final Behavior[] ALL = Behavior.values();
	private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
	public static final Behaviors NONE = new Behaviors(new Object[ALL.length]);
	public static final Codec<Behaviors> CODEC = CompoundTag.CODEC.xmap(Behaviors::load, Behaviors::save);
	public static final StreamCodec<ByteBuf, Behaviors> STREAM_CODEC = StreamCodec.of(Behaviors::write, Behaviors::read);

	private final Object[] values;

	private Behaviors(Object[] values) {
		this.values = values;
	}

	@Nullable
	public Object get(Behavior behavior) {
		return values[behavior.ordinal()];
	}

	public Behaviors with(Behavior behavior, Object value) {
		Object[] copy = values.clone();
		copy[behavior.ordinal()] = value;
		return new Behaviors(copy);
	}

	public Behaviors without(Behavior behavior) {
		return with(behavior, null);
	}

	public boolean isEmpty() {
		for (Object value : values) {
			if (value != null) return false;
		}
		return true;
	}

	// overrides are the unscaled standing size
	public EntityDimensions resize(EntityDimensions size, Entity entity) {
		Object width = get(Behavior.WIDTH), height = get(Behavior.HEIGHT), eyeHeight = get(Behavior.EYE_HEIGHT);
		if (width == null && height == null && eyeHeight == null) return size;
		EntityDimensions standing = entity.getDimensions(Pose.STANDING);
		float scale = Behavior.scale(entity);
		float w = width == null ? size.width() : resized((Double) width, scale, size.width(), standing.width());
		float h = height == null ? size.height() : resized((Double) height, scale, size.height(), standing.height());
		float wScale = size.width() > 0 ? w / size.width() : 1;
		float hScale = size.height() > 0 ? h / size.height() : 1;
		float eye = eyeHeight == null ? size.eyeHeight() * hScale : resized((Double) eyeHeight, scale, size.eyeHeight(), standing.eyeHeight());
		return new EntityDimensions(w, h, eye, size.attachments().scale(wScale, hScale, wScale), size.fixed());
	}

	private static float resized(double value, float scale, float pose, float standing) {
		float ratio = standing > 0 ? pose / standing : 1;
		return Math.min((float) Math.max(0, value) * scale * ratio, 64);
	}

	private static Behaviors load(CompoundTag tag) {
		Object[] values = new Object[ALL.length];
		for (String key : tag.getAllKeys()) {
			Behavior behavior = byId(key);
			Object value = behavior == null ? null : behavior.load(tag.get(key));
			if (value != null) values[behavior.ordinal()] = value;
			else if (WARNED.add(key)) Constants.LOGGER.warn("Dropped unknown saved override {}={}", key, tag.get(key));
		}
		return new Behaviors(values);
	}

	@Nullable
	private static Behavior byId(String id) {
		for (Behavior behavior : ALL) {
			if (behavior.id().equals(id)) return behavior;
		}
		return null;
	}

	private CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		for (Behavior behavior : ALL) {
			Object value = get(behavior);
			if (value != null) tag.put(behavior.id(), behavior.save(value));
		}
		return tag;
	}

	private static void write(ByteBuf buf, Behaviors behaviors) {
		int count = 0;
		for (Object value : behaviors.values) {
			if (value != null) count++;
		}
		VarInt.write(buf, count);
		for (Behavior behavior : ALL) {
			Object value = behaviors.get(behavior);
			if (value == null) continue;
			VarInt.write(buf, behavior.ordinal());
			behavior.write(buf, value);
		}
	}

	private static Behaviors read(ByteBuf buf) {
		Object[] values = new Object[ALL.length];
		int count = VarInt.read(buf);
		for (int i = 0; i < count; i++) {
			Behavior behavior = ALL[VarInt.read(buf)];
			values[behavior.ordinal()] = behavior.read(buf);
		}
		return new Behaviors(values);
	}
}
