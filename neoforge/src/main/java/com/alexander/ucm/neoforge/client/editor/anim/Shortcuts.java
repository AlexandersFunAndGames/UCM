package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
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
			case GLFW.GLFW_KEY_A -> screen.boneKeys().all();
			case GLFW.GLFW_KEY_C -> screen.boneKeys().copy();
			case GLFW.GLFW_KEY_V -> screen.boneKeys().paste(null);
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
		if (screen.whole()) keys.addAll(screen.moveKeys().times());
		else if (screen.shownHit() != null && screen.hitBand() != null) screen.attack().times(screen.hitPhase(), screen.hitKeys().box()).forEach(at -> keys.add(screen.hitBand().time(at)));
		else clip.tracks().forEach(track -> keys.addAll(clip.times(track.bone(), track.kind())));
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
