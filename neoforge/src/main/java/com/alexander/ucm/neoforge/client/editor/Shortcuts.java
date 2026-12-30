package com.alexander.ucm.neoforge.client.editor;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

record Shortcuts(EditorScreen screen) {
	static final String[][] LINES = {
		{"Ctrl+S", "save"}, {"Ctrl+N", "new"}, {"Ctrl+F", "find"}, {"Ctrl+Shift+F", "find_file"},
		{"Ctrl+Z", "undo"}, {"Ctrl+Y", "redo"}, {"Ctrl+Shift+Z", "redo"},
		{"Ctrl+C", "copy"}, {"Ctrl+X", "cut"}, {"Ctrl+V", "paste"}, {"Ctrl+D", "duplicate"}, {"Delete", "delete"},
		{"F2", "rename"}, {"Ctrl+Space", "suggest"}, {"Tab / Enter", "take"}, {"Esc", "close"}
	};

	boolean pressed(int key, int scanCode, int modifiers) {
		if (screen.blockView.heard(key == GLFW.GLFW_KEY_ESCAPE ? null : InputConstants.getKey(key, scanCode))) return true;
		// AltGr reports ctrl and alt, it types letters
		boolean ctrl = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) == GLFW.GLFW_MOD_CONTROL;
		if (key == GLFW.GLFW_KEY_S && ctrl && screen.save.isActive() && !screen.asking()) {
			// an IdSearch only commits typed text on blur
			if (screen.modularUI.getFocusedElement() instanceof TextField field && field.getParent() instanceof IdSearch) field.blur();
			screen.save();
			return true;
		}
		if (key == GLFW.GLFW_KEY_N && ctrl && !screen.asking()) {
			screen.newFile();
			return true;
		}
		if (key == GLFW.GLFW_KEY_F && ctrl && !screen.asking()) {
			// shift always searches files
			if (screen.showingBlocks && screen.palette().getParent() != null && (modifiers & GLFW.GLFW_MOD_SHIFT) == 0) {
				screen.palette().selectId("block_search").findFirst().ifPresent(UIElement::focus);
			} else screen.tree.find.focus();
			return true;
		}
		UIElement focused = screen.modularUI.getFocusedElement();
		boolean onTree = focused != null && (focused == screen.tree || screen.tree.isAncestorOf(focused));
		if (!screen.asking() && onTree && screen.tree.pressed(key)) return true;
		if (screen.showingBlocks && !screen.asking() && screen.blockView.clipboard.pasteInto(key, modifiers)) return true;
		if (screen.showingBlocks && !screen.asking() && !(screen.modularUI.getFocusedElement() instanceof TextField) && !(onTree && key == GLFW.GLFW_KEY_DELETE) && screen.blockView.shortcut(key, modifiers)) return true;
		// the screen gets Esc before the UI does
		if (key == GLFW.GLFW_KEY_ESCAPE && focused == screen.tree.find && !screen.tree.find.getValue().isEmpty()) {
			screen.tree.find.setText("");
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE && screen.modularUI.getFocusedElement() instanceof Menu<?, ?> menu) {
			menu.close();
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE && screen.json.popupOpen()) {
			screen.json.hidePopup();
			return true;
		}
		return false;
	}
}
