package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

record BlockClipboard(BlockView view) {
	boolean copy() {
		view.flush();
		if (view.selected == null || !(view.file.find(view.selected) instanceof Block block)) return false;
		Minecraft.getInstance().keyboardHandler.setClipboard(block.encode().toString());
		return true;
	}

	void cut() {
		if (copy()) view.remove(view.selected);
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
