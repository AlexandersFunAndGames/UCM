package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Flight;
import com.alexander.ucm.move.Move;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

final class PathHandle extends MoveHandle {
	private final AnimationScreen screen;
	@Nullable
	private Flight before;
	private Vec3 push;

	PathHandle(AnimationScreen screen) {
		this.screen = screen;
	}

	@Override
	public Vector3f position() {
		return ThirdPersonView.ahead(keyed() ? start().add(screen.moveKeys().shown()) : screen.flight().spots().get(screen.flight().starts()[screen.movePhase() + 1]));
	}

	@Override
	public void position(Vector3f to) {
		if (to.distance(position()) < 0.01F) return;
		screen.play(false);
		if (keyed()) {
			Vec3 moved = new Vec3(to.z, Math.max(0, to.y), -to.x).subtract(start());
			screen.moveKeys().set(new Vec3(round(moved.x, 64), round(moved.y, 64), round(moved.z, 64)));
			return;
		}
		int index = screen.movePhase();
		Move.Phase phase = screen.attack().move().phases().get(index);
		if (before == null) {
			before = screen.flight();
			push = phase.movement() == null ? Vec3.ZERO : phase.movement().impulse();
		}
		Vec3 by = before.push(index, new Vec3(to.z, to.y, -to.x));
		Vec3 next = new Vec3(round(push.x + by.x, 4), phase.land() ? push.y : round(push.y + by.y, 4), round(push.z + by.z, 4));
		screen.changeMove(() -> screen.attack().push(index, next));
	}

	private boolean keyed() {
		return !screen.moveKeys().list().isEmpty();
	}

	private Vec3 start() {
		return screen.flight().spots().get(screen.flight().starts()[screen.movePhase()]);
	}

	void release() {
		before = null;
	}

	private static double round(double value, int most) {
		return Mth.clamp(Math.round(value * 100) / 100.0, -most, most);
	}
}
