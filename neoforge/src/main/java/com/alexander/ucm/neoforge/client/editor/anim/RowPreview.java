package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Walk;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

final class RowPreview {
	static boolean stays, skips = true;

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
		return rows(screen.pose().animation().id());
	}

	Vec3 spot(ResourceLocation shown, float time) {
		Rows rows = rows(shown);
		return rows == null ? Vec3.ZERO : walk(rows).at(time);
	}

	// what the preview plays, the path editing still uses the real one
	Walk walk(Rows rows) {
		return played(path(rows));
	}

	static Walk played(Walk walk) {
		return stays ? walk.still() : walk;
	}

	// in a combo it goes on from where the attack before ended
	Walk path(Rows rows) {
		Act act = screen.combo.open();
		return act == null ? rows.walk(skips) : act.path();
	}

	// everything the preview runs, in order
	List<Act> acts() {
		if (screen.combo.active()) return screen.combo.acts();
		Rows rows = rows();
		if (rows == null) return List.of();
		Walk path = rows.walk(skips), walk = played(path);
		return List.of(new Act(rows, screen.pose().animation(), path, walk, 1, 0, Mth.ceil(walk.played(screen.length()) * 20 - 0.001F)));
	}

	// the one being edited
	@Nullable
	Act open() {
		if (screen.combo.active()) return screen.combo.open();
		List<Act> acts = acts();
		return acts.isEmpty() ? null : acts.getFirst();
	}

	// ticks since the run started
	float tick() {
		if (screen.combo.active()) return screen.combo.tick();
		Rows rows = rows();
		return rows == null ? 0 : walk(rows).played(screen.time()) * 20 + screen.playback.rest() * 20;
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
