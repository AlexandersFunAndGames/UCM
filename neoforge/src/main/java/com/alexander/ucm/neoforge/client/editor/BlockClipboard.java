package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.editor.model.Block;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.Map;

record BlockClipboard(BlockView view) {
	boolean copy() {
		view.flush();
		if (view.selected == null || !(view.file.find(view.selected) instanceof Block block)) return false;
		Minecraft.getInstance().keyboardHandler.setClipboard(block.encode().toString());
		view.say(Component.translatable("ucm.editor.block.copied"));
		return true;
	}

	void cut() {
		if (!copy()) return;
		view.remove(view.selected);
		// removing clears the status
		view.say(Component.translatable("ucm.editor.block.copied"));
	}

	// paste in a value field or the open block list, any other text pastes as usual
	boolean pasteInto(int key, int scanCode) {
		// a paste key without ctrl would be typing here
		if (!KeyState.isCtrlDown() || !EditorKeys.pressed(EditorKeys.PASTE, key, scanCode) || !view.editable()) return false;
		UIElement focused = view.getModularUI().getFocusedElement();
		if (!(focused instanceof TextField)) return false;
		Block block = Block.parse(Minecraft.getInstance().keyboardHandler.getClipboard());
		if (block == null) return false;
		if (view.blockList.paste(block, focused)) return true;
		for (Map.Entry<String, UIElement> field : view.fields.entrySet()) {
			if (field.getValue() != focused && field.getValue() != focused.getParent()) continue;
			String path = field.getKey();
			if (view.refuse(path, block)) return true;
			if (!view.file.takes(path, block)) break;
			// committing an emptied list item would remove the slot we paste into
			view.pending = null;
			focused.blur();
			view.drops.add(path, false, view.file.freeIds(block, view.file.find(path)));
			return true;
		}
		view.say(Component.translatable("ucm.editor.paste.no_fit"));
		return true;
	}

	void paste() {
		paste(view.selected);
	}

	void paste(@Nullable String at) {
		view.flush();
		Block block = Block.parse(Minecraft.getInstance().keyboardHandler.getClipboard());
		if (block == null) view.say(Component.translatable("ucm.editor.paste.not_block"));
		else if (at == null) view.say(Component.translatable("ucm.editor.paste.nothing_picked"));
		else if (!view.refuse(at, block)) {
			if (view.file.paste(at, block)) view.edited(true);
			else view.say(Component.translatable("ucm.editor.paste.no_fit"));
		}
	}
}
