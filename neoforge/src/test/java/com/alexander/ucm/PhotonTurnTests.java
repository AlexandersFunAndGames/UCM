package com.alexander.ucm;

import com.alexander.ucm.effect.EffectFile.Turn;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PhotonTurnTests {
	private static final Vec3 AHEAD = new Vec3(0, 0, 1), X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0);

	@Test
	void entityFacesTheBody() {
		assertTurns(AHEAD, Turn.ENTITY.rotation(0, AHEAD, null, null, Vec3.ZERO), X);
		assertTurns(new Vec3(-1, 0, 0), Turn.ENTITY.rotation(90, AHEAD, null, null, Vec3.ZERO), X);
	}

	@Test
	void lookAndSwingKeepThePitch() {
		assertTurns(new Vec3(0, -1, 0), Turn.LOOK.rotation(90, new Vec3(0, -1, 0), null, null, Vec3.ZERO), X);
		assertTurns(AHEAD, Turn.SWING.rotation(90, X, AHEAD, null, Vec3.ZERO), X);
	}

	@Test
	void bladePutsUpAlongTheItem() {
		assertTurns(AHEAD, Turn.BLADE.rotation(0, AHEAD, null, new Vec3(0, 0, 2), Vec3.ZERO), Y);
	}

	@Test
	void withoutSwingOrBladeItFacesTheBody() {
		assertTurns(AHEAD, Turn.SWING.rotation(0, X, null, null, Vec3.ZERO), X);
		assertTurns(AHEAD, Turn.BLADE.rotation(0, X, null, null, Vec3.ZERO), X);
	}

	@Test
	void noneIsTheWorld() {
		assertTurns(X, Turn.NONE.rotation(90, AHEAD, AHEAD, AHEAD, Vec3.ZERO), X);
		assertTurns(Y, Turn.NONE.rotation(90, AHEAD, AHEAD, AHEAD, Vec3.ZERO), Y);
	}

	@Test
	void theLayerRotationComesAfterTheTurn() {
		Vec3 quarter = new Vec3(0, 90, 0);
		assertTurns(X, Turn.ENTITY.rotation(0, AHEAD, null, null, quarter), X);
		// turning around the world's y would move this off the blade
		assertTurns(AHEAD, Turn.BLADE.rotation(0, AHEAD, null, AHEAD, quarter), Y);
	}

	private static void assertTurns(Vec3 wanted, Quaternionf turn, Vec3 axis) {
		Vector3f turned = turn.transform(axis.toVector3f());
		assertEquals(0, turned.distance(wanted.toVector3f()), 0.001, "it points at " + turned);
	}
}
