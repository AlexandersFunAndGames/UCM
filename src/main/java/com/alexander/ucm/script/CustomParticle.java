package com.alexander.ucm.script;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

// seconds, at is relative to the followed entity if any
public record CustomParticle(ResourceLocation texture, Vec3 at, int count, Vec3 spread, Vec3 motion, float speedSpread, float gravity, float drag,
		boolean collide, float lifetime, float lifetimeSpread, float size, float sizeEnd, Vec3 color, Vec3 colorEnd, float opacity, float opacityEnd,
		float spin, float frameTime, boolean glow, int follow, boolean force) {
	public static final int MAX_COUNT = 200;
	public static final float MAX_LIFETIME = 60, MAX_SIZE = 10;
	// faster makes collide check millions of blocks a tick
	public static final float MAX_SPEED = 100, MAX_GRAVITY = 100;
	public static final int NO_FOLLOW = -1;
	public static final StreamCodec<FriendlyByteBuf, CustomParticle> STREAM_CODEC = StreamCodec.of(CustomParticle::write, CustomParticle::read);

	private static void write(FriendlyByteBuf buf, CustomParticle p) {
		buf.writeResourceLocation(p.texture);
		buf.writeVec3(p.at);
		buf.writeVarInt(p.count);
		buf.writeVec3(p.spread);
		buf.writeVec3(p.motion);
		buf.writeFloat(p.speedSpread);
		buf.writeFloat(p.gravity);
		buf.writeFloat(p.drag);
		buf.writeBoolean(p.collide);
		buf.writeFloat(p.lifetime);
		buf.writeFloat(p.lifetimeSpread);
		buf.writeFloat(p.size);
		buf.writeFloat(p.sizeEnd);
		buf.writeVec3(p.color);
		buf.writeVec3(p.colorEnd);
		buf.writeFloat(p.opacity);
		buf.writeFloat(p.opacityEnd);
		buf.writeFloat(p.spin);
		buf.writeFloat(p.frameTime);
		buf.writeBoolean(p.glow);
		buf.writeInt(p.follow);
		buf.writeBoolean(p.force);
	}

	private static CustomParticle read(FriendlyByteBuf buf) {
		ResourceLocation texture = buf.readResourceLocation();
		Vec3 at = finite(buf.readVec3());
		int count = buf.readVarInt();
		if (count < 1 || count > MAX_COUNT) throw new DecoderException("particle count " + count);
		Vec3 spread = finite(buf.readVec3()), motion = speed(buf.readVec3());
		float speedSpread = between(buf.readFloat(), 0, MAX_SPEED);
		float gravity = between(buf.readFloat(), -MAX_GRAVITY, MAX_GRAVITY);
		float drag = between(buf.readFloat(), 0, 1);
		boolean collide = buf.readBoolean();
		float lifetime = between(buf.readFloat(), 0, MAX_LIFETIME), lifetimeSpread = between(buf.readFloat(), 0, MAX_LIFETIME);
		float size = between(buf.readFloat(), 0, MAX_SIZE), sizeEnd = between(buf.readFloat(), 0, MAX_SIZE);
		Vec3 color = finite(buf.readVec3()), colorEnd = finite(buf.readVec3());
		float opacity = between(buf.readFloat(), 0, 1), opacityEnd = between(buf.readFloat(), 0, 1);
		float spin = between(buf.readFloat(), -Float.MAX_VALUE, Float.MAX_VALUE);
		float frameTime = between(buf.readFloat(), Float.MIN_VALUE, Float.MAX_VALUE);
		return new CustomParticle(texture, at, count, spread, motion, speedSpread, gravity, drag, collide, lifetime, lifetimeSpread, size, sizeEnd,
			color, colorEnd, opacity, opacityEnd, spin, frameTime, buf.readBoolean(), buf.readInt(), buf.readBoolean());
	}

	// written this way round so NaN throws too
	private static float between(float value, float min, float max) {
		if (!(value >= min && value <= max)) throw new DecoderException("particle value " + value);
		return value;
	}

	private static Vec3 speed(Vec3 v) {
		between((float) v.x, -MAX_SPEED, MAX_SPEED);
		between((float) v.y, -MAX_SPEED, MAX_SPEED);
		between((float) v.z, -MAX_SPEED, MAX_SPEED);
		return v;
	}

	private static Vec3 finite(Vec3 v) {
		if (!Double.isFinite(v.x) || !Double.isFinite(v.y) || !Double.isFinite(v.z)) throw new DecoderException("particle vector " + v);
		return v;
	}
}
