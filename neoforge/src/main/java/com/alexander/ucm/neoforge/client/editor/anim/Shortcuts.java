package com.alexander.ucm.neoforge.client.editor.anim;

import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

record Shortcuts(AnimationScreen screen, Picker picker) {
	boolean control(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_Z -> {
				if (Screen.hasShiftDown()) screen.redo();
				else screen.undo();
			}
			case GLFW.GLFW_KEY_Y -> screen.redo();
			case GLFW.GLFW_KEY_S -> screen.save();
			case GLFW.GLFW_KEY_F -> picker.show();
			default -> {
				return false;
			}
		}
		return true;
	}

	boolean pose(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_C -> screen.copyPose();
			case GLFW.GLFW_KEY_V -> screen.pastePose();
			case GLFW.GLFW_KEY_LEFT -> screen.jump(false);
			case GLFW.GLFW_KEY_RIGHT -> screen.jump(true);
			default -> {
				return false;
			}
		}
		return true;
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
