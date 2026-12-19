package com.alexander.ucm.neoforge.client.editor.anim;

import java.util.function.Consumer;

final class HitKeys {
	private final AnimationScreen screen;

	HitKeys(AnimationScreen screen) {
		this.screen = screen;
	}

	float time() {
		Band band = screen.hitBand();
		return band == null ? 0 : band.progress(screen.time());
	}

	boolean canKey() {
		return screen.shownHit() != null && !screen.onBlade() && screen.inHit(screen.time());
	}

	boolean canShape() {
		return screen.shownHit() != null && (screen.hitBand() != null || screen.shownHit().keys().isEmpty());
	}

	boolean onKey() {
		return canKey() && !Float.isNaN(screen.attack().keyAt(screen.hitPhase(), time()));
	}

	void add() {
		screen.play(false);
		if (canKey()) screen.changedAttack(() -> screen.attack().addKey(screen.hitPhase(), time()));
	}

	void delete() {
		if (onKey()) screen.changedAttack(() -> screen.attack().deleteKey(screen.hitPhase(), time()));
	}

	void shape(Consumer<Float> edit) {
		screen.play(false);
		screen.changedAttack(() -> edit.accept(time()));
	}
}
