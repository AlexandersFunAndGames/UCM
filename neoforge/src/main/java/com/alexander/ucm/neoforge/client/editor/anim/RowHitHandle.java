package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.move.Move;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class RowHitHandle extends MoveHandle {
	private final AnimationScreen screen;

	RowHitHandle(AnimationScreen screen) {
		this.screen = screen;
	}

	boolean isOn() {
		HitboxRow row = screen.rowPreview.hitbox();
		return row != null && !row.blade() && row.hit().thrown() == null
			&& screen.rows.get().keys().canChange(screen.rows.picked().spot(), screen.time());
	}

	private Move.Area area() {
		HitboxRow row = screen.rowPreview.hitbox();
		return row.hit().at(row.progress(screen.time()));
	}

	private Vec3 eyes() {
		return screen.rowPreview.walk(screen.rows.get()).at(screen.time()).add(0, screen.preview().entity().getEyeHeight(), 0);
	}

	@Override
	public Vector3f position() {
		return ThirdPersonView.ahead(eyes().add(area().offset()));
	}

	@Override
	public void position(Vector3f to) {
		screen.play(false);
		Vec3 offset = rounded(way(to).subtract(eyes()));
		if (offset.distanceTo(area().offset()) < 0.01) return;
		screen.rowPanel.shape("offset", area -> Rows.vector(offset));
	}

	@Override
	public Quaternionf rotation() {
		return new Quaternionf().rotationY(-area().yaw() * Mth.DEG_TO_RAD);
	}
}
