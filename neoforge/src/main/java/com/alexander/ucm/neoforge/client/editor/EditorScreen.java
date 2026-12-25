package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorCheckPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePackPayload;
import com.alexander.ucm.neoforge.EditorDeletePayload;
import com.alexander.ucm.neoforge.EditorLoadPayload;
import com.alexander.ucm.neoforge.EditorRenamePayload;
import com.alexander.ucm.neoforge.EditorSavePayload;
import com.alexander.ucm.neoforge.client.editor.anim.AnimationScreen;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TreeList;
import com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class EditorScreen extends FittedScreen implements BlockHost {
	private static final Pattern SYNTAX_LINE = Pattern.compile("line (\\d+)");

	private final UIElement root;
	private final Label title = new Label();
	final Label status = new Label();
	private final PackIcons icons = new PackIcons();
	private final PackPicker packs = new PackPicker(icons, pack -> switchPack(pack, Component.empty()));
	private final UIElement head = new UIElement();
	private final Button save = new Button();
	private final Button rename = new Button();
	private final Button delete = new Button();
	private final Button blocks = new Button();
	private final TreeList<TreeNode<String, EditorFiles.File>> tree = new TreeList<>();
	private final Map<String, TreeNode<String, EditorFiles.File>> nodes = new HashMap<>();
	private final Set<String> seen = new HashSet<>();
	private final UIElement bar = new UIElement(), workspace = new UIElement();
	private final BlockView blockView = new BlockView(this);
	private final Palette palette = new Palette(blockView);
	private final JsonArea json = new JsonArea() {
		@Override
		public boolean isEditable() {
			return editable && super.isEditable();
		}

		@Override
		protected void onExecuteCommand(UIEvent event) {
			boolean redo = CommandEvents.REDO.equals(event.command);
			if (file != null && isEditable() && getHistoryStack().getCurrent() == null && (redo || CommandEvents.UNDO.equals(event.command))) {
				if (redo && file.canRedo()) file.redo();
				else if (!redo && file.canUndo()) file.undo();
				else return;
				blocksEdited(true);
			} else super.onExecuteCommand(event);
		}
	};
	private StartPage startPage = new StartPage(this);
	private final Label info = new Label();
	private final UIElement jsonPane = new UIElement();
	private final ScrollerView errorList = new ScrollerView();

	@Nullable
	private NewPack newPack;
	@Nullable
	private PackSettings packSettings;
	private Runnable afterPack;
	private boolean firstPack;
	@Nullable
	private String id;
	@Nullable
	private String loading;
	@Nullable
	private ScriptFile file;
	@Nullable
	private ScriptFile kept;
	private boolean editable;
	private boolean dirty;
	private String base = "null";
	@Nullable
	private String sent;
	@Nullable
	private EditorRenamePayload renaming;
	@Nullable
	private Runnable afterLoad;
	private boolean blockMode = true;
	private boolean showingBlocks;
	private int edits;
	private int savedAt = -1;
	private int checkIn;
	private List<LoadError> errors = List.of();
	@Nullable
	private String selectedPath;
	@Nullable
	private Component syntaxError;
	private int syntaxLine = -1;

	private EditorScreen(UIElement root) {
		super(root, Component.translatable("ucm.editor.title"));
		this.root = root;
		EditorClient.listener = this;

		save.setText("ucm.editor.save").setOnClick(e -> save()).style(s -> s.tooltips(Component.translatable("ucm.editor.save.tooltip")));
		rename.setText("ucm.editor.rename").setOnClick(e -> rename(id));
		delete.setText("ucm.editor.delete").setOnClick(e -> delete(id));
		blocks.setOnClick(e -> {
			blockView.flush();
			blockMode = !showingBlocks;
			showWorkspace();
			showErrors();
		});
		save.setId("save");
		blocks.setId("blocks");
		palette.setId("palette");
		title.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flexGrow(1).flexShrink(1));
		Label pack = new Label();
		pack.textStyle(s -> s.adaptiveWidth(true)).setText("ucm.editor.pack");
		Button manage = new Button();
		manage.setText("ucm.editor.pack.manage").setOnClick(e -> PackMenu.open(this, manage)).setId("manage");
		head.layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(6).flexGrow(1).flexShrink(1)).addChildren(pack, packs, manage, title);
		bar.layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4)).addChildren(
			head,
			new Button().setText("ucm.editor.new").setOnClick(e -> newFile()).setId("new_file"),
			save,
			rename,
			delete,
			blocks,
			new Button().setText("ucm.editor.animations").setOnClick(e -> leave(AnimationScreen::open)).setId("animations"),
			tutorial,
			theme,
			window,
			new Button().setText("ucm.editor.close").setOnClick(e -> {
				if (id == null) onClose();
				else leave(() -> {
					loading = null;
					status.setText(Component.empty());
					closeFile();
				});
			}).setId("close"));

		tree.getTreeListStyle().hoverTexture(DynamicTexture.of(Themes::picked));
		tree.setFlattenRoot(true);
		tree.setClickToExpand(true);
		tree.setSelectableNodeFilter(node -> node.getContent() != null);
		tree.setNodeUISupplier(node -> TreeList.textTemplate(EditorScreen::colored).apply(node).style(s -> s.tooltips(label(node))));
		tree.setOnNodeUICreated((node, row) -> row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 1) return;
			if (node.getContent() != null) FileMenu.file(this, e, node.getContent());
			else if (node.getKey().startsWith(PackPicker.namespace() + ":")) FileMenu.folder(this, e, node.getKey().substring(node.getKey().indexOf(':') + 1));
		}));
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
			confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", () -> {
				kept = null;
				load(picked.id());
			});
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

		status.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		errorList.layout(l -> l.height(52));
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100)).addChildren(bar, middle, status, errorList);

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
		open(EditorScreen.class, EditorScreen::new);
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
		if (afterLoad != null) {
			Runnable then = afterLoad;
			afterLoad = null;
			then.run();
		}
	}

	@Override
	public void result(int batch, EditorFiles.Result result) {
		refreshTree();
		status.setText(message(result));
		if (result.id().equals(loading)) loading = null;
		if (renaming != null && result.id().equals(renaming.to())) {
			if (result.message().equals("ucm.editor.renamed") && renaming.from().equals(id)) renamed(result);
			renaming = null;
		} else if (result.id().equals(id)) {
			if (result.ok() && sent != null) base = sent;
			if (result.message().equals(EditorFiles.CHANGED)) base = "";
			if (result.message().equals("ucm.editor.not_found")) base = "null";
			sent = null;
			changed(result);
		}
		refresh();
	}

	private Component message(EditorFiles.Result result) {
		if (result.message().equals("ucm.editor.copied") && nodes.containsKey(result.id())) {
			return Component.translatable("ucm.editor.copied.pack", PackPicker.name(nodes.get(result.id()).getContent().pack(), false));
		}
		if (renaming == null || !result.message().equals("ucm.editor.renamed")) return PackPicker.message(result.message());
		List<String> used = result.used();
		Object names = String.join(", ", used.subList(0, Math.min(3, used.size())));
		if (used.size() > 3) names = Component.translatable("ucm.editor.renamed.more", names, used.size() - 3);
		TreeNode<String, EditorFiles.File> back = nodes.get(renaming.from());
		if (back == null) return used.isEmpty() ? Component.translatable("ucm.editor.renamed") : Component.translatable("ucm.editor.renamed.used", names);
		String pack = back.getContent().pack().substring(back.getContent().pack().indexOf('/') + 1);
		return used.isEmpty() ? Component.translatable("ucm.editor.renamed.back", pack) : Component.translatable("ucm.editor.renamed.back.used", pack, names);
	}

	private void renamed(EditorFiles.Result result) {
		blockView.flush();
		id = result.id();
		json.schema = new Schema(ResourceLocation.parse(id), ClientIds::ids);
		errors = result.errors();
		kept = null;
		decode(String.join("\n", json.getValue()));
		showWorkspace();
	}

	@Override
	public void checked(int edit, String fileId, List<LoadError> found) {
		if (edit != edits || !fileId.equals(id)) return;
		errors = found;
		showErrors();
	}

	@Override
	public void made(EditorPacks.Made made) {
		packs.refresh();
		if (newPack == null || newPack.getParent() == null) return;
		if (!made.ok()) {
			newPack.refuse(made.message());
			return;
		}
		newPack.close();
		if (firstPack && dirty) {
			EditorClient.pack = made.id();
			EditorClient.packGone = false;
			refreshTree();
			status.setText(Component.translatable(made.message()));
		} else switchPack(made.id(), Component.translatable(made.message()));
		if (EditorClient.pack.equals(made.id())) afterPack.run();
	}

	void packSettings(String pack) {
		EditorClient.packs.stream().filter(each -> each.id().equals(pack)).findFirst().ifPresentOrElse(listed -> {
			packSettings = new PackSettings(this, icons, listed);
			show(packSettings);
		}, () -> status.setText(Component.translatable("ucm.editor.zip.pack_gone")));
	}

	@Override
	public void changed(EditorPacks.Made changed) {
		packs.refresh();
		startPage.refresh();
		boolean asking = packSettings != null && packSettings.getParent() != null;
		if (asking && !changed.ok()) {
			packSettings.refuse(Component.translatable(changed.message()));
			return;
		}
		if (asking) packSettings.close();
		status.setText(Component.translatable(changed.message()));
	}

	@Override
	public void icon(String pack, long changed, byte[] png) {
		icons.got(pack, changed, png);
	}

	void deletePack(String pack) {
		EditorPacks.Pack listed = EditorClient.packs.stream().filter(each -> each.id().equals(pack)).findFirst().orElse(null);
		if (listed == null || zips.unsaved(pack)) {
			status.setText(Component.translatable(listed == null ? "ucm.editor.zip.pack_gone" : "ucm.editor.pack.delete.save_first"));
			return;
		}
		int files = listed.files();
		String asked = "ucm.editor.pack.delete.confirm" + (files == 0 ? ".empty" : files == 1 ? ".one" : "");
		confirm(Component.translatable(asked, PackPicker.name(pack, true), files), "ucm.editor.delete", () -> {
			status.setText(Component.translatable("ucm.editor.pack.deleting", PackPicker.name(pack, false)));
			PacketDistributor.sendToServer(new EditorDeletePackPayload(pack));
		});
	}

	@Override
	public void deleted(EditorPacks.Deleted deleted) {
		blockView.flush();
		refreshTree();
		if (deleted.ok() && id != null) {
			if (nodes.containsKey(id)) {
				if (!dirty) load(id);
			} else if (dirty) base = "null";
			else closeFile();
		}
		refreshButtons();
		super.deleted(deleted);
	}

	private void switchPack(String pack, Component message) {
		if (!EditorClient.DRAFTS.isEmpty()) {
			status.setText(Component.translatable("ucm.editor.pack.drafts"));
			return;
		}
		blockView.flush();
		boolean unsaved = dirty;
		leave(() -> {
			EditorClient.pack = pack;
			EditorClient.packGone = false;
			String top = "/" + PackPicker.namespace();
			seen.removeIf(path -> path.equals(top) || path.startsWith(top + "/"));
			if (id != null && !nodes.containsKey(id)) {
				loading = null;
				closeFile();
			} else if (unsaved) load(id);
			refreshTree();
			status.setText(message);
		});
	}

	@Override
	protected void opened(String pack, Component message) {
		if (EditorClient.DRAFTS.isEmpty()) switchPack(pack, message);
		if (!dirty && id != null) load(id);
		status.setText(message);
	}

	@Override
	protected void say(Component message) {
		status.setText(message);
	}

	@Override
	protected Stream<ResourceLocation> unsaved() {
		blockView.flush();
		return Stream.concat(dirty ? Stream.of(ResourceLocation.parse(id)) : Stream.empty(), EditorClient.DRAFTS.stream().map(Draft::file));
	}

	void newPack(Runnable then) {
		if (!EditorClient.DRAFTS.isEmpty()) {
			status.setText(Component.translatable("ucm.editor.pack.drafts"));
			return;
		}
		afterPack = then;
		firstPack = !EditorClient.isListed(EditorClient.packs);
		newPack = new NewPack();
		show(newPack);
	}

	void inPack(Runnable then) {
		if (!EditorClient.isListed(EditorClient.packs)) newPack(then);
		else then.run();
	}

	@Override
	protected Showing showing() {
		return new Showing(true, id == null ? "" : id, () -> String.join("\n", json.getValue()), dirty || loading != null, showingBlocks,
			Showing.entities(file), () -> Showing.copy(id, file), asked(), EditorClient.packs, EditorClient.DRAFTS, null);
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

	private void putAway() {
		if (kept != null && (kept.canUndo() || kept.canRedo())) EditorClient.SCRIPT_HISTORY.put(id, kept);
	}

	private void closeFile() {
		putAway();
		id = null;
		file = null;
		kept = null;
		json.schema = null;
		json.hidePopup();
		editable = false;
		errors = List.of();
		syntaxError = null;
		syntaxLine = -1;
		json.setValue(new String[0], false);
		json.getHistoryStack().clear();
		dirty = false;
		showWorkspace();
		refresh();
	}

	@Override
	public void init() {
		super.init();
		boolean narrow = width < 800;
		bar.layout(l -> l.flexWrap(narrow ? FlexWrap.WRAP : FlexWrap.NO_WRAP));
		head.layout(l -> l.flexBasisPercent(narrow ? 100 : 0));
	}

	@Override
	protected void restyled() {
		json.recolor();
		if (showingBlocks) blockView.rebuild();
		refreshTree();
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, EditorTheme.current().back);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		boolean ctrl = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) == GLFW.GLFW_MOD_CONTROL;
		if (key == GLFW.GLFW_KEY_S && ctrl && save.isActive() && !asking()) {
			if (modularUI.getFocusedElement() instanceof TextField field && field.getParent() instanceof IdSearch) field.blur();
			save();
			return true;
		}
		if (showingBlocks && !asking() && !(modularUI.getFocusedElement() instanceof TextField) && blockView.shortcut(key, modifiers)) return true;
		if (key == GLFW.GLFW_KEY_ESCAPE && modularUI.getFocusedElement() instanceof Menu<?, ?> menu) {
			menu.close();
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE && json.popupOpen()) {
			json.hidePopup();
			return true;
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	@Override
	protected void leave(Runnable then) {
		blockView.flush();
		if (dirty) confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", () -> {
			dirty = false;
			kept = null;
			then.run();
		});
		else then.run();
	}

	@Override
	protected void gone() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		icons.clear();
		blockView.flush();
		putAway();
		if (dirty) EditorClient.script = new EditorClient.Script(id, String.join("\n", json.getValue()), base);
	}

	@Override
	protected FittedScreen fresh() {
		return this;
	}

	@Override
	protected void again() {
		refreshTree();
	}

	public void load(String fileId) {
		loading = fileId;
		afterLoad = null;
		dirty = false;
		status.setText(Component.empty());
		PacketDistributor.sendToServer(new EditorLoadPayload(fileId));
	}

	private void show(String fileId, String text, boolean canEdit, List<LoadError> fileErrors) {
		putAway();
		id = fileId;
		sent = null;
		editable = canEdit;
		errors = fileErrors;
		selectedPath = null;
		checkIn = 0;
		json.schema = new Schema(ResourceLocation.parse(fileId), ClientIds::ids);
		json.hidePopup();
		json.setValue(text.split("\n", -1), false);
		json.getHistoryStack().clear();
		ScriptFile past = EditorClient.SCRIPT_HISTORY.remove(fileId);
		kept = null;
		decode(text);
		if (past != null && file != null && past.holds(file.encode())) file = kept = past;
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
			JsonElement read = ScriptFile.read(text);
			if (kept == null) kept = ScriptFile.decode(ResourceLocation.parse(id), read);
			else kept.retype(read);
			file = kept;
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
		errorList.setDisplay(id != null);
		if (id == null) {
			startPage = new StartPage(this);
			startPage.refresh();
			workspace.addChild(startPage);
			return;
		}
		if (!showingBlocks) {
			workspace.addChild(jsonPane);
			return;
		}
		blockView.mark(errors);
		blockView.show(file, json.schema, editable, selectedPath);
		palette.update(json.schema, String.join("\n", json.getValue()));
		workspace.addChild(blockView);
		if (file.kind() != ScriptFile.Kind.DATA && file.kind() != ScriptFile.Kind.AI) workspace.addChild(palette);
	}

	private void dropErrors() {
		errors = List.of();
		showErrors();
	}

	@Override
	public void blocksEdited(boolean moved) {
		edits++;
		dirty = true;
		checkIn = 1;
		String text = EditorFiles.pretty(file.encode());
		json.setValue(text.split("\n", -1), false);
		palette.update(json.schema, text);
		if (moved) dropErrors();
		blocks.setActive(file.hasBlocks());
		refreshTitle();
		if (showingBlocks && !file.hasBlocks()) showWorkspace();
	}

	@Override
	public Label status() {
		return status;
	}

	@Override
	public Palette palette() {
		return palette;
	}

	@Override
	public void readOnlyMenu(TreeBuilder.Menu menu, Block block) {
		if (block.id() != null && file.kind() != ScriptFile.Kind.ATTACK) menu.leaf("ucm.editor.block.override", () -> override(block));
		menu.leaf(Component.translatable("ucm.editor.copy_to_pack", PackPicker.name(EditorClient.pack, false)), this::copyToPack);
	}

	private void override(Block block) {
		ResourceLocation target = ResourceLocation.parse(id);
		JsonObject override = new JsonObject();
		override.addProperty("target", target + "#" + block.id());
		override.add("replace", block.encode().deepCopy());
		open(target.getNamespace() + ":overrides/" + target.getPath() + "/" + block.id(), EditorFiles.pretty(override));
	}

	private void save() {
		if (showingBlocks) blockView.flush();
		if (file != null) file.endTyping();
		savedAt = edits;
		String text = String.join("\n", json.getValue());
		if (text.length() > EditorFiles.MAX_JSON) {
			status.setText(Component.translatable("ucm.editor.too_large"));
			return;
		}
		boolean inPlace = nodes.containsKey(id) && nodes.get(id).getContent().editable();
		if (!inPlace && !EditorClient.isListed(EditorClient.packs)) {
			newPack(this::save);
			return;
		}
		sent = text;
		refreshButtons();
		PacketDistributor.sendToServer(new EditorSavePayload(EditorClient.pack, id, text, base));
	}

	private boolean waiting() {
		boolean waiting = sent != null || renaming != null;
		if (waiting) status.setText(Component.translatable("ucm.editor.file.wait"));
		return waiting;
	}

	void rename(String from) {
		blockView.flush();
		if (waiting() || !nodes.containsKey(from)) return;
		if (dirty && from.equals(id)) {
			status.setText(Component.translatable("ucm.editor.rename.save_first"));
			return;
		}
		String path = ResourceLocation.parse(from).getPath();
		String folder = path.substring(0, path.indexOf('/') + 1), old = path.substring(folder.length());
		String start = ResourceLocation.parse(from).getNamespace() + ":" + folder;
		prompt("ucm.editor.rename", old, "[a-z0-9_./-]{0," + (EditorFiles.MAX_ID - start.length()) + "}", name -> {
			if (name.equals(old)) return;
			renaming = new EditorRenamePayload(from, start + name);
			refreshButtons();
			PacketDistributor.sendToServer(renaming);
		});
	}

	private void newFile() {
		blockView.flush();
		inPack(() -> show(newKinds()));
	}

	void newFile(String folder) {
		blockView.flush();
		inPack(() -> newKinds().pick(folder));
	}

	private NewKinds newKinds() {
		return new NewKinds(this, fileId -> leave(() -> create(fileId)));
	}

	private void withOpen(String fileId, Runnable then) {
		if (fileId.equals(id)) then.run();
		else leave(() -> {
			load(fileId);
			afterLoad = then;
		});
	}

	void delete(String fileId) {
		if (waiting() || !nodes.containsKey(fileId)) return;
		EditorDeletePayload delete = new EditorDeletePayload(nodes.get(fileId).getContent().pack(), fileId);
		confirm(Component.translatable("ucm.editor.delete.confirm", fileId, PackPicker.name(delete.pack(), false)), "ucm.editor.delete", () -> PacketDistributor.sendToServer(delete));
	}

	void duplicate(String fileId) {
		String copy = fileId + "_copy";
		for (int i = 2; nodes.containsKey(copy); i++) copy = fileId + "_copy_" + i;
		if (copy.length() > EditorFiles.MAX_ID) {
			status.setText(Component.translatable("ucm.editor.file.duplicate.long"));
			return;
		}
		String free = copy;
		withOpen(fileId, () -> {
			blockView.flush();
			String text = String.join("\n", json.getValue());
			leave(() -> {
				open(free, text);
				save();
			});
		});
	}

	void copyToPack(String fileId) {
		withOpen(fileId, this::copyToPack);
	}

	private void copyToPack() {
		open(id, String.join("\n", json.getValue()), base);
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

	@Override
	public void prompt(String title, String value, String regex, Consumer<String> onDone) {
		show(asksText(title, value, regex, onDone));
	}

	@Override
	public void ask(Dialog dialog) {
		show(dialog);
	}

	static Dialog asksText(String title, String value, String regex, Consumer<String> onDone) {
		return asksText(new TextField(), title, value, regex, onDone);
	}

	static Dialog asksText(TextField field, String title, String value, String regex, Consumer<String> onDone) {
		field.setTextRegexValidator(regex);
		field.setText(value, false);
		Dialog ask = new Dialog();
		ask.setTitle(title);
		ask.overlay.layout(l -> l.width(200));
		ask.addContent(field.setId("prompt").layout(l -> l.widthPercent(100)));
		ask.addButton(new Button().setText("ucm.editor.done").setOnClick(e -> {
			ask.close();
			Minecraft.getInstance().execute(() -> onDone.accept(field.getValue()));
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		return ask;
	}

	static UIElement field(String label, UIElement input) {
		input.layout(l -> l.flex(1));
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(new Label().setText(label).layout(l -> l.width(56)), input);
	}

	private void confirm(Component message, String action, Runnable onConfirm) {
		show(asks(message, action, onConfirm));
	}

	static Dialog asks(Component message, String action, Runnable onConfirm) {
		Dialog ask = new Dialog();
		ask.titleBar.setDisplay(false);
		ask.overlay.layout(l -> l.width(220));
		ask.addContent(new Label().textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).setText(message).layout(l -> l.widthPercent(100)));
		ask.addButton(new Button().setText(action).setOnClick(e -> {
			ask.close();
			onConfirm.run();
		}));
		ask.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> ask.close()));
		return ask;
	}

	@Override
	protected void show(Dialog shown) {
		dialog = shown;
		shown.show(root);
		shown.style(s -> s.background(Themes.DIM));
	}

	private void refreshTree() {
		ClientIds.clear();
		IdSearch.clear();
		TreeNode<String, EditorFiles.File> top = new TreeNode<>("");
		nodes.clear();
		String first = PackPicker.namespace() + ":";
		for (EditorFiles.File entry : EditorClient.files.stream().sorted(Comparator.comparing((EditorFiles.File file) -> !file.id().startsWith(first))).toList()) {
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
		packs.refresh();
		if (id == null) startPage.refresh();
	}

	private static String path(TreeNode<String, EditorFiles.File> node) {
		return node.parent == null ? node.getKey() : path(node.parent) + "/" + node.getKey();
	}

	private void selectCurrent() {
		tree.setSelected(id != null && nodes.containsKey(id) ? Set.of(nodes.get(id)) : Set.of(), false);
	}

	private static Component colored(TreeNode<String, EditorFiles.File> node) {
		int colon = node.getKey().indexOf(':');
		if (node.getContent() != null || colon < 0) return label(node);
		return label(node).copy().withColor(EditorTheme.current().kinds.of(node.getKey().substring(colon + 1)));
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
		refreshButtons();
		blocks.setActive(file != null && file.hasBlocks());
		selectCurrent();
		showErrors();
	}

	private void refreshButtons() {
		boolean free = id != null && sent == null && renaming == null;
		save.setActive(free && editable && EditorFiles.isScript(ResourceLocation.parse(id)));
		rename.setActive(save.isActive() && nodes.containsKey(id));
		delete.setActive(free && nodes.containsKey(id) && nodes.get(id).getContent().editable());
	}

	private void showErrors() {
		markErrors();
		blockView.mark(errors);
		errorList.clearAllScrollViewChildren();
		if (errors.isEmpty()) errorList.addScrollViewChild(new Label().setText("ucm.editor.errors.none"));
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
