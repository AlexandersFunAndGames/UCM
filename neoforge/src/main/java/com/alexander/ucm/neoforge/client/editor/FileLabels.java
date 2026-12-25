package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import net.minecraft.network.chat.Component;

final class FileLabels {
	static Component colored(TreeNode<String, EditorFiles.File> node) {
		int colon = node.getKey().indexOf(':');
		if (node.getContent() != null || colon < 0) return label(node);
		return label(node).copy().withColor(EditorTheme.current().kinds.of(node.getKey().substring(colon + 1)));
	}

	static Component label(TreeNode<String, EditorFiles.File> node) {
		EditorFiles.File entry = node.getContent();
		if (entry == null) return Component.literal(node.getKey().substring(node.getKey().indexOf(':') + 1));
		if (!entry.editable() && entry.errors() > 0) return Component.translatable("ucm.editor.file.read_only_errors", node.getKey(), entry.errors());
		if (!entry.editable()) return Component.translatable("ucm.editor.file.read_only", node.getKey());
		if (entry.errors() > 0) return Component.translatable("ucm.editor.file.errors", node.getKey(), entry.errors());
		return Component.literal(node.getKey());
	}

	private FileLabels() {
	}
}
