package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.move.ThrownWeaponRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

final class ThrownPreview {
	private final AnimationScreen screen;
	private final PreviewPlayer player;

	record Throw(Move.Hit hit, float leaves, Vec3 spot) {
	}

	ThrownPreview(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
	}

	@Nullable
	Throw thrown() {
		if (!screen.onAttack() || screen.attack() == null) return null;
		for (Band band : screen.bands()) {
			if (band.phase() < 0) continue;
			for (Move.Hit hit : screen.attack().move().phases().get(band.phase()).hits()) {
				float leaves = band.time(hit.start());
				if (hit.thrown() != null && leaves <= band.to() + 0.0005F) return new Throw(hit, leaves, spot(leaves));
			}
		}
		return null;
	}

	private Vec3 spot(float time) {
		return screen.whole() ? screen.flight().spot(time * 20) : Vec3.ZERO;
	}

	// null while it's in the hand
	@Nullable
	Throw flying() {
		Throw thrown = thrown();
		return thrown == null || at(thrown) == null ? null : thrown;
	}

	@Nullable
	private Vec3 at(Throw thrown) {
		double gone = gone(thrown);
		if (gone < 0) return null;
		Vec3 spot = new Vec3(ThirdPersonView.ahead(thrown.spot)), from = eyes().add(spot), far = far(thrown.hit).add(spot);
		double out = from.distanceTo(far);
		if (gone < out) return from.lerp(far, gone / out);
		Vec3 chest = new Vec3(ThirdPersonView.ahead(spot(screen.time()))).add(0, player.getBbHeight() * 0.6, 0);
		double back = far.distanceTo(chest);
		return thrown.hit.thrown().returns() && gone - out < back ? far.lerp(chest, (gone - out) / back) : null;
	}

	private double gone(Throw thrown) {
		return (screen.time() - thrown.leaves) * 20 * thrown.hit.thrown().speed();
	}

	Vec3 eyes() {
		return new Vec3(0, player.getEyeHeight(), 0);
	}

	Vec3 far(Move.Hit hit) {
		return new Vec3(0, player.getEyeHeight(), hit.area().range());
	}

	List<List<Vec3>> box(Move.Hit hit) {
		return HitOutline.flight(eyes(), far(hit), hit.thrown().width());
	}

	void draw(MultiBufferSource buffers) {
		Throw thrown = flying();
		if (thrown == null) return;
		Vec3 at = at(thrown).add(ThrownWeaponRenderer.fromHand(new Vec3(0, 0, 1), new Vec3(0, 1, 0), player.getMainArm(), gone(thrown)).scale(player.getScale()));
		PoseStack pose = new PoseStack();
		pose.translate(at.x, at.y, at.z);
		Move.Thrown how = thrown.hit.thrown();
		ThrownWeaponRenderer.draw(player.getMainHandItem(), player.level(), how.tilt(), how.spin() * (screen.time() - thrown.leaves) * 20, pose, buffers, LightTexture.FULL_BRIGHT);
	}

	void hands(Runnable draw) {
		player.threw = flying() != null;
		draw.run();
		player.threw = false;
	}
}
