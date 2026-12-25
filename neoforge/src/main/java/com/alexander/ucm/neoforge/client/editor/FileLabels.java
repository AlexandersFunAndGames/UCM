package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.TagFiles;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class FileLabels {
	static Component colored(TreeNode<String, EditorFiles.File> node) {
		int colon = node.getKey().indexOf(':');
		if (node.getContent() != null || colon < 0) return label(node);
		return label(node).copy().withColor(EditorTheme.current().kinds.of(node.getKey().substring(colon + 1)));
	}

	static Component label(TreeNode<String, EditorFiles.File> node) {
		EditorFiles.File entry = node.getContent();
		if (entry == null) return Component.literal(node.getKey().substring(node.getKey().indexOf(':') + 1));
		Component name = name(ResourceLocation.parse(entry.id()).getPath());
		if (!entry.editable() && entry.errors() > 0) return Component.translatable("ucm.editor.file.read_only_errors", name, entry.errors());
		if (!entry.editable()) return Component.translatable("ucm.editor.file.read_only", name);
		if (entry.errors() > 0) return Component.translatable("ucm.editor.file.errors", name, entry.errors());
		return name;
	}

	static Component name(String path) {
		String name = path.substring(path.indexOf('/') + 1);
		if (!TagFiles.isTag(path)) return Component.literal(name);
		return Component.translatable(path.startsWith(TagFiles.ITEMS) ? "ucm.editor.start.tag.items" : "ucm.editor.start.tag.entities").append(name.substring(name.indexOf('/')));
	}

	private FileLabels() {
	}
}
