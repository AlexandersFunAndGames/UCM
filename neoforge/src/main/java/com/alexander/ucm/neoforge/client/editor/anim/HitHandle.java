package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.move.Move;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class HitHandle extends MoveHandle {
	private final AnimationScreen screen;
	private final PreviewPlayer player;

	HitHandle(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
	}

	private Move.Area area() {
		return screen.shownHit().at(screen.hitKeys().time());
	}

	@Override
	public Vector3f position() {
		return HitOutline.middle(area()).add(0, player.getEyeHeight(), 0).toVector3f();
	}

	@Override
	public void position(Vector3f to) {
		Vec3 old = area().offset(), offset = new Vec3(round(to.z), round(to.y - player.getEyeHeight()), round(-to.x));
		if (offset.distanceTo(old) < 0.01) return;
		screen.hitKeys().shape(at -> screen.attack().set(screen.hitPhase(), screen.hitKeys().box(), at, "offset", offset));
	}

	private static double round(float value) {
		return Mth.clamp(Math.round(value * 100) / 100.0, -64, 64);
	}

	@Override
	public Quaternionf rotation() {
		return new Quaternionf().rotationY(-area().yaw() * Mth.DEG_TO_RAD);
	}
}
