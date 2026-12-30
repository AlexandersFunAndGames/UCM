package com.alexander.ucm.move;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// where a weapon met its targets by entity id, and how its tip moved then in blocks per second
public record Strike(Map<Integer, Vec3> points, Vec3 dir, float speed) {
	public static final Strike NONE = new Strike(Map.of(), Vec3.ZERO, 0);
	public static final StreamCodec<FriendlyByteBuf, Strike> STREAM_CODEC = StreamCodec.of(Strike::write, Strike::read);
	private static final float MAX_SPEED = 200;

	public Strike {
		dir = dir.normalize();
		speed = Math.clamp(speed, 0, MAX_SPEED);
	}

	// swing is evenly spaced over the seconds
	public static Strike of(Vec3 eye, float pitch, float yaw, List<Blade> swing, double reach, double seconds, Map<Integer, AABB> targets) {
		Map<Integer, Vec3> points = new HashMap<>();
		Vec3 moved = Vec3.ZERO;
		for (int i = 1; i < swing.size(); i++) {
			for (Blade swept : Blade.swept(swing.subList(i - 1, i + 1), reach)) {
				Blade blade = swept.facing(eye, pitch, yaw);
				targets.forEach((id, box) -> {
					Vec3 at = points.containsKey(id) ? null : blade.touch(box, eye);
					if (at != null) points.put(id, at);
				});
			}
			// the first target decides, a swept tip slides along the reach in a stab
			if (moved.equals(Vec3.ZERO) && !points.isEmpty()) {
				moved = swing.get(i).facing(eye, pitch, yaw).tip().subtract(swing.get(i - 1).facing(eye, pitch, yaw).tip());
			}
		}
		// a window can be just one moment
		return new Strike(points, moved, seconds > 0 ? (float) (moved.length() * (swing.size() - 1) / seconds) : 0);
	}

	private static void write(FriendlyByteBuf buf, Strike strike) {
		buf.writeMap(strike.points, FriendlyByteBuf::writeVarInt, FriendlyByteBuf::writeVec3);
		buf.writeVec3(strike.dir);
		buf.writeFloat(strike.speed);
	}

	private static Strike read(FriendlyByteBuf buf) {
		Map<Integer, Vec3> points = buf.readMap(FriendlyByteBuf.limitValue(HashMap::new, Hits.MAX_TARGETS), FriendlyByteBuf::readVarInt, Strike::finite);
		Vec3 dir = finite(buf);
		float speed = buf.readFloat();
		if (!Float.isFinite(speed)) throw new DecoderException("strike speed " + speed);
		return new Strike(points, dir, speed);
	}

	private static Vec3 finite(FriendlyByteBuf buf) {
		Vec3 read = buf.readVec3();
		if (!Double.isFinite(read.x) || !Double.isFinite(read.y) || !Double.isFinite(read.z)) throw new DecoderException("strike " + read);
		return read;
	}
}
