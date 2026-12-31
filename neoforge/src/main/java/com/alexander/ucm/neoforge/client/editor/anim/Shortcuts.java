package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.FlatView;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import org.lwjgl.glfw.GLFW;

import java.util.TreeSet;

record Shortcuts(AnimationScreen screen, Picker picker) {
	boolean control(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_Z -> {
				if (KeyState.isShiftDown()) screen.redo();
				else screen.undo();
			}
			case GLFW.GLFW_KEY_Y -> screen.redo();
			case GLFW.GLFW_KEY_S -> screen.save();
			case GLFW.GLFW_KEY_F -> {
				screen.toFront();
				picker.show();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	boolean keys(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_A -> screen.boneKeys.all();
			case GLFW.GLFW_KEY_C -> screen.boneKeys.copy();
			case GLFW.GLFW_KEY_X -> screen.boneKeys.cut();
			case GLFW.GLFW_KEY_D -> screen.rows.duplicate();
			case GLFW.GLFW_KEY_V -> screen.boneKeys.paste(screen.bone());
			case GLFW.GLFW_KEY_LEFT -> jump(false);
			case GLFW.GLFW_KEY_RIGHT -> jump(true);
			default -> {
				return false;
			}
		}
		return true;
	}

	private void jump(boolean forward) {
		Clip clip = screen.clip();
		if (clip == null) return;
		TreeSet<Float> keys = new TreeSet<>();
		clip.tracks().forEach(track -> keys.addAll(clip.times(track.bone(), track.kind())));
		Float key = forward ? keys.higher(screen.time() + 0.0005F) : keys.lower(screen.time() - 0.0005F);
		if (key != null) screen.scrub(key);
	}

	boolean single(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_SPACE -> screen.play(!screen.isPlaying());
			case GLFW.GLFW_KEY_DELETE -> screen.deleteKey();
			case GLFW.GLFW_KEY_K -> screen.keyPose();
			case GLFW.GLFW_KEY_LEFT -> screen.scrub(Timeline.snap(screen.time(), 0.025F) - 0.025F);
			case GLFW.GLFW_KEY_RIGHT -> screen.scrub(Timeline.snap(screen.time(), 0.025F) + 0.025F);
			case GLFW.GLFW_KEY_V -> screen.flipView();
			case GLFW.GLFW_KEY_B -> screen.flipBoth();
			case GLFW.GLFW_KEY_1 -> screen.thirdPerson.views.look(FlatView.FRONT);
			case GLFW.GLFW_KEY_2 -> screen.thirdPerson.views.look(FlatView.SIDE);
			case GLFW.GLFW_KEY_3 -> screen.thirdPerson.views.look(FlatView.TOP);
			case GLFW.GLFW_KEY_F -> screen.thirdPerson.frame();
			case GLFW.GLFW_KEY_PAGE_UP -> picker.step(-1);
			case GLFW.GLFW_KEY_PAGE_DOWN -> picker.step(1);
			case GLFW.GLFW_KEY_HOME -> screen.scrub(0);
			case GLFW.GLFW_KEY_END -> screen.scrub(screen.length());
			default -> {
				return false;
			}
		}
		return true;
	}
}
