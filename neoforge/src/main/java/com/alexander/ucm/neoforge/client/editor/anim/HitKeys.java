package com.alexander.ucm.neoforge.client.editor.anim;

import java.util.function.Consumer;

final class HitKeys {
	private final AnimationScreen screen;
	private int box, boxPhase;

	HitKeys(AnimationScreen screen) {
		this.screen = screen;
	}

	float time() {
		Band band = screen.hitBand();
		return band == null ? 0 : band.progress(screen.time());
	}

	boolean canKey() {
		return screen.shownHit() != null && !screen.onBlade() && screen.shownHit().thrown() == null && screen.inHit(screen.time());
	}

	boolean canShape() {
		return screen.shownHit() != null && screen.shownHit().thrown() == null && (screen.hitBand() != null || screen.shownHit().keys().isEmpty());
	}

	boolean onKey() {
		return canKey() && !Float.isNaN(screen.attack().keyAt(screen.hitPhase(), box(), time()));
	}

	void add() {
		screen.play(false);
		if (canKey()) screen.changedAttack(() -> screen.attack().addKey(screen.hitPhase(), box(), time()));
	}

	void delete() {
		if (onKey()) screen.changedAttack(() -> screen.attack().deleteKey(screen.hitPhase(), box(), time()));
	}

	void shape(Consumer<Float> edit) {
		screen.play(false);
		screen.changedAttack(() -> edit.accept(time()));
	}

	int box() {
		if (boxPhase != screen.hitPhase() || screen.attack() == null || boxPhase < 0 || boxPhase >= screen.attack().move().phases().size()) return 0;
		return Math.max(0, Math.min(box, screen.attack().move().phases().get(boxPhase).hits().size() - 1));
	}

	void pick(int box) {
		this.box = box;
		boxPhase = screen.hitPhase();
		screen.refreshValues();
	}
}
