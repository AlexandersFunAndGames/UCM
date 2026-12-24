package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.Rows;

import javax.annotation.Nullable;
import java.util.function.ToIntFunction;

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
		return orRows(drafts.newest(attack, screen.onAttack() || made ? attack : clip, Draft::undoAt), Draft::undoAt);
	}

	@Nullable
	private Draft redoing() {
		Attack attack = screen.attack();
		return orRows(drafts.newest(attack, screen.onAttack() || screen.phase() >= 0 && drafts.isNew(attack.nextAdded(screen.phase())) ? attack : screen.clip(), Draft::redoAt), Draft::redoAt);
	}

	@Nullable
	private Draft orRows(@Nullable Draft other, ToIntFunction<Draft> step) {
		Rows rows = screen.onAttack() ? null : screen.rows.get();
		return rows != null && step.applyAsInt(rows) > (other == null ? 0 : step.applyAsInt(other)) ? rows : other;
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
		screen.press.endDrags();
		if (screen.phasePanel.weapons.canUndo(editing())) screen.phasePanel.weapons.undo(editing());
		else if (drafts.canRemove(screen.clip(), screen.who.file())) {
			drafts.remove(screen.clip());
			screen.reload();
		} else {
			Draft last = editing();
			last.undo();
			undone(last);
		}
	}

	void redo() {
		screen.dropFocus();
		screen.press.endDrags();
		if (screen.phasePanel.weapons.canRedo(redoing())) screen.phasePanel.weapons.redo();
		else if (redoing() != null && redoing().canRedo()) {
			Draft last = redoing();
			last.redo();
			undone(last);
		} else if (drafts.canPutBack(screen.who.file())) screen.openNew(drafts.putBack());
	}

	private void undone(Draft draft) {
		if (!(draft instanceof Rows)) screen.boneKeys.clear();
		screen.playback.trim();
		screen.touched();
		screen.follow();
		screen.refreshValues();
	}
}
