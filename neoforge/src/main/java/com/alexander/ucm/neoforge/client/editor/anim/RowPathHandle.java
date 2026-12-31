package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.editor.anim.Rows;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class RowPathHandle extends MoveHandle {
	private final AnimationScreen screen;

	RowPathHandle(AnimationScreen screen) {
		this.screen = screen;
	}

	private Rows.Spot spot() {
		return screen.rows.picked().spot();
	}

	private AnimationMovement row() {
		return screen.rows.get().movement(spot());
	}

	private boolean pushes() {
		return screen.rows.get().get(spot(), "impulse") != null;
	}

	boolean isOn() {
		return screen.rowPreview.rows() != null && row() != null && (pushes() || screen.rows.get().keys().canChange(spot(), screen.time()));
	}

	private Vec3 origin() {
		return screen.rowPreview.path(screen.rows.get()).origin(row(), screen.time());
	}

	private Vec3 way() {
		return screen.rows.get().keys().way(spot(), screen.time());
	}

	@Override
	public Vector3f position() {
		return ThirdPersonView.ahead(pushes() ? screen.rowPreview.path(screen.rows.get()).landing(row()) : origin().add(way()));
	}

	@Override
	public void position(Vector3f to) {
		screen.editing();
		if (pushes()) {
			Vec3 push = screen.rows.get().pushTo(spot(), way(to), screen.rowPreview.path(screen.rows.get()));
			if (push.distanceTo(row().movement().impulse()) >= 0.001) screen.rowPanel.write("impulse", (rows, spot) -> Rows.vector(push));
			return;
		}
		double low = Math.min(0, position().y);
		Vec3 way = rounded(way(to).with(Direction.Axis.Y, Math.max(low, to.y)).subtract(origin()));
		if (way.distanceTo(way()) >= 0.01) screen.rowPanel.keyed("to", (rows, spot) -> Rows.vector(way));
	}
}
