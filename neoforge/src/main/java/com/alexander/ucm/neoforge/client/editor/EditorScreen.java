package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePayload;
import com.alexander.ucm.neoforge.EditorLoadPayload;
import com.alexander.ucm.neoforge.EditorSavePayload;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextArea;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TreeList;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class EditorScreen extends ModularUIScreen implements EditorClient.Listener {
	private static final List<String> FOLDERS = List.of("events", "functions", "overrides", "data");
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private final UIElement root;
	private final Label title = new Label();
	private final Label status = new Label();
	private final Button save = new Button();
	private final Button delete = new Button();
	private final Button blocks = new Button();
	private final TreeList<TreeNode<String, EditorFiles.File>> tree = new TreeList<>();
	private final Map<String, TreeNode<String, EditorFiles.File>> nodes = new HashMap<>();
	private final Set<String> seen = new HashSet<>();
	private final UIElement workspace = new UIElement();
	private final BlockView blockView = new BlockView(this);
	private final Palette palette = new Palette(blockView);
	private final TextArea json = new TextArea() {
		@Override
		public boolean isEditable() {
			return editable && super.isEditable();
		}
	};
	private final ScrollerView errorList = new ScrollerView();

	@Nullable
	private String id;
	@Nullable
	private String loading;
	@Nullable
	private ScriptFile file;
	private boolean editable;
	private boolean dirty;
	private boolean blockMode = true;
	private int edits;
	private int savedAt = -1;
	private List<LoadError> errors = List.of();
	@Nullable
	private String selectedPath;
	@Nullable
	private Dialog dialog;

	private EditorScreen(UIElement root) {
		super(ModularUI.of(UI.of(root, StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC))), Component.translatable("ucm.editor.title"));
		this.root = root;
		EditorClient.listener = this;

		save.setText("ucm.editor.save").setOnClick(e -> save());
		delete.setText("ucm.editor.delete").setOnClick(e -> confirm(Component.translatable("ucm.editor.delete.confirm", id), "ucm.editor.delete", () -> PacketDistributor.sendToServer(new EditorDeletePayload(id))));
		blocks.setOnClick(e -> {
			blockView.flush();
			blockMode = !showingBlocks();
			showWorkspace();
		});
		title.layout(l -> l.flex(1));
		UIElement top = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4)).addChildren(
			title,
			new Button().setText("ucm.editor.new").setOnClick(e -> newFile()),
			save,
			delete,
			blocks,
			new Button().setText("ucm.editor.close").setOnClick(e -> onClose()));

		tree.setFlattenRoot(true);
		tree.setClickToExpand(true);
		tree.setSelectableNodeFilter(node -> node.getContent() != null);
		tree.setNodeUISupplier(TreeList.textTemplate(EditorScreen::label));
		tree.setOnSelectedChanged(selected -> {
			if (selected.isEmpty()) return;
			EditorFiles.File picked = selected.iterator().next().getContent();
			if (picked.id().equals(id)) return;
			blockView.flush();
			if (!dirty) {
				load(picked.id());
				return;
			}
			selectCurrent();
			confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", () -> load(picked.id()));
		});
		ScrollerView files = new ScrollerView().addScrollViewChild(tree);
		files.layout(l -> l.widthPercent(30));

		json.setLinesResponder(this::edited);
		json.layout(l -> l.flex(1).widthPercent(100));
		workspace.layout(l -> l.flex(1).flexDirection(FlexDirection.ROW).gapAll(4));
		UIElement middle = new UIElement().layout(l -> l.flex(1).flexDirection(FlexDirection.ROW).gapAll(4)).addChildren(files, workspace);

		errorList.layout(l -> l.height(52));
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100)).addChildren(top, middle, status, errorList);

		refreshTree();
		refresh();
		showWorkspace();
	}

	public static void open() {
		Minecraft.getInstance().setScreen(new EditorScreen());
	}

	public EditorScreen() {
		this(new UIElement());
	}

	@Override
	public void source(EditorFiles.Source source) {
		if (!source.id().equals(loading)) return;
		loading = null;
		show(source.id(), source.json(), source.editable(), source.errors());
		dirty = false;
		refresh();
	}

	@Override
	public void result(EditorFiles.Result result) {
		refreshTree();
		status.setText(Component.translatable(result.message()));
		if (result.id().equals(loading)) loading = null;
		if (result.id().equals(id)) changed(result);
		refresh();
	}

	private void changed(EditorFiles.Result result) {
		errors = result.errors();
		if (result.message().equals("ucm.editor.shadowed")) dirty = edits != savedAt;
		if (result.ok()) {
			boolean couldEdit = editable;
			EditorFiles.File saved = nodes.containsKey(id) ? nodes.get(id).getContent() : null;
			if (saved == null) {
				id = null;
				file = null;
				editable = false;
				errors = List.of();
				json.setValue(new String[0], false);
				dirty = false;
			} else {
				editable = saved.editable();
				dirty = edits != savedAt;
			}
			if (saved == null || couldEdit != editable) showWorkspace();
		}
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (showingBlocks() && !(modularUI.getFocusedElement() instanceof TextField) && blockView.shortcut(key, modifiers)) return true;
		return super.keyPressed(key, scanCode, modifiers);
	}

	@Override
	public void onClose() {
		if (dialog != null && dialog.getParent() != null) {
			dialog.close();
			return;
		}
		blockView.flush();
		if (dirty) confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", super::onClose);
		else super.onClose();
	}

	@Override
	public void removed() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		super.removed();
	}

	private void load(String fileId) {
		loading = fileId;
		PacketDistributor.sendToServer(new EditorLoadPayload(fileId));
	}

	private void show(String fileId, String text, boolean canEdit, List<LoadError> fileErrors) {
		id = fileId;
		editable = canEdit;
		errors = fileErrors;
		selectedPath = null;
		status.setText(Component.empty());
		json.setValue(text.split("\n", -1), false);
		decode(text);
		showWorkspace();
	}

	private void edited(String[] lines) {
		edits++;
		dirty = true;
		decode(String.join("\n", lines));
		refreshTitle();
	}

	private void decode(String text) {
		try {
			file = ScriptFile.decode(ResourceLocation.parse(id), JsonParser.parseString(text));
		} catch (JsonParseException e) {
			file = null;
		}
	}

	private void showWorkspace() {
		boolean showing = showingBlocks();
		blocks.setText(showing ? "ucm.editor.json" : "ucm.editor.blocks");
		workspace.clearAllChildren();
		if (!showing) {
			workspace.addChild(json);
			return;
		}
		blockView.show(file, ResourceLocation.parse(id), editable, selectedPath);
		workspace.addChildren(blockView, palette);
	}

	private boolean showingBlocks() {
		return blockMode && file != null && file.kind() != ScriptFile.Kind.DATA;
	}

	void blocksEdited() {
		edits++;
		dirty = true;
		json.setValue(pretty(file.encode()).split("\n", -1), false);
		refreshTitle();
	}

	void later(Runnable task) {
		minecraft.execute(task);
	}

	void copyToPack() {
		open(id, String.join("\n", json.getValue()));
	}

	static String pretty(JsonElement element) {
		StringWriter out = new StringWriter();
		JsonWriter writer = new JsonWriter(out);
		writer.setIndent("\t");
		GSON.toJson(element, writer);
		return out.toString();
	}

	private void save() {
		if (showingBlocks()) blockView.flush();
		savedAt = edits;
		String text = String.join("\n", json.getValue());
		if (text.length() > EditorFiles.MAX_JSON) {
			status.setText(Component.translatable("ucm.editor.too_large"));
			return;
		}
		PacketDistributor.sendToServer(new EditorSavePayload(id, text));
	}

	private void newFile() {
		blockView.flush();
		TextField namespace = new TextField().setTextRegexValidator("[a-z0-9_.-]{0,64}");
		namespace.setText(id == null ? "ucm" : ResourceLocation.parse(id).getNamespace(), false);
		Selector<String> folder = new Selector<String>().setCandidates(FOLDERS).setSelected("events", false);
		TextField name = new TextField().setTextRegexValidator("[a-z0-9_./-]{0,180}");
		name.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.new.name_hint")));

		Dialog form = new Dialog();
		form.setTitle("ucm.editor.new");
		form.overlay.layout(l -> l.width(200));
		form.addContent(field("ucm.editor.new.namespace", namespace));
		form.addContent(field("ucm.editor.new.folder", folder));
		form.addContent(field("ucm.editor.new.name", name));
		form.addButton(new Button().setText("ucm.editor.new.create").setOnClick(e -> {
			if (namespace.getValue().isEmpty() || name.getValue().isEmpty()) return;
			form.close();
			String fileId = namespace.getValue() + ":" + folder.getValue() + "/" + name.getValue();
			if (dirty) confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", () -> create(fileId));
			else create(fileId);
		}));
		form.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> form.close()));
		show(form);
	}

	private void create(String fileId) {
		String folder = fileId.substring(fileId.indexOf(':') + 1, fileId.indexOf('/'));
		open(fileId, switch (folder) {
			case "events" -> "{\n\t\"trigger\": \"entity_tick\",\n\t\"actions\": []\n}";
			case "functions" -> "{\n\t\"params\": {},\n\t\"body\": []\n}";
			case "overrides" -> "{\n\t\"target\": \"\",\n\t\"replace\": {}\n}";
			default -> "{\n}";
		});
	}

	void open(String fileId, String text) {
		show(fileId, text, true, List.of());
		dirty = true;
		refresh();
	}

	void prompt(String title, String value, String regex, Consumer<String> onDone) {
		TextField field = new TextField().setTextRegexValidator(regex);
		field.setText(value, false);
		Dialog ask = new Dialog();
		ask.setTitle(title);
		ask.overlay.layout(l -> l.width(200));
		ask.addContent(field.layout(l -> l.widthPercent(100)));
		ask.addButton(new Button().setText("ucm.editor.done").setOnClick(e -> {
			ask.close();
			later(() -> onDone.accept(field.getValue()));
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		show(ask);
	}

	static UIElement field(String label, UIElement input) {
		input.layout(l -> l.flex(1));
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(new Label().setText(label).layout(l -> l.width(56)), input);
	}

	private void confirm(Component message, String action, Runnable onConfirm) {
		Dialog ask = new Dialog();
		ask.titleBar.setDisplay(false);
		ask.addContent(new Label().textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).setText(message).layout(l -> l.widthPercent(100)));
		ask.addButton(new Button().setText(action).setOnClick(e -> {
			ask.close();
			onConfirm.run();
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		show(ask);
	}

	private void show(Dialog shown) {
		dialog = shown;
		shown.show(root);
	}

	private void refreshTree() {
		TreeNode<String, EditorFiles.File> top = new TreeNode<>("");
		nodes.clear();
		for (EditorFiles.File entry : EditorClient.files) {
			ResourceLocation fileId = ResourceLocation.parse(entry.id());
			String path = fileId.getPath();
			int slash = path.indexOf('/');
			TreeNode<String, EditorFiles.File> folder = top.getOrCreateChild(fileId.getNamespace()).getOrCreateChild(fileId.getNamespace() + ":" + path.substring(0, Math.max(slash, 0)));
			folder.addContent(path.substring(slash + 1), entry);
			nodes.put(entry.id(), folder.getOrCreateChild(path.substring(slash + 1)));
		}
		Set<String> open = new HashSet<>();
		for (TreeNode<String, EditorFiles.File> node : tree.getExpandedNodes()) open.add(path(node));
		tree.setRoot(top);
		tree.expandAllNodesIf(top, node -> open.contains(path(node)) || seen.add(path(node)));
		selectCurrent();
	}

	private static String path(TreeNode<String, EditorFiles.File> node) {
		return node.parent == null ? node.getKey() : path(node.parent) + "/" + node.getKey();
	}

	private void selectCurrent() {
		tree.setSelected(id != null && nodes.containsKey(id) ? Set.of(nodes.get(id)) : Set.of(), false);
	}

	private static Component label(TreeNode<String, EditorFiles.File> node) {
		EditorFiles.File entry = node.getContent();
		if (entry == null) return Component.literal(node.getKey().substring(node.getKey().indexOf(':') + 1));
		if (!entry.editable() && entry.errors() > 0) return Component.translatable("ucm.editor.file.read_only_errors", node.getKey(), entry.errors());
		if (!entry.editable()) return Component.translatable("ucm.editor.file.read_only", node.getKey());
		if (entry.errors() > 0) return Component.translatable("ucm.editor.file.errors", node.getKey(), entry.errors());
		return Component.literal(node.getKey());
	}

	private void refresh() {
		refreshTitle();
		save.setActive(id != null && editable);
		blocks.setActive(file != null && file.kind() != ScriptFile.Kind.DATA);
		delete.setActive(id != null && editable && nodes.containsKey(id));
		selectCurrent();
		errorList.clearAllScrollViewChildren();
		if (errors.isEmpty()) errorList.addScrollViewChild(new Label().setText(id == null ? "ucm.editor.errors.none_open" : "ucm.editor.errors.none"));
		for (LoadError error : errors) {
			Label row = new Label();
			row.setText(error.path().isEmpty() ? Component.literal(error.message()) : Component.translatable("ucm.editor.error", error.path(), error.message()));
			row.addEventListener(UIEvents.CLICK, e -> {
				selectedPath = error.path();
				if (showingBlocks()) blockView.reveal(error.path());
			});
			errorList.addScrollViewChild(row);
		}
	}

	private void refreshTitle() {
		if (id == null) title.setText("ucm.editor.no_file");
		else if (!editable) title.setText(Component.translatable("ucm.editor.file.read_only", fileName()));
		else if (dirty) title.setText(Component.translatable("ucm.editor.unsaved", fileName()));
		else title.setText(fileName());
	}

	private Component fileName() {
		ResourceLocation fileId = ResourceLocation.parse(id);
		return Component.translatable("ucm.editor.file.id", fileId.getNamespace(), fileId.getPath());
	}
}
