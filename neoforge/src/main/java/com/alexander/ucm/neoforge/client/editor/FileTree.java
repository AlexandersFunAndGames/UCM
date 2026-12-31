package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TreeList;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

class FileTree extends TreeList<TreeNode<String, EditorFiles.File>> {
	static final String OTHERS = "/others";

	// open or folded by pack and path, kept until the game closes
	private static final Map<String, Boolean> folds = new HashMap<>();
	private static String revealed = "";

	private final EditorScreen screen;
	final TextField find = new TextField();
	// every file, nodes only has the ones the search shows
	private final Map<String, EditorFiles.File> files = new HashMap<>();
	private final Map<String, TreeNode<String, EditorFiles.File>> nodes = new HashMap<>();
	private String query = "";

	static void leftWorld() {
		folds.clear();
		revealed = "";
	}

	FileTree(EditorScreen screen) {
		this.screen = screen;
		find.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.search", EditorKeys.name(EditorKeys.FIND))));
		find.setTextResponder(text -> {
			query = text.toLowerCase(Locale.ROOT);
			refresh();
			reveal(screen.id);
		});
		find.setId("file_search");
		// rename and delete only act while this has focus
		setFocusable(true);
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
		return files.containsKey(id);
	}

	@Nullable
	EditorFiles.File file(@Nullable String id) {
		return files.get(id);
	}

	void refresh() {
		TreeNode<String, EditorFiles.File> top = new TreeNode<>("");
		files.clear();
		nodes.clear();
		String first = PackPicker.namespace() + ":";
		Comparator<EditorFiles.File> order = Comparator.comparing((EditorFiles.File file) -> !file.pack().equals(EditorClient.pack))
			.thenComparing(file -> !PackPicker.isListed(file.pack()))
			.thenComparing(EditorFiles.File::pack)
			.thenComparing(file -> !file.id().startsWith(first));
		for (EditorFiles.File entry : EditorClient.files.stream().map(file -> file.in(EditorClient.pack)).sorted(order).toList()) {
			files.put(entry.id(), entry);
			if (!entry.id().toLowerCase(Locale.ROOT).contains(query)
				&& !FileLabels.file(entry).getString().toLowerCase(Locale.ROOT).contains(query)) continue;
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
		setRoot(top);
		open(top);
		if (nodes.isEmpty() && !query.isEmpty()) addChild(new Label().setText(Component.translatable("ucm.editor.search.none")));
	}

	// folded folders get their children opened too, they show once the parent does
	private void open(TreeNode<String, EditorFiles.File> node) {
		// other packs start out folded
		if (!query.isEmpty() || folds.getOrDefault(fold(node), !fold(node).contains("/" + OTHERS))) expandNode(node);
		for (TreeNode<String, EditorFiles.File> child : node.getChildren()) open(child);
	}

	@Override
	public void expandNode(TreeNode<String, EditorFiles.File> node) {
		// searching unfolds everything, don't remember that
		if (query.isEmpty() && !node.isLeaf()) folds.put(fold(node), true);
		super.expandNode(node);
	}

	@Override
	public void collapseNode(TreeNode<String, EditorFiles.File> node) {
		if (query.isEmpty() && isNodeExpanded(node)) folds.put(fold(node), false);
		super.collapseNode(node);
	}

	private static String fold(TreeNode<String, EditorFiles.File> node) {
		return EditorClient.pack + path(node);
	}

	private static String path(TreeNode<String, EditorFiles.File> node) {
		return node.parent == null ? node.getKey() : path(node.parent) + "/" + node.getKey();
	}

	@Nullable
	static String otherPack(TreeNode<String, EditorFiles.File> node) {
		if (node.parent == null) return null;
		return node.parent.getKey().equals(OTHERS) ? node.getKey() : otherPack(node.parent);
	}

	void reveal(@Nullable String id) {
		TreeNode<String, EditorFiles.File> node = nodes.get(id);
		if (node != null && query.isEmpty()) {
			String at = fold(node);
			if (!at.equals(revealed)) expandNodeAlongPath(node);
			revealed = at;
		}
		setSelected(node == null ? Set.of() : Set.of(node), false);
	}

	// opens a pack under Other Packs
	void jump(String pack) {
		if (!query.isEmpty()) find.setText("");
		TreeNode<String, EditorFiles.File> others = child(root, OTHERS), node = others == null ? null : child(others, pack);
		if (node == null) return;
		expandNode(others);
		expandNode(node);
		node.getChildren().forEach(this::expandNode);
		UIElement row = nodeUIs.get(node);
		// new rows only have a place once they're laid out
		getChildren().stream().filter(each -> each.getSizeHeight() <= 0).findFirst()
			.ifPresentOrElse(fresh -> fresh.addEventListener(UIEvents.LAYOUT_CHANGED, e -> {
				fresh.removeEventListener(UIEvents.LAYOUT_CHANGED, e.currentListener);
				scrollTo(row);
			}), () -> scrollTo(row));
	}

	@Nullable
	private static TreeNode<String, EditorFiles.File> child(TreeNode<String, EditorFiles.File> node, String key) {
		return node.getChildren().stream().filter(child -> child.getKey().equals(key)).findFirst().orElse(null);
	}

	private void scrollTo(UIElement row) {
		ScrollerView scroller = getFirstAncestorOfType(ScrollerView.class);
		// from the bottom, so the pack ends up at the top
		scroller.verticalScroller.setValue(1F);
		scroller.scrollToChild(row);
	}

	// rename and delete, same as the right click menu
	boolean pressed(int key, int scanCode) {
		boolean rename = EditorKeys.pressed(EditorKeys.RENAME, key, scanCode);
		if (!rename && !EditorKeys.pressed(EditorKeys.DELETE, key, scanCode) || getSelected().isEmpty()) return false;
		EditorFiles.File file = getSelected().iterator().next().getContent();
		if (rename ? !FileMenu.changes(file) : !FileMenu.deletes(file)) return false;
		if (rename) screen.fileOps.rename(file.id());
		else screen.fileOps.delete(file.id());
		return true;
	}
}
