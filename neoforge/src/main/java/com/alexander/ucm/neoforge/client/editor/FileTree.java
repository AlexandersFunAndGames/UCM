package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.EditorClient;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TreeList;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class FileTree extends TreeList<TreeNode<String, EditorFiles.File>> {
	static final String OTHERS = "/others";

	private final Map<String, TreeNode<String, EditorFiles.File>> nodes = new HashMap<>();
	private final Set<String> seen = new HashSet<>();
	private String revealed = "";

	FileTree(EditorScreen screen) {
		getTreeListStyle().hoverTexture(DynamicTexture.of(Themes::picked));
		setFlattenRoot(true);
		setClickToExpand(true);
		setSelectableNodeFilter(node -> node.getContent() != null);
		setNodeUISupplier(node -> textTemplate(FileLabels::colored).apply(node).style(s -> s.tooltips(FileLabels.label(node))));
		setOnNodeUICreated((node, row) -> row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 1) return;
			if (node.getContent() != null) FileMenu.file(screen, e, node.getContent());
			else if (node.getKey().startsWith(PackPicker.namespace() + ":")) {
				FileMenu.folder(screen, e, node.getKey().substring(node.getKey().indexOf(':') + 1));
			}
		}));
		setOnSelectedChanged(selected -> {
			if (!selected.isEmpty()) screen.picked(selected.iterator().next().getContent().id());
		});
	}

	@Override
	public String name() {
		return "tree-list";
	}

	boolean has(@Nullable String id) {
		return nodes.containsKey(id);
	}

	@Nullable
	EditorFiles.File file(@Nullable String id) {
		return has(id) ? nodes.get(id).getContent() : null;
	}

	void refresh() {
		TreeNode<String, EditorFiles.File> top = new TreeNode<>("");
		nodes.clear();
		String first = PackPicker.namespace() + ":";
		Comparator<EditorFiles.File> order = Comparator.comparing((EditorFiles.File file) -> !file.pack().equals(EditorClient.pack))
			.thenComparing(file -> !PackPicker.isListed(file.pack()))
			.thenComparing(EditorFiles.File::pack)
			.thenComparing(file -> !file.id().startsWith(first));
		for (EditorFiles.File entry : EditorClient.files.stream().map(file -> file.in(EditorClient.pack)).sorted(order).toList()) {
			ResourceLocation id = ResourceLocation.parse(entry.id());
			String path = id.getPath(), namespace = id.getNamespace();
			int slash = path.indexOf('/');
			TreeNode<String, EditorFiles.File> in = top;
			// TreeNode compares by key, folder keys need pack and namespace
			if (!entry.pack().equals(EditorClient.pack)) {
				in = top.getOrCreateChild(OTHERS).getOrCreateChild(entry.pack());
				namespace = entry.pack() + "/" + namespace;
			}
			String key = namespace + ":" + path.substring(0, Math.max(slash, 0));
			TreeNode<String, EditorFiles.File> folder = in.getOrCreateChild(namespace).getOrCreateChild(key);
			folder.addContent(path.substring(slash + 1), entry);
			nodes.put(entry.id(), folder.getOrCreateChild(path.substring(slash + 1)));
		}
		Set<String> open = new HashSet<>();
		for (TreeNode<String, EditorFiles.File> node : getExpandedNodes()) open.add(path(node));
		setRoot(top);
		expandAllNodesIf(top, node -> open.contains(path(node)) || !path(node).startsWith("/" + OTHERS) && seen.add(path(node)));
	}

	private static String path(TreeNode<String, EditorFiles.File> node) {
		return node.parent == null ? node.getKey() : path(node.parent) + "/" + node.getKey();
	}

	@Nullable
	static String otherPack(TreeNode<String, EditorFiles.File> node) {
		if (node.parent == null) return null;
		return node.parent.getKey().equals(OTHERS) ? node.getKey() : otherPack(node.parent);
	}

	void unfold() {
		seen.clear();
	}

	void reveal(@Nullable String id) {
		TreeNode<String, EditorFiles.File> node = nodes.get(id);
		String at = node == null ? "" : path(node);
		if (!at.equals(revealed)) expandNodeAlongPath(node);
		revealed = at;
		setSelected(node == null ? Set.of() : Set.of(node), false);
	}
}
