package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorCheckPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePayload;
import com.alexander.ucm.neoforge.EditorLoadPayload;
import com.alexander.ucm.neoforge.EditorSavePayload;
import com.alexander.ucm.neoforge.client.editor.anim.AnimationScreen;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TreeList;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class EditorScreen extends FittedScreen implements EditorClient.Listener {
	private static final Pattern SYNTAX_LINE = Pattern.compile("line (\\d+)");
	private static final List<String> FOLDERS = List.of("events", "functions", "overrides", "data", "goals", "ai");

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
	private final JsonArea json = new JsonArea() {
		@Override
		public boolean isEditable() {
			return editable && super.isEditable();
		}
	};
	private final Label info = new Label();
	private final UIElement jsonPane = new UIElement();
	private final ScrollerView errorList = new ScrollerView();

	@Nullable
	private String id;
	@Nullable
	private String loading;
	@Nullable
	private ScriptFile file;
	private boolean editable;
	private boolean dirty;
	private String base = "null";
	@Nullable
	private String sent;
	private boolean blockMode = true;
	private boolean showingBlocks;
	private int edits;
	private int savedAt = -1;
	private int checkIn;
	private List<LoadError> errors = List.of();
	@Nullable
	private String selectedPath;
	@Nullable
	private Dialog dialog;
	@Nullable
	private Component syntaxError;
	private int syntaxLine = -1;

	private EditorScreen(UIElement root) {
		super(root, Component.translatable("ucm.editor.title"));
		this.root = root;
		EditorClient.listener = this;

		save.setText("ucm.editor.save").setOnClick(e -> save());
		delete.setText("ucm.editor.delete").setOnClick(e -> confirm(Component.translatable("ucm.editor.delete.confirm", id), "ucm.editor.delete", () -> PacketDistributor.sendToServer(new EditorDeletePayload(id))));
		blocks.setOnClick(e -> {
			blockView.flush();
			blockMode = !showingBlocks;
			showWorkspace();
			showErrors();
		});
		title.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flex(1));
		UIElement top = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4)).addChildren(
			title,
			new Button().setText("ucm.editor.new").setOnClick(e -> newFile()),
			save,
			delete,
			blocks,
			new Button().setText("ucm.editor.animations").setOnClick(e -> leave(AnimationScreen::open)),
			Themes.button(() -> {
				json.recolor();
				if (showingBlocks) blockView.rebuild();
			}),
			new Button().setText("ucm.editor.close").setOnClick(e -> {
				if (id == null) onClose();
				else leave(() -> {
					loading = null;
					status.setText(Component.empty());
					closeFile();
				});
			}));

		tree.getTreeListStyle().hoverTexture(DynamicTexture.of(Themes::picked));
		tree.setFlattenRoot(true);
		tree.setClickToExpand(true);
		tree.setSelectableNodeFilter(node -> node.getContent() != null);
		tree.setNodeUISupplier(node -> TreeList.textTemplate(EditorScreen::label).apply(node).style(s -> s.tooltips(label(node))));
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
		json.moved = this::refreshInfo;
		json.layout(l -> l.flex(1).widthPercent(100));
		json.textAreaStyle(s -> s.font(Constants.id("json")));
		info.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100).height(10));
		jsonPane.layout(l -> l.flex(1).gapAll(2)).addChildren(json, info);
		workspace.layout(l -> l.flex(1).flexDirection(FlexDirection.ROW).gapAll(4));
		UIElement middle = new UIElement().layout(l -> l.flex(1).flexDirection(FlexDirection.ROW).gapAll(4)).addChildren(files, workspace);

		errorList.layout(l -> l.height(52));
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100)).addChildren(top, middle, status, errorList);

		status.setText(Component.empty());
		refreshTree();
		refresh();
		showWorkspace();
		if (EditorClient.script != null) {
			open(EditorClient.script.id(), EditorClient.script.text(), EditorClient.script.base());
			EditorClient.script = null;
		}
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
		base = source.json();
		dirty = false;
		refresh();
	}

	@Override
	public void result(int batch, EditorFiles.Result result) {
		refreshTree();
		status.setText(Component.translatable(result.message()));
		if (result.id().equals(loading)) loading = null;
		if (result.id().equals(id)) {
			if (result.ok() && sent != null) base = sent;
			if (result.message().equals(EditorFiles.CHANGED)) base = "";
			sent = null;
			changed(result);
		}
		refresh();
	}

	@Override
	public void checked(int edit, String fileId, List<LoadError> found) {
		if (edit != edits || !fileId.equals(id)) return;
		errors = found;
		showErrors();
	}

	@Override
	public void tick() {
		super.tick();
		if (checkIn == 0 || --checkIn > 0 || file == null) return;
		String text = String.join("\n", json.getValue());
		if (text.length() <= EditorFiles.MAX_JSON) PacketDistributor.sendToServer(new EditorCheckPayload(edits, id, text));
	}

	private void changed(EditorFiles.Result result) {
		if (result.ok() && edits == savedAt) errors = result.errors();
		else checkIn = 1;
		if (result.ok()) {
			boolean couldEdit = editable;
			EditorFiles.File saved = nodes.containsKey(id) ? nodes.get(id).getContent() : null;
			if (saved == null) closeFile();
			else {
				editable = saved.editable();
				dirty = edits != savedAt;
				if (!dirty && result.message().equals("ucm.editor.shadowed")) {
					load(id);
					status.setText(Component.translatable(result.message()));
				}
				if (couldEdit != editable) showWorkspace();
			}
		}
	}

	private void closeFile() {
		id = null;
		file = null;
		json.file = null;
		json.hidePopup();
		editable = false;
		errors = List.of();
		syntaxError = null;
		syntaxLine = -1;
		json.setValue(new String[0], false);
		dirty = false;
		showWorkspace();
		refresh();
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, EditorTheme.current().back);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (showingBlocks && !(modularUI.getFocusedElement() instanceof TextField) && blockView.shortcut(key, modifiers)) return true;
		if (key == GLFW.GLFW_KEY_ESCAPE && json.popupOpen()) {
			json.hidePopup();
			return true;
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	@Override
	public void onClose() {
		if (dialog != null && dialog.getParent() != null) {
			dialog.close();
			return;
		}
		leave(super::onClose);
	}

	private void leave(Runnable then) {
		blockView.flush();
		if (dirty) confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", () -> {
			dirty = false;
			then.run();
		});
		else then.run();
	}

	@Override
	public void removed() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		blockView.flush();
		if (dirty) EditorClient.script = new EditorClient.Script(id, String.join("\n", json.getValue()), base);
		super.removed();
	}

	private void load(String fileId) {
		loading = fileId;
		dirty = false;
		status.setText(Component.empty());
		PacketDistributor.sendToServer(new EditorLoadPayload(fileId));
	}

	private void show(String fileId, String text, boolean canEdit, List<LoadError> fileErrors) {
		id = fileId;
		sent = null;
		editable = canEdit;
		errors = fileErrors;
		selectedPath = null;
		checkIn = 0;
		json.file = ResourceLocation.parse(fileId);
		json.hidePopup();
		json.setValue(text.split("\n", -1), false);
		decode(text);
		showWorkspace();
	}

	private void edited(String[] lines) {
		edits++;
		dirty = true;
		checkIn = 10;
		decode(String.join("\n", lines));
		if (file == null) dropErrors();
		blocks.setActive(file != null && file.hasBlocks());
		refreshTitle();
	}

	private void decode(String text) {
		syntaxError = null;
		syntaxLine = -1;
		try {
			file = ScriptFile.decode(ResourceLocation.parse(id), JsonParser.parseString(text));
		} catch (JsonParseException e) {
			file = null;
			String message = (e.getCause() == null ? e : e.getCause()).getMessage();
			syntaxError = Component.translatable("ucm.editor.syntax_error", message == null ? "" : message.lines().findFirst().orElse(""));
			Matcher line = message == null ? null : SYNTAX_LINE.matcher(message);
			if (line != null && line.find()) syntaxLine = Integer.parseInt(line.group(1)) - 1;
		}
		markErrors();
	}

	private void refreshInfo() {
		Component text = json.info();
		if (text == null && syntaxError != null) text = syntaxError.copy().withStyle(s -> s.withColor(json.getTextAreaStyle().errorColor() & 0xFFFFFF));
		info.setText(text == null ? Component.empty() : text);
	}

	private void markErrors() {
		List<String> paths = errors.stream().map(LoadError::path).filter(path -> !path.isEmpty()).toList();
		List<Integer> lines = Cursor.lines(String.join("\n", json.getValue()), paths);
		json.mark(lines.stream().map(line -> line - 1).collect(Collectors.toSet()), syntaxLine);
	}

	private void showWorkspace() {
		showingBlocks = blockMode && file != null && file.hasBlocks();
		blocks.setText(showingBlocks ? "ucm.editor.json" : "ucm.editor.blocks");
		workspace.clearAllChildren();
		if (!showingBlocks) {
			workspace.addChild(jsonPane);
			return;
		}
		blockView.mark(errors);
		blockView.show(file, ResourceLocation.parse(id), editable, selectedPath);
		palette.update(ResourceLocation.parse(id), String.join("\n", json.getValue()));
		workspace.addChild(blockView);
		if (file.kind() != ScriptFile.Kind.DATA && file.kind() != ScriptFile.Kind.AI) workspace.addChild(palette);
	}

	private void dropErrors() {
		errors = List.of();
		showErrors();
	}

	void blocksEdited(boolean moved) {
		edits++;
		dirty = true;
		checkIn = 1;
		String text = EditorFiles.pretty(file.encode());
		json.setValue(text.split("\n", -1), false);
		palette.update(ResourceLocation.parse(id), text);
		if (moved) dropErrors();
		refreshTitle();
	}

	@Nullable
	Component variable(String name) {
		return palette.variable(name).map(JsonArea::line).orElse(null);
	}

	ValueType variableType(String name) {
		return palette.variable("$" + name).map(variable -> ValueType.parse(variable.type())).orElse(ValueType.ANY);
	}

	void later(Runnable task) {
		minecraft.execute(task);
	}

	void copyToPack() {
		open(id, String.join("\n", json.getValue()), base);
	}

	private void save() {
		if (showingBlocks) blockView.flush();
		savedAt = edits;
		String text = String.join("\n", json.getValue());
		if (text.length() > EditorFiles.MAX_JSON) {
			status.setText(Component.translatable("ucm.editor.too_large"));
			return;
		}
		sent = text;
		PacketDistributor.sendToServer(new EditorSavePayload(id, text, base));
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
		if (nodes.containsKey(fileId)) {
			load(fileId);
			status.setText(Component.translatable("ucm.editor.new.exists", fileId));
			return;
		}
		String folder = fileId.substring(fileId.indexOf(':') + 1, fileId.indexOf('/'));
		open(fileId, Starters.of(folder));
	}

	void open(String fileId, String text) {
		open(fileId, text, "null");
	}

	private void open(String fileId, String text, String from) {
		status.setText(Component.empty());
		show(fileId, text, true, List.of());
		base = from;
		dirty = true;
		edits++;
		checkIn = 1;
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

	@Override
	protected void show(Dialog shown) {
		dialog = shown;
		shown.show(root);
	}

	private void refreshTree() {
		ClientIds.clear();
		IdSearch.clear();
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
		blocks.setActive(file != null && file.hasBlocks());
		delete.setActive(id != null && nodes.containsKey(id) && nodes.get(id).getContent().pack().equals(EditorFiles.PACK));
		selectCurrent();
		showErrors();
	}

	private void showErrors() {
		markErrors();
		blockView.mark(errors);
		errorList.clearAllScrollViewChildren();
		if (errors.isEmpty()) errorList.addScrollViewChild(new Label().setText(id == null ? "ucm.editor.errors.none_open" : "ucm.editor.errors.none"));
		for (LoadError error : errors) {
			Label row = new Label();
			Component place = showingBlocks ? blockView.where(error.path()) : Component.literal(error.path());
			row.setText(error.path().isEmpty() ? Component.literal(error.message()) : Component.translatable("ucm.editor.error", place, error.message()));
			row.addEventListener(UIEvents.CLICK, e -> {
				selectedPath = error.path();
				if (showingBlocks) blockView.reveal(error.path());
				else json.reveal(Cursor.line(String.join("\n", json.getValue()), error.path()) - 1);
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
