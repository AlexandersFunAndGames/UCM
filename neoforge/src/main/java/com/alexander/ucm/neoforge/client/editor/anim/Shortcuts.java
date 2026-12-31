package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.FlatView;
import com.alexander.ucm.neoforge.client.EditorKeys;

record Shortcuts(AnimationScreen screen, Picker picker) {
	boolean control(int key, int scanCode) {
		if (EditorKeys.redo(key, scanCode)) screen.redo();
		else if (EditorKeys.pressed(EditorKeys.UNDO, key, scanCode)) screen.undo();
		else if (EditorKeys.pressed(EditorKeys.SAVE, key, scanCode)) screen.save();
		else if (EditorKeys.pressed(EditorKeys.FIND, key, scanCode)) {
			screen.toFront();
			picker.show();
		} else return false;
		return true;
	}

	boolean keys(int key, int scanCode) {
		if (EditorKeys.pressed(EditorKeys.SELECT_ALL, key, scanCode)) screen.boneKeys.all();
		else if (EditorKeys.pressed(EditorKeys.COPY, key, scanCode)) screen.boneKeys.copy();
		else if (EditorKeys.pressed(EditorKeys.CUT, key, scanCode)) {
			// cut would take the whole row
			if (!screen.rows.onKey()) screen.boneKeys.cut();
		} else if (EditorKeys.pressed(EditorKeys.DUPLICATE, key, scanCode)) screen.rows.duplicate();
		else if (EditorKeys.pressed(EditorKeys.PASTE, key, scanCode)) screen.boneKeys.paste(screen.bone());
		else if (EditorKeys.pressed(EditorKeys.PREVIOUS_KEY, key, scanCode)) jump(false);
		else if (EditorKeys.pressed(EditorKeys.NEXT_KEY, key, scanCode)) jump(true);
		else return false;
		return true;
	}

	private void jump(boolean forward) {
		Clip clip = screen.clip();
		if (clip == null) return;
		float key = clip.neighbor(screen.time(), forward);
		if (!Float.isNaN(key)) screen.scrub(key);
	}

	boolean single(int key, int scanCode) {
		if (EditorKeys.pressed(EditorKeys.RESTART, key, scanCode)) screen.playback.restart();
		else if (EditorKeys.pressed(EditorKeys.PLAY, key, scanCode)) screen.play(!screen.isPlaying());
		else if (EditorKeys.pressed(EditorKeys.DELETE, key, scanCode)) screen.deleteKey();
		else if (EditorKeys.pressed(EditorKeys.KEY_POSE, key, scanCode)) screen.keyPose();
		else if (EditorKeys.pressed(EditorKeys.STEP_BACK, key, scanCode)) screen.scrub(Timeline.snap(screen.time(), 0.025F) - 0.025F);
		else if (EditorKeys.pressed(EditorKeys.STEP_FORWARD, key, scanCode)) screen.scrub(Timeline.snap(screen.time(), 0.025F) + 0.025F);
		else if (EditorKeys.pressed(EditorKeys.MINI_VIEW, key, scanCode)) screen.flipMini();
		else if (EditorKeys.pressed(EditorKeys.VIEW, key, scanCode)) screen.flipView();
		else if (EditorKeys.pressed(EditorKeys.VIEW_FRONT, key, scanCode)) thirdPerson().views.look(FlatView.FRONT);
		else if (EditorKeys.pressed(EditorKeys.VIEW_SIDE, key, scanCode)) thirdPerson().views.look(FlatView.SIDE);
		else if (EditorKeys.pressed(EditorKeys.VIEW_TOP, key, scanCode)) thirdPerson().views.look(FlatView.TOP);
		else if (EditorKeys.pressed(EditorKeys.FRAME, key, scanCode)) thirdPerson().frame();
		else if (EditorKeys.pressed(EditorKeys.PREVIOUS_ANIMATION, key, scanCode)) picker.step(-1);
		else if (EditorKeys.pressed(EditorKeys.NEXT_ANIMATION, key, scanCode)) picker.step(1);
		else if (EditorKeys.pressed(EditorKeys.START, key, scanCode)) screen.scrub(0);
		else if (EditorKeys.pressed(EditorKeys.END, key, scanCode)) screen.scrub(screen.length());
		else return false;
		return true;
	}

	// these do nothing you can see while only first person shows
	private ThirdPersonView thirdPerson() {
		if (!screen.thirdPerson.isDisplayed()) screen.look(false);
		return screen.thirdPerson;
	}
}
