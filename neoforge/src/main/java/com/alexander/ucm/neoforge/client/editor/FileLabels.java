package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.TagFiles;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

final class FileLabels {
	static Component colored(TreeNode<String, EditorFiles.File> node) {
		String pack = FileTree.otherPack(node);
		if (node.getContent() != null ? !node.getContent().editable() : pack != null && !PackPicker.isListed(pack)) {
			return label(node).copy().withColor(EditorTheme.current().fadedOnList());
		}
		int colon = node.getKey().lastIndexOf(':');
		if (node.getContent() != null || node.getKey().equals(pack) || colon < 0) return label(node);
		return label(node).copy().withColor(EditorTheme.current().kinds.of(node.getKey().substring(colon + 1)));
	}

	static Component label(TreeNode<String, EditorFiles.File> node) {
		EditorFiles.File entry = node.getContent();
		if (entry == null) return folder(node);
		Component name = name(ResourceLocation.parse(entry.id()).getPath());
		boolean readOnly = !entry.editable() && PackPicker.isListed(entry.pack());
		if (readOnly && entry.errors() > 0) return Component.translatable("ucm.editor.file.read_only_errors", name, entry.errors());
		if (readOnly) return Component.translatable("ucm.editor.file.read_only", name);
		if (entry.errors() > 0) return Component.translatable("ucm.editor.file.errors", name, entry.errors());
		return name;
	}

	private static Component folder(TreeNode<String, EditorFiles.File> node) {
		String key = node.getKey();
		if (key.equals(FileTree.OTHERS)) return Component.translatable("ucm.editor.folder.others");
		if (key.equals(FileTree.otherPack(node))) {
			Component name = PackPicker.name(key, true);
			return PackPicker.isListed(key) ? name : Component.translatable("ucm.editor.file.read_only", name);
		}
		String folder = key.substring(Math.max(key.lastIndexOf('/'), key.lastIndexOf(':')) + 1);
		return folder.equals("lang") ? Component.translatable("ucm.editor.folder.lang") : Component.literal(folder);
	}

	static Component renamed(List<String> used, @Nullable EditorFiles.File back) {
		Object names = String.join(", ", used.subList(0, Math.min(3, used.size())));
		if (used.size() > 3) names = Component.translatable("ucm.editor.renamed.more", names, used.size() - 3);
		if (back == null) {
			return used.isEmpty() ? Component.translatable("ucm.editor.renamed") : Component.translatable("ucm.editor.renamed.used", names);
		}
		String pack = back.pack().substring(back.pack().indexOf('/') + 1);
		return used.isEmpty() ? Component.translatable("ucm.editor.renamed.back", pack)
			: Component.translatable("ucm.editor.renamed.back.used", pack, names);
	}

	static Component name(String path) {
		String name = path.substring(path.indexOf('/') + 1);
		if (!TagFiles.isTag(path)) return Component.literal(name);
		String kind = path.startsWith(TagFiles.ITEMS) ? "ucm.editor.start.tag.items" : "ucm.editor.start.tag.entities";
		return Component.translatable(kind).append(name.substring(name.indexOf('/')));
	}

	private FileLabels() {
	}
}
