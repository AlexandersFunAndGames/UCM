package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.HitOutline;
import com.alexander.ucm.editor.anim.Target;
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
	float turns;

	record Throw(Move.Hit hit, float leaves, Vec3 spot) {
	}

	ThrownPreview(AnimationScreen screen, PreviewPlayer player) {
		this.screen = screen;
		this.player = player;
	}

	@Nullable
	Throw thrown() {
		if (!screen.onAttack()) {
			HitboxRow row = screen.rowPreview.hitbox();
			return row == null || row.hit().thrown() == null ? null : thrown(row);
		}
		if (screen.attack() == null) return null;
		for (Band band : screen.bands()) {
			if (band.phase() < 0) continue;
			for (Move.Hit hit : screen.attack().move().phases().get(band.phase()).hits()) {
				float leaves = band.time(hit.after());
				if (hit.thrown() != null && leaves <= band.to() + 0.0005F) return new Throw(hit, leaves, spot(leaves));
			}
		}
		return null;
	}

	private Throw thrown(HitboxRow row) {
		return new Throw(row.hit(), row.from(), spot(row.from()));
	}

	private Vec3 spot(float time) {
		return screen.whole() ? screen.flight().spot(time * 20) : screen.rowPreview.spot(screen.pose(false).animation().id(), time);
	}

	// null while it's in the hand
	@Nullable
	Throw flying() {
		return at() == null ? null : thrown();
	}

	@Nullable
	private Vec3 at() {
		Target.Thrown path = path();
		return path == null ? null : path.at(screen.time() * 20, turns);
	}

	@Nullable
	Target.Thrown path() {
		Throw thrown = thrown();
		return thrown == null ? null : path(thrown);
	}

	private Target.Thrown path(Throw thrown) {
		Vec3 eyes = eyes().add(new Vec3(ThirdPersonView.ahead(thrown.spot)));
		return new Target.Thrown(thrown.hit, thrown.leaves * 20, eyes, tick -> new Vec3(ThirdPersonView.ahead(spot(tick / 20))).add(0, player.getBbHeight() * 0.6, 0));
	}

	boolean isOut(HitboxRow row) {
		Target.Thrown path = path(thrown(row));
		return path.at(screen.time() * 20, path.turns()) != null;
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
		Move.Thrown how = thrown.hit.thrown();
		float since = (screen.time() - thrown.leaves) * 20;
		Vec3 at = at().add(ThrownWeaponRenderer.fromHand(new Vec3(0, 0, 1), new Vec3(0, 1, 0), player.getMainArm(), since * how.speed()).scale(player.getScale()));
		PoseStack pose = new PoseStack();
		pose.translate(at.x, at.y, at.z);
		ThrownWeaponRenderer.draw(player.getMainHandItem(), player.level(), how.tilt(), how.spin() * since, pose, buffers, LightTexture.FULL_BRIGHT);
	}

	void hands(Runnable draw) {
		player.threw = flying() != null;
		draw.run();
		player.threw = false;
	}
}
