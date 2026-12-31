package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.client.EditorKeys;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

record Shortcuts(EditorScreen screen) {
	static List<FittedScreen.Shortcut> lines() {
		Component find = EditorKeys.name(EditorKeys.FIND);
		// shift only searches files when find has no shift of its own
		FittedScreen.Shortcut findFile = EditorKeys.FIND.getKeyModifier() == KeyModifier.SHIFT ? null
			: new FittedScreen.Shortcut(Component.translatable("ucm.editor.shortcuts.with_shift", find), "find_file");
		return Stream.of(
			line(EditorKeys.SAVE, "save"), line(EditorKeys.NEW, "new"), line(EditorKeys.FIND, "find"),
			findFile,
			line(EditorKeys.UNDO, "undo"), line(EditorKeys.REDO, "redo"), new FittedScreen.Shortcut(Component.literal("Ctrl+Shift+Z"), "redo"),
			line(EditorKeys.COPY, "copy"), line(EditorKeys.CUT, "cut"), line(EditorKeys.PASTE, "paste"), line(EditorKeys.DUPLICATE, "duplicate"),
			line(EditorKeys.DELETE, "delete"), line(EditorKeys.RENAME, "rename"), new FittedScreen.Shortcut(Component.literal("Ctrl+Space"), "suggest"),
			new FittedScreen.Shortcut(Component.literal("Tab / Enter"), "take"), new FittedScreen.Shortcut(Component.literal("Esc"), "close")).filter(Objects::nonNull).toList();
	}

	private static FittedScreen.Shortcut line(KeyMapping key, String does) {
		return new FittedScreen.Shortcut(EditorKeys.name(key), does);
	}

	boolean pressed(int key, int scanCode) {
		if (screen.blockView.heard(key == GLFW.GLFW_KEY_ESCAPE ? null : InputConstants.getKey(key, scanCode))) return true;
		UIElement focused = screen.modularUI.getFocusedElement();
		// a key without ctrl is just typing in a text field
		boolean listens = KeyState.isCtrlDown() || !(focused instanceof TextField || focused instanceof CodeEditor);
		if (listens && EditorKeys.pressed(EditorKeys.SAVE, key, scanCode) && screen.save.isActive() && !screen.asking()) {
			// an IdSearch only commits typed text on blur
			if (focused instanceof TextField field && field.getParent() instanceof IdSearch) field.blur();
			screen.save();
			return true;
		}
		if (listens && EditorKeys.pressed(EditorKeys.NEW, key, scanCode) && !screen.asking()) {
			screen.newFile();
			return true;
		}
		if (listens && EditorKeys.pressed(EditorKeys.FIND, key, scanCode) && !screen.asking()) {
			// shift searches files, unless find needs it itself
			if (screen.showingBlocks && screen.palette().getParent() != null && (!KeyState.isShiftDown() || EditorKeys.FIND.getKeyModifier() == KeyModifier.SHIFT)) {
				screen.palette().selectId("block_search").findFirst().ifPresent(UIElement::focus);
			} else screen.tree.find.focus();
			return true;
		}
		focused = screen.modularUI.getFocusedElement();
		boolean onTree = focused != null && (focused == screen.tree || screen.tree.isAncestorOf(focused));
		if (!screen.asking() && onTree && screen.tree.pressed(key, scanCode)) return true;
		if (screen.showingBlocks && !screen.asking() && screen.blockView.clipboard.pasteInto(key, scanCode)) return true;
		if (screen.showingBlocks && !screen.asking() && !(screen.modularUI.getFocusedElement() instanceof TextField) && !(onTree && EditorKeys.pressed(EditorKeys.DELETE, key, scanCode)) && screen.blockView.shortcut(key, scanCode)) return true;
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
