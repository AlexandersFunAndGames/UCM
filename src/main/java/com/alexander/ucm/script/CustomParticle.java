package com.alexander.ucm.script;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

// at is relative to the followed entity if any
public record CustomParticle(ResourceLocation particle, Vec3 at, int count, Vec3 spread, Vec3 motion, int follow, boolean force, Map<String, Float> values) {
	public static final int MAX_COUNT = 200;
	public static final float MAX_LIFETIME = 60, MAX_SIZE = 10, MAX_PATH = 100, MAX_SPIN = 36000;
	// faster makes collide check millions of blocks a tick
	public static final float MAX_SPEED = 100, MAX_GRAVITY = 100;
	public static final int NO_FOLLOW = -1;
	public static final StreamCodec<FriendlyByteBuf, CustomParticle> STREAM_CODEC = StreamCodec.of(CustomParticle::write, CustomParticle::read);

	private static void write(FriendlyByteBuf buf, CustomParticle p) {
		buf.writeResourceLocation(p.particle);
		buf.writeVec3(p.at);
		buf.writeVarInt(p.count);
		buf.writeVec3(p.spread);
		buf.writeVec3(p.motion);
		buf.writeInt(p.follow);
		buf.writeBoolean(p.force);
		buf.writeMap(p.values, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeFloat);
	}

	private static CustomParticle read(FriendlyByteBuf buf) {
		ResourceLocation particle = buf.readResourceLocation();
		Vec3 at = finite(buf.readVec3());
		int count = buf.readVarInt();
		if (count < 1 || count > MAX_COUNT) throw new DecoderException("particle count " + count);
		Vec3 spread = finite(buf.readVec3()), motion = buf.readVec3();
		if (!isSpeed(motion)) throw new DecoderException("particle motion " + motion);
		int follow = buf.readInt();
		boolean force = buf.readBoolean();
		Map<String, Float> values = buf.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readFloat);
		values.forEach((name, value) -> {
			if (!Float.isFinite(value)) throw new DecoderException("particle value " + name + " " + value);
		});
		return new CustomParticle(particle, at, count, spread, motion, follow, force, values);
	}

	// written this way round so NaN is out too
	public static boolean isSpeed(Vec3 v) {
		return Math.abs(v.x) <= MAX_SPEED && Math.abs(v.y) <= MAX_SPEED && Math.abs(v.z) <= MAX_SPEED;
	}

	private static Vec3 finite(Vec3 v) {
		if (!Double.isFinite(v.x) || !Double.isFinite(v.y) || !Double.isFinite(v.z)) throw new DecoderException("particle vector " + v);
		return v;
	}
}
