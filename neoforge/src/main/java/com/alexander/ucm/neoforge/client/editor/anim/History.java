package com.alexander.ucm.neoforge.client.editor.anim;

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
		return orRows(screen.clip(), Draft::undoAt);
	}

	@Nullable
	private Draft redoing() {
		return orRows(screen.clip(), Draft::redoAt);
	}

	@Nullable
	private Draft orRows(@Nullable Draft clip, ToIntFunction<Draft> step) {
		Rows rows = screen.rows.get();
		return rows != null && step.applyAsInt(rows) > (clip == null ? 0 : step.applyAsInt(clip)) ? rows : clip;
	}

	boolean canUndo() {
		return editing() != null && (editing().canUndo() || drafts.canRemove(screen.clip(), screen.who.file()));
	}

	boolean canRedo() {
		return redoing() != null && redoing().canRedo() || drafts.canPutBack(screen.who.file());
	}

	void undo() {
		if (editing() == null) return;
		int step = editing().undoAt();
		screen.dropFocus();
		screen.inspector.forgetRefused();
		// dropFocus can undo a refused formula's number by itself
		if (editing().undoAt() < step) return;
		// the button click already started a drag step
		screen.press.endDrags();
		if (drafts.canRemove(screen.clip(), screen.who.file())) {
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
		screen.inspector.forgetRefused();
		screen.press.endDrags();
		Draft last = redoing();
		if (drafts.canPutBack(screen.who.file()) && (last == null || drafts.removedAt() > last.redoAt())) screen.openNew(drafts.putBack());
		else if (last != null && last.canRedo()) {
			last.redo();
			undone(last);
		}
	}

	private void undone(Draft draft) {
		if (!(draft instanceof Rows)) screen.boneKeys.clear();
		screen.playback.trim();
		screen.touched();
		screen.follow();
		screen.refreshValues();
	}
}
