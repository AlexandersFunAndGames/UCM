package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.HingeSetups;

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
		// removing a new animation comes before hinge steps older than it
		int since = drafts.canRemove(screen.clip(), screen.who.file()) ? screen.clip().created() : 0;
		return newest(draft -> draft instanceof HingeSetups setups ? setups.undoAtSince(since) : draft.undoAt());
	}

	@Nullable
	private Draft redoing() {
		return newest(Draft::redoAt);
	}

	@Nullable
	private Draft newest(ToIntFunction<Draft> step) {
		Draft newest = screen.clip();
		if (!screen.canEdit()) return newest;
		for (Draft other : new Draft[]{screen.rows.get(), screen.hinges.setups()}) {
			if (other != null && step.applyAsInt(other) > step.applyAsInt(newest)) newest = other;
		}
		return newest;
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
		if (!editing().canUndo() && drafts.canRemove(screen.clip(), screen.who.file())) {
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
		if (screen.combo.active()) screen.editing();
		if (draft instanceof Clip) screen.boneKeys.clear();
		screen.playback.trim();
		screen.touched();
		screen.follow();
		screen.refreshValues();
	}
}
