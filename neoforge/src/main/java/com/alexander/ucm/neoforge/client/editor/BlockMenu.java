package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.script.NodeType.InputKind;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import org.joml.Vector2f;

import javax.annotation.Nullable;

record BlockMenu(BlockView view) {
	void open(UIEvent e, String path, Block block) {
		TreeBuilder.Menu menu = TreeBuilder.Menu.start();
		if (view.editable()) {
			if (path.endsWith("]")) menu.leaf("ucm.editor.block.duplicate", () -> duplicate(path, block));
			menu.leaf("ucm.editor.block.delete", () -> view.remove(path));
			boolean collapsed = BlockView.collapsed(block);
			menu.leaf(collapsed ? "ucm.editor.block.expand" : "ucm.editor.block.collapse", () -> meta(block, "collapsed", collapsed ? null : new JsonPrimitive(true)));
			String comment = block.meta() != null && block.meta().get("comment") instanceof JsonPrimitive p ? p.getAsString() : "";
			menu.leaf("ucm.editor.block.comment", () -> view.host.prompt("ucm.editor.block.comment", comment, ".*",
				text -> meta(block, "comment", text.isEmpty() ? null : new JsonPrimitive(text))));
			menu.leaf("ucm.editor.block.set_id", () -> view.host.prompt("ucm.editor.block.set_id", block.id() == null ? "" : block.id(), "[a-z0-9_.-]*", text -> {
				view.file.edit(() -> block.setId(text.isEmpty() ? null : text));
				view.edited(true);
			}));
		} else view.host.readOnlyMenu(menu, block);
		UIElement root = view.getModularUI().ui.rootElement;
		Vector2f at = root.worldToLocalLayoutOffset(new Vector2f(e.x, e.y));
		root.addChild(new Menu<>(menu.build(), TreeBuilder.Menu::uiProvider)
			.setHoverTextureProvider(Themes::menuHover)
			.setOnNodeClicked(node -> {
				if (node.isLeaf() && node.getContent() != null) BlockView.later(node.getContent());
			})
			.layout(l -> {
				l.left(at.x);
				l.top(at.y);
			}));
	}

	private void duplicate(String path, Block block) {
		if (view.refuse(path, block)) return;
		int open = path.lastIndexOf('[');
		view.file.insert(path.substring(0, open), Integer.parseInt(path.substring(open + 1, path.length() - 1)) + 1, Slot.decode(block.encode().deepCopy(), InputKind.VALUE));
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
