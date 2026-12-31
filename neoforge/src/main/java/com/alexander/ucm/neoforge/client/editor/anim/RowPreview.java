package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

final class RowPreview {
	private static final Walk STILL = Walk.of(0, List.of());
	static boolean stays;

	private final AnimationScreen screen;

	RowPreview(AnimationScreen screen) {
		this.screen = screen;
	}

	@Nullable
	Rows rows(ResourceLocation shown) {
		Clip clip = screen.clip();
		return clip == null || !clip.animation().id().equals(shown) ? null : screen.rows.get();
	}

	@Nullable
	Rows rows() {
		return rows(screen.pose(false).animation().id());
	}

	Vec3 spot(ResourceLocation shown, float time) {
		Rows rows = rows(shown);
		return rows == null ? Vec3.ZERO : walk(rows).at(time);
	}

	// what the preview plays, the path editing still uses the real one
	Walk walk(Rows rows) {
		return stays ? STILL : rows.walk();
	}

	boolean isOnHitbox() {
		Rows.Row picked = screen.rows.picked();
		return picked != null && picked.spot().kind() == Rows.Kind.HITBOXES;
	}

	@Nullable
	HitboxRow hitbox() {
		Rows rows = isOnHitbox() ? rows() : null;
		HitboxRow row = rows == null ? null : rows.hitbox(screen.rows.picked().spot());
		return row != null && canHit(row) ? row : null;
	}

	boolean canHit(HitboxRow row) {
		return screen.mob() == null || !row.blade() && row.hit().thrown() == null;
	}

	static boolean isOut(HitboxRow row, float time) {
		return time >= row.from() - 0.0005F && time < row.to() + 0.0005F;
	}
}
