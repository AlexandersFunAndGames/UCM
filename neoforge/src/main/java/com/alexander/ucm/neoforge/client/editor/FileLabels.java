package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.PackMirrors;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.neoforge.EditorRenamePayload;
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
		return node.getContent() == null ? folder(node) : file(node.getContent());
	}

	static Component file(EditorFiles.File entry) {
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
		// namespaces have no colon
		return key.contains(":") ? Component.translatableWithFallback("ucm.editor.folder." + folder, folder) : Component.literal(folder);
	}

	static Component mirror(PackMirrors.State state) {
		List<String> files = state.files();
		Object names = String.join(", ", files.subList(0, Math.min(5, files.size())));
		if (files.size() > 5) names = Component.translatable("ucm.editor.renamed.more", names, files.size() - 5);
		return Component.translatable(state.message(), names, files.size(), state.folder());
	}

	static Component result(EditorFiles.Result result, FileTree tree, @Nullable EditorRenamePayload renaming) {
		if (result.message().equals("ucm.editor.copied") && tree.has(result.id())) {
			return Component.translatable("ucm.editor.copied.pack", PackPicker.name(tree.file(result.id()).pack(), false));
		}
		if (renaming == null || !isRenamed(result.message())) return PackPicker.message(result.message(), String.join(", ", result.used()));
		return renamed(result.message(), result.used(), tree.file(renaming.from()));
	}

	static boolean isRenamed(String message) {
		return message.equals("ucm.editor.renamed") || message.equals("ucm.editor.damage_type.renamed");
	}

	static Component renamed(String message, List<String> used, @Nullable EditorFiles.File back) {
		Object names = String.join(", ", used.subList(0, Math.min(3, used.size())));
		if (used.size() > 3) names = Component.translatable("ucm.editor.renamed.more", names, used.size() - 3);
		// a damage type only changes on the next world open, so nothing loads the old name yet
		if (back == null || !message.equals("ucm.editor.renamed")) {
			return used.isEmpty() ? Component.translatable(message) : Component.translatable(message + ".used", names);
		}
		String pack = back.pack().substring(back.pack().indexOf('/') + 1);
		return used.isEmpty() ? Component.translatable("ucm.editor.renamed.back", pack)
			: Component.translatable("ucm.editor.renamed.back.used", pack, names);
	}

	static Component name(String path) {
		String name = path.substring(path.indexOf('/') + 1);
		if (!TagFiles.isTag(path)) return Component.literal(name);
		return Component.translatable(tagKind(path)).append(name.substring(name.indexOf('/')));
	}

	static String tagKind(String path) {
		if (path.startsWith(TagFiles.ITEMS)) return "ucm.editor.start.tag.items";
		return path.startsWith(TagFiles.DAMAGE_TYPES) ? "ucm.editor.start.tag.damage_types" : "ucm.editor.start.tag.entities";
	}

	private FileLabels() {
	}
}
