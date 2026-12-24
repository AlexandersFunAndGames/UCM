package com.alexander.ucm;

import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BladeTests {
	private static final Vec3 EYE = new Vec3(0, 1.6, 0);
	// a sword held flat at chest height, swept right to left between two samples
	private static final List<Blade> SLASH = List.of(flat(-70), flat(70));

	private static Blade flat(double degrees) {
		Vec3 out = new Vec3(Math.sin(Math.toRadians(degrees)), 0, Math.cos(Math.toRadians(degrees)));
		return new Blade(out.scale(0.7).add(0, -0.3, 0), out.scale(1.6).add(0, -0.3, 0));
	}

	private static AABB mob(double x, double z) {
		return new AABB(x - 0.3, 0, z - 0.3, x + 0.3, 1.8, z + 0.3);
	}

	private static List<AABB> struck(List<Blade> swing, float pitch, float yaw, AABB... mobs) {
		return Hits.struck(EYE, pitch, yaw, swing, 3, List.of(mobs), Function.identity());
	}

	@Test
	void reachesOnPastTheTip() {
		assertEquals(3, flat(30).reaching(3).tip().length(), 1e-6);
		assertEquals(1.2, flat(30).reaching(1.2).tip().length(), 1e-6);
		assertEquals(0, flat(30).reaching(0.5).tip().distanceTo(flat(30).hand()), 1e-6);
	}

	@Test
	void slashHitsWhatItPasses() {
		AABB front = mob(0, 2.5), behind = mob(0, -1), far = mob(0, 3.6), close = mob(0, 0.6);
		assertEquals(List.of(close, front), struck(SLASH, 0, 0, behind, far, front, close));
		assertEquals(List.of(), struck(List.of(flat(-70)), 0, 0, front));
	}

	@Test
	void targetsComeInSwingOrder() {
		AABB right = mob(-1.8, 1.2), middle = mob(0, 2), left = mob(1.8, 1.2);
		assertEquals(List.of(right, middle, left), struck(SLASH, 0, 0, left, middle, right));
	}

	@Test
	void swingFollowsTheLook() {
		AABB west = mob(-2, 0), south = mob(0, 2), low = new AABB(-0.2, 0, 1.2, 0.2, 0.4, 1.6);
		assertEquals(List.of(west), struck(SLASH, 0, 90, west, south));
		assertEquals(List.of(), struck(SLASH, 0, 0, low));
		assertEquals(List.of(low), struck(SLASH, 35, 0, low));
	}

	@Test
	void levelWithoutTheLean() {
		AABB ahead = mob(0, 2.5), below = new AABB(-0.3, -1, 0.5, 0.3, 0.8, 1.1);
		assertEquals(List.of(below), struck(SLASH, attack(true).tilt(60), 0, ahead, below));
		assertEquals(List.of(ahead), struck(SLASH, attack(false).tilt(60), 0, ahead, below));
	}

	private static Playing attack(boolean lean) {
		return new Playing(null, 0, 1, 0, 0, null, false, true, lean, 0);
	}

	private static List<String> errors(String keys) {
		List<LoadError> errors = new ArrayList<>();
		HitboxTests.row("{\"from\": 0, \"to\": 1, \"shape\": \"blade\"" + keys + "}", errors);
		return errors.stream().map(LoadError::path).sorted().toList();
	}

	@Test
	void bladeRowsTakeNothingOfAnArea() {
		assertEquals(List.of(), errors(""));
		assertEquals(List.of("hit.angle", "hit.keyframes", "hit.offset", "hit.size", "hit.yaw"),
			errors(", \"angle\": 90, \"size\": [1, 1, 1], \"offset\": [0, 0, 0], \"yaw\": 5, \"keyframes\": {\"0\": {\"yaw\": 5}}"));
	}
}
