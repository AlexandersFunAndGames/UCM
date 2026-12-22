package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;

import javax.annotation.Nullable;

final class History {
	private final AnimationScreen screen;
	private final Drafts drafts;

	History(AnimationScreen screen) {
		this.screen = screen;
		drafts = screen.drafts;
	}

	@Nullable
	private Draft editing() {
		Clip clip = screen.clip();
		Attack attack = screen.attack();
		boolean made = clip != null && clip.isNew() && !clip.canUndo() && attack != null && attack.lastAdded(clip.animation().id());
		return drafts.newest(attack, screen.onAttack() || made ? attack : clip, Draft::canUndo);
	}

	@Nullable
	private Draft redoing() {
		Attack attack = screen.attack();
		return drafts.newest(attack, screen.onAttack() || screen.phase() >= 0 && drafts.isNew(attack.nextAdded(screen.phase())) ? attack : screen.clip(), Draft::canRedo);
	}

	boolean canUndo() {
		return editing() != null && (editing().canUndo() || screen.phasePanel.weapons.canUndo(editing()) || drafts.canRemove(screen.clip(), screen.who.file()));
	}

	boolean canRedo() {
		return redoing() != null && redoing().canRedo() || screen.phasePanel.weapons.canRedo(redoing()) || drafts.canPutBack(screen.who.file());
	}

	void undo() {
		if (editing() == null) return;
		screen.dropFocus();
		screen.endDrags();
		if (screen.phasePanel.weapons.canUndo(editing())) screen.phasePanel.weapons.undo(editing());
		else if (drafts.canRemove(screen.clip(), screen.who.file())) {
			drafts.remove(screen.clip());
			screen.reload();
		} else {
			editing().undo();
			undone();
		}
	}

	void redo() {
		screen.dropFocus();
		screen.endDrags();
		if (screen.phasePanel.weapons.canRedo(redoing())) screen.phasePanel.weapons.redo();
		else if (redoing() != null && redoing().canRedo()) {
			redoing().redo();
			undone();
		} else if (drafts.canPutBack(screen.who.file())) screen.openNew(drafts.putBack());
	}

	private void undone() {
		screen.boneKeys.clear();
		screen.playback.trim();
		screen.touched();
		screen.follow();
		screen.refreshValues();
	}
}
