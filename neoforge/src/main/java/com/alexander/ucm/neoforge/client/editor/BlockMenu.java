package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.script.NodeType.InputKind;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

record BlockMenu(BlockView view) {
	void open(UIEvent e, String path, Block block) {
		TreeBuilder.Menu menu = TreeBuilder.Menu.start();
		if (view.editable() && (view.file.canUndo() || view.file.canRedo())) {
			history(menu);
			menu.crossLine();
		}
		menu.leaf("ucm.editor.block.copy", view.clipboard::copy);
		if (view.editable()) {
			menu.leaf("ucm.editor.block.cut", view.clipboard::cut);
			menu.leaf("ucm.editor.block.paste", view.clipboard::paste);
			if (path.endsWith("]")) menu.leaf(Component.translatable("ucm.editor.block.duplicate", EditorKeys.name(EditorKeys.DUPLICATE)), () -> duplicate(path, block));
			menu.leaf("ucm.editor.block.delete", () -> view.remove(path));
			boolean collapsed = BlockView.collapsed(block);
			menu.leaf(collapsed ? "ucm.editor.block.expand" : "ucm.editor.block.collapse",
				() -> meta(block, "collapsed", collapsed ? null : new JsonPrimitive(true)));
			// a formula has no place to keep them
			if (view.file.kind() != ScriptFile.Kind.FORMULA) notes(menu, block);
		} else view.host.readOnlyMenu(menu);
		FileMenu.open(view.getModularUI(), e, menu);
	}

	private void notes(TreeBuilder.Menu menu, Block block) {
		String comment = block.meta() != null && block.meta().get("comment") instanceof JsonPrimitive p ? p.getAsString() : "";
		menu.leaf("ucm.editor.block.comment", () -> view.host.prompt("ucm.editor.block.comment", comment, ".*",
			text -> meta(block, "comment", text.isEmpty() ? null : new JsonPrimitive(text))));
		menu.leaf("ucm.editor.block.set_id", () -> {
			String current = block.id() == null ? "" : block.id();
			view.host.prompt("ucm.editor.block.set_id", current, "[a-z0-9_.-]*", text -> {
				view.file.edit(() -> block.setId(text.isEmpty() ? null : text));
				view.edited(true);
			});
		});
	}

	void openEmpty(UIEvent e, String listPath) {
		TreeBuilder.Menu menu = TreeBuilder.Menu.start();
		menu.leaf("ucm.editor.block.paste", () -> view.clipboard.paste(listPath));
		history(menu);
		FileMenu.open(view.getModularUI(), e, menu);
	}

	private void history(TreeBuilder.Menu menu) {
		if (view.file.canUndo()) menu.leaf("ucm.editor.block.undo", view::undo);
		if (view.file.canRedo()) menu.leaf("ucm.editor.block.redo", view::redo);
	}

	void duplicate(String path, Block block) {
		if (view.refuse(path, block)) return;
		int open = path.lastIndexOf('[');
		int next = Integer.parseInt(path.substring(open + 1, path.length() - 1)) + 1;
		Block copy = (Block) Slot.decode(block.encode().deepCopy(), InputKind.VALUE);
		view.file.insert(path.substring(0, open), next, view.file.freeIds(copy, null));
		view.edited(true);
	}

	private void meta(Block block, String key, @Nullable JsonElement value) {
		view.file.edit(() -> {
			JsonObject meta = block.meta() == null ? new JsonObject() : block.meta().deepCopy();
			if (value == null) meta.remove(key);
			else meta.add(key, value);
			block.setMeta(meta.isEmpty() ? null : meta);
		});
		view.edited(true);
	}
}
