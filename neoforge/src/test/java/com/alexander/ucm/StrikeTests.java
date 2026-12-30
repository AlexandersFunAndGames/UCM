package com.alexander.ucm;

import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Strike;
import com.alexander.ucm.neoforge.AnimationHitPayload;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrikeTests {
	@Test
	void slashMeetsTheSideItComesFrom() {
		// from -x to +x in front of the eyes, 4 blocks in half a second
		List<Blade> swing = List.of(blade(-2), blade(-1), blade(0), blade(1), blade(2));
		Strike strike = Strike.of(new Vec3(0, 1.6, 0), 0, 0, swing, 3, 0.5, Map.of(7, new AABB(-0.3, 0, 1.2, 0.3, 1.8, 1.8)));
		Vec3 at = strike.points().get(7);
		assertTrue(at.x > -0.41 && at.x < 0 && at.z > 1 && at.z < 1.9, "met at " + at);
		assertEquals(0, strike.dir().distanceTo(new Vec3(1, 0, 0)), 1e-6);
		assertEquals(8, strike.speed(), 1e-4);
	}

	private static Blade blade(double x) {
		return new Blade(new Vec3(x, -0.3, 0.5), new Vec3(x, -0.3, 1.6));
	}

	@Test
	void brokenPointsDontDecode() {
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
		AnimationHitPayload good = payload(new Vec3(1, 2, 3));
		AnimationHitPayload.CODEC.encode(buf, good);
		assertEquals(good, AnimationHitPayload.CODEC.decode(buf));
		AnimationHitPayload.CODEC.encode(buf.clear(), payload(new Vec3(1, Double.NaN, 3)));
		assertThrows(DecoderException.class, () -> AnimationHitPayload.CODEC.decode(buf));
	}

	private static AnimationHitPayload payload(Vec3 at) {
		return new AnimationHitPayload(Constants.id("slash"), 1, 0, List.of(7), new Strike(Map.of(7, at), new Vec3(0, 0, 1), 5));
	}
}
