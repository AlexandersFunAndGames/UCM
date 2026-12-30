package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.DamageFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.Starters;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorAddPayload;
import com.alexander.ucm.neoforge.EditorCheckPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePayload;
import com.alexander.ucm.neoforge.EditorLoadPayload;
import com.alexander.ucm.neoforge.EditorRenamePayload;
import com.alexander.ucm.neoforge.EditorSavePayload;
import com.alexander.ucm.neoforge.client.editor.anim.AnimationScreen;
import com.alexander.ucm.neoforge.client.editor.anim.Popup;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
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
import com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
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
	final Assets assets = new Assets(this);
	private final PackPicker packs = new PackPicker(icons, pack -> switchPack(pack, Component.empty()));
	private final UIElement head = new UIElement();
	private final Button save = new Button();
	private final Button rename = new Button();
	private final Button delete = new Button();
	private final Button blocks = new Button();
	private final Button window = Themes.windowButton(
		DynamicTexture.of(() -> EditorWindow.hosts(this) ? Themes.PUT_BACK : Themes.POP_OUT), this::flipWindow);
	private final FileTree tree = new FileTree(this);
	private final UIElement bar = new UIElement();
	private final UIElement workspace = new UIElement();
	private final BlockView blockView = new BlockView(this);
	private final Palette palette = new Palette(blockView, ScriptFile.Kind.OTHER);
	private final JsonArea json = new JsonArea() {
		@Override
		public boolean isEditable() {
			return editable && super.isEditable();
		}

		@Override
		protected void onExecuteCommand(UIEvent event) {
			boolean redo = CommandEvents.REDO.equals(event.command);
			// the text area has no history, use the file's own undo
			if (file != null && isEditable() && getHistoryStack().getCurrent() == null && (redo || CommandEvents.UNDO.equals(event.command))) {
				if (redo && file.canRedo()) file.redo();
				else if (!redo && file.canUndo()) file.undo();
				else return;
				blockView.forgetLayers();
				blocksEdited(true);
			} else super.onExecuteCommand(event);
		}
	};
	private StartPage startPage = new StartPage(this);
	private final Label info = new Label();
	private final UIElement jsonPane = new UIElement();
	private final ErrorSection errorSection = new ErrorSection(this);
	private final UIElement treeColumn = new UIElement();
	private static float treeShare = 0.3F;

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
	private ScriptFile undoFile;
	boolean editable;
	private boolean dirty;
	@Nullable
	private SideText side;
	private boolean discarded;
	// expected text on disk, "null" for a new file, empty to overwrite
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
	// the server hasn't answered for the last edit
	private boolean unchecked;
	private List<LoadError> errors = List.of();
	// from running the saved file, the live check doesn't know these
	private final List<LoadError> failures = new ArrayList<>();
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
		title.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flexGrow(1).flexShrink(1));
		Label pack = new Label();
		pack.textStyle(s -> s.adaptiveWidth(true)).setText("ucm.editor.pack");
		Button manage = new Button();
		manage.setText("ucm.editor.pack.manage").setOnClick(e -> PackMenu.open(this, manage)).setId("manage");
		head.layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(6).flexGrow(1).flexShrink(1))
			.addChildren(pack, packs, manage, title);
		bar.layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4)).addChildren(
			head,
			new Button().setText("ucm.editor.new").setOnClick(e -> newFile()).setId("new_file"),
			save,
			rename,
			delete,
			blocks,
			new Button().setText("ucm.editor.animations").setOnClick(e -> leave(AnimationScreen::open)).setId("animations"),
			tutorial,
			window,
			new Button().setText("ucm.editor.close").setOnClick(e -> {
				if (id == null) onClose();
				else leave(() -> {
					loading = null;
					status.setText(Component.empty());
					closeFile();
				});
			}).setId("close"));

		ScrollerView files = new ScrollerView().addScrollViewChild(tree);
		files.layout(l -> l.widthPercent(100).flex(1));
		treeColumn.layout(l -> l.minWidth(120).widthPercent(treeShare * 100).heightPercent(100).gapAll(2)).addChildren(files, errorSection);
		Divider divider = new Divider(true, by -> {
			float whole = treeColumn.getParent().getSizeWidth();
			treeShare = Mth.clamp(treeColumn.getSizeWidth() + by, 120, widestTree()) / whole;
			treeColumn.layout(l -> l.widthPercent(treeShare * 100));
		});

		json.setLinesResponder(this::edited);
		json.moved = this::refreshInfo;
		json.layout(l -> l.flex(1).widthPercent(100));
		// this font draws a tab as a gap instead of a missing glyph box
		json.textAreaStyle(s -> s.font(Constants.id("json")));
		info.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100).height(10));
		jsonPane.layout(l -> l.flex(1).gapAll(2)).addChildren(json, info);
		workspace.layout(l -> l.flex(1).flexDirection(FlexDirection.ROW).gapAll(4));
		UIElement middle = new UIElement().layout(l -> l.flex(1).flexDirection(FlexDirection.ROW)).addChildren(treeColumn, divider, workspace);

		status.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.widthPercent(100));
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100)).addChildren(bar, middle, status);

		status.setText(Component.empty());
		refreshTree();
		refresh();
		showWorkspace();
		if (EditorClient.script != null) {
			open(EditorClient.script.id(), EditorClient.script.text(), EditorClient.script.base());
			EditorClient.script = null;
		}
	}

	// keeps EditorScreen out of EditorClient bytecode, or it loads without ldlib2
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
		failures.addAll(source.failures());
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
		status.setText(FileLabels.result(result, tree, renaming));
		boolean added = assets.added(result);
		if (side != null && result.ok() && result.id().equals(side.answer())) side = null;
		if (result.id().equals(loading)) {
			loading = null;
			// thrown away edits can't stay up looking saved
			if (discarded && !dirty) closeFile();
		}
		if (renaming != null && result.id().equals(renaming.to())) {
			if (FileLabels.isRenamed(result.message()) && renaming.from().equals(id)) renamed(result);
			renaming = null;
		} else if (result.id().equals(id)) {
			if (result.ok() && sent != null) {
				base = sent;
				// only now, the server is busy while it saves the file
				if (unsent()) side.send().run();
			}
			if (result.message().equals(EditorFiles.CHANGED)) base = "";
			// the file is gone from disk, let the next save create it
			if (result.message().equals("ucm.editor.not_found")) base = "null";
			sent = null;
			changed(result);
		}
		if (added && !dirty) showAsset(result.id());
		refresh();
		assets.reloading(result);
	}

	@Override
	public void failed(LoadError failure) {
		if (!failure.file().toString().equals(id)) return;
		// the server reports it again after a reload, and a moved block has lost its path here
		if (failures.stream().anyMatch(old -> old.message().equals(failure.message()) && (old.path().isEmpty() || old.path().equals(failure.path())))) return;
		failures.add(failure);
		showErrors();
	}

	void reloaded() {
		if (Assets.is(id)) showWorkspace();
		else if (showingBlocks) {
			blockView.flush();
			blockView.rebuild();
		}
		assets.reloaded();
	}

	private void renamed(EditorFiles.Result result) {
		// commit text typed while the rename was in flight
		blockView.flush();
		if (Assets.is(result.id())) {
			showAsset(result.id());
			return;
		}
		id = result.id();
		json.schema = new Schema(ResourceLocation.parse(id), ClientIds.SOURCE);
		errors = result.errors();
		failures.clear();
		undoFile = null;
		decode(String.join("\n", json.getValue()));
		showWorkspace();
	}

	@Override
	public void checked(int edit, String fileId, List<LoadError> found) {
		if (edit != edits || !fileId.equals(id)) return;
		unchecked = false;
		showErrors(found);
	}

	ResourceLocation id() {
		return ResourceLocation.parse(id);
	}

	boolean checking() {
		return unchecked;
	}

	void showErrors(List<LoadError> found) {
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

	@Override
	public void deleted(EditorPacks.Deleted deleted) {
		blockView.flush();
		refreshTree();
		if (deleted.ok() && id != null) {
			if (tree.has(id)) {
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
		boolean unsaved = dirty || unsent();
		leave(() -> {
			EditorClient.pack = pack;
			EditorClient.packGone = false;
			tree.unfold();
			if (id != null && !tree.has(id)) {
				loading = null;
				closeFile();
			} else if (unsaved || id != null && EditorFiles.addsUp(ResourceLocation.parse(id))) load(id);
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
		if (text.length() <= EditorFiles.MAX_JSON) PacketDistributor.sendToServer(new EditorCheckPayload(edits, EditorClient.pack, id, text));
	}

	private void changed(EditorFiles.Result result) {
		if (Assets.is(id)) {
			showAsset(id);
			return;
		}
		// refused saves have no errors and newer edits shift paths
		boolean current = result.ok() && edits == savedAt;
		if (current) errors = result.errors();
		else checkIn = 1;
		unchecked = !current;
		if (result.ok()) {
			failures.clear();
			boolean couldEdit = editable;
			EditorFiles.File saved = tree.file(id);
			if (saved == null) closeFile();
			else {
				editable = saved.editable();
				dirty = edits != savedAt;
				boolean other = switch (result.message()) {
					case "ucm.editor.shadowed" -> !dirty;
					case "ucm.editor.deleted", "ucm.editor.damage_type.deleted", "ucm.editor.tables.added" -> true;
					default -> false;
				};
				if (other) {
					load(id);
					status.setText(Component.translatable(result.message()));
				} else if (couldEdit != editable) showWorkspace();
			}
		}
	}

	private void putAway() {
		if (undoFile != null && (undoFile.canUndo() || undoFile.canRedo())) EditorClient.SCRIPT_HISTORY.put(id, undoFile);
	}

	private void showAsset(String fileId) {
		closeFile();
		if (!tree.has(fileId)) return;
		id = fileId;
		editable = tree.file(fileId).editable();
		showWorkspace();
		refresh();
	}

	private void closeFile() {
		putAway();
		id = null;
		sent = null;
		file = null;
		undoFile = null;
		json.schema = null;
		json.hidePopup();
		discarded = false;
		editable = false;
		errors = List.of();
		failures.clear();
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
		window.style(s -> s.tooltips(Component.translatable(EditorWindow.hosts(this) ? "ucm.editor.window.back" : "ucm.editor.window.out")));
		boolean narrow = width < 800;
		bar.layout(l -> l.flexWrap(narrow ? FlexWrap.WRAP : FlexWrap.NO_WRAP));
		head.layout(l -> l.flexBasisPercent(narrow ? 100 : 0));
		treeColumn.layout(l -> l.maxWidth(widestTree()));
	}

	private float widestTree() {
		return Mth.clamp(width - 300, 120, width * 0.6F);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (blockView.heard(InputConstants.Type.MOUSE.getOrCreate(button))) return true;
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (blockView.heard(key == GLFW.GLFW_KEY_ESCAPE ? null : InputConstants.getKey(key, scanCode))) return true;
		// AltGr reports ctrl and alt, it types letters
		boolean ctrl = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) == GLFW.GLFW_MOD_CONTROL;
		if (key == GLFW.GLFW_KEY_S && ctrl && save.isActive() && !asking()) {
			// an IdSearch only commits typed text on blur
			if (modularUI.getFocusedElement() instanceof TextField field && field.getParent() instanceof IdSearch) field.blur();
			save();
			return true;
		}
		if (showingBlocks && !asking() && blockView.clipboard.pasteInto(key, modifiers)) return true;
		if (showingBlocks && !asking() && !(modularUI.getFocusedElement() instanceof TextField) && blockView.shortcut(key, modifiers)) return true;
		// the screen gets Esc before the UI does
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
		if (dirty || unsent()) confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", () -> {
			dirty = false;
			side = null;
			discarded = true;
			undoFile = null;
			then.run();
		});
		else then.run();
	}

	@Override
	protected void gone() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		icons.clear();
		Popup.close();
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

	void picked(String fileId) {
		if (fileId.equals(id)) return;
		blockView.flush();
		if (!dirty && !unsent()) {
			load(fileId);
			return;
		}
		tree.reveal(id);
		confirm(Component.translatable("ucm.editor.discard", id), "ucm.editor.discard.confirm", () -> {
			side = null;
			discarded = true;
			undoFile = null;
			load(fileId);
		});
	}

	public void load(String fileId) {
		loading = fileId;
		afterLoad = null;
		dirty = false;
		status.setText(Component.empty());
		if (Assets.is(fileId)) {
			loading = null;
			showAsset(fileId);
		} else PacketDistributor.sendToServer(new EditorLoadPayload(EditorClient.pack, fileId));
	}

	private void show(String fileId, String text, boolean canEdit, List<LoadError> fileErrors) {
		putAway();
		id = fileId;
		sent = null;
		discarded = false;
		editable = canEdit;
		errors = fileErrors;
		failures.clear();
		selectedPath = null;
		checkIn = 0;
		unchecked = false;
		json.schema = new Schema(ResourceLocation.parse(fileId), ClientIds.SOURCE);
		json.hidePopup();
		json.setValue(text.split("\n", -1), false);
		json.getHistoryStack().clear();
		ScriptFile past = EditorClient.SCRIPT_HISTORY.remove(fileId);
		undoFile = null;
		decode(text);
		if (past != null && file != null && past.holds(file.encode())) file = undoFile = past;
		showWorkspace();
	}

	private void edited(String[] lines) {
		edits++;
		dirty = true;
		checkIn = 10;
		unchecked = true;
		decode(String.join("\n", lines));
		if (file == null) {
			errors = List.of();
			showErrors();
		}
		blocks.setActive(file != null && file.hasBlocks());
		refreshTitle();
	}

	private void decode(String text) {
		syntaxError = null;
		syntaxLine = -1;
		try {
			JsonElement read = ScriptFile.read(text);
			if (undoFile == null) undoFile = ScriptFile.decode(ResourceLocation.parse(id), read);
			else undoFile.retype(read);
			file = undoFile;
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
		List<String> paths = marked().stream().map(LoadError::path).filter(path -> !path.isEmpty()).toList();
		List<Integer> lines = Cursor.lines(String.join("\n", json.getValue()), paths);
		json.mark(lines.stream().map(line -> line - 1).collect(Collectors.toSet()), syntaxLine);
	}

	private void showWorkspace() {
		// BlockList hangs off the root, clearing the workspace won't remove it
		Popup.close();
		blockView.listening = null;
		showingBlocks = blockMode && file != null && file.hasBlocks();
		blocks.setText(showingBlocks ? "ucm.editor.json" : "ucm.editor.blocks");
		workspace.clearAllChildren();
		errorSection.setDisplay(id != null && !Assets.is(id));
		if (id == null) {
			// reused StartPage buttons would keep their hover highlight
			startPage = new StartPage(this);
			startPage.refresh();
			workspace.addChild(startPage);
			return;
		}
		if (!showingBlocks) {
			workspace.addChild(Assets.is(id) ? new AssetPage(this, ResourceLocation.parse(id)) : jsonPane);
			return;
		}
		blockView.show(file, json.schema, editable, selectedPath);
		blockView.mark(marked());
		palette.update(json.schema, String.join("\n", json.getValue()));
		workspace.addChild(blockView);
		var noBlocks = Set.of(ScriptFile.Kind.DATA, ScriptFile.Kind.TABLE, ScriptFile.Kind.TYPE, ScriptFile.Kind.AI, ScriptFile.Kind.KEY, ScriptFile.Kind.TAG,
			ScriptFile.Kind.DAMAGE_TYPE, ScriptFile.Kind.LANG, ScriptFile.Kind.PARTICLE, ScriptFile.Kind.EFFECT);
		if (editable && !noBlocks.contains(file.kind())) workspace.addChild(palette);
	}

	private void dropErrors() {
		errors = List.of();
		// a moved block would leave the failure pointing at its neighbor
		failures.replaceAll(failure -> new LoadError(failure.file(), "", failure.message()));
		markErrors();
		if (showingBlocks) blockView.mark(marked());
	}

	@Override
	public void blocksEdited(boolean moved) {
		edits++;
		dirty = true;
		checkIn = 1;
		unchecked = true;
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
	public void readOnlyMenu(TreeBuilder.Menu menu) {
		menu.leaf(Component.translatable("ucm.editor.copy_to_pack", PackPicker.name(EditorClient.pack, false)), this::copyToPack);
	}

	@Override
	public void addEntries() {
		if (!waiting()) inPack(() -> PacketDistributor.sendToServer(new EditorAddPayload(EditorClient.pack, id)));
	}

	@Override
	public void openOverride(String fileId, String text) {
		if (!tree.has(fileId)) {
			open(fileId, text);
			return;
		}
		load(fileId);
		if (!tree.file(fileId).editable()) status.setText(Component.translatable("ucm.editor.new.exists", fileId));
	}

	// null once the text matches the saved one again
	void side(@Nullable SideText typed) {
		side = typed;
		refreshButtons();
	}

	@Nullable
	String typed(String fileId) {
		return side != null && side.file().equals(fileId) ? side.text() : null;
	}

	private boolean unsent() {
		return typed(id) != null;
	}

	private void save() {
		if (Assets.is(id)) {
			side.send().run();
			return;
		}
		if (showingBlocks) blockView.flush();
		if (file != null) file.endTyping();
		savedAt = edits;
		String text = String.join("\n", json.getValue());
		if (text.length() > EditorFiles.MAX_JSON) {
			status.setText(Component.translatable("ucm.editor.too_large"));
			return;
		}
		boolean inPlace = tree.has(id) && tree.file(id).editable();
		if (!inPlace && !EditorClient.isListed(EditorClient.packs)) {
			newPack(this::save);
			return;
		}
		sent = text;
		refreshButtons();
		PacketDistributor.sendToServer(new EditorSavePayload(EditorClient.pack, id, text, base));
	}

	boolean waiting() {
		boolean waiting = sent != null || renaming != null;
		if (waiting) status.setText(Component.translatable("ucm.editor.file.wait"));
		return waiting;
	}

	void rename(String from) {
		blockView.flush();
		if (waiting() || !tree.has(from)) return;
		if (from.equals(id) && (dirty || unsent())) {
			status.setText(Component.translatable("ucm.editor.rename.save_first"));
			return;
		}
		String path = ResourceLocation.parse(from).getPath();
		String folder = path.substring(0, path.indexOf('/', TagFiles.isTag(path) ? "tags/".length() : 0) + 1);
		String type = Assets.is(from) ? path.substring(path.lastIndexOf('.')) : "";
		String old = path.substring(folder.length(), path.length() - type.length());
		String start = ResourceLocation.parse(from).getNamespace() + ":" + folder;
		// the regex cap keeps the id inside the packet limit
		prompt("ucm.editor.rename", old, "[a-z0-9_./-]{0," + (EditorFiles.MAX_ID - start.length() - type.length()) + "}", name -> {
			if (name.equals(old)) return;
			renaming = new EditorRenamePayload(from, start + name + type);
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
		if (waiting() || !tree.has(fileId)) return;
		EditorDeletePayload delete = new EditorDeletePayload(tree.file(fileId).pack(), fileId);
		Component message = Component.translatable("ucm.editor.delete.confirm", fileId, PackPicker.name(delete.pack(), false));
		confirm(message, "ucm.editor.delete", () -> PacketDistributor.sendToServer(delete));
	}

	void duplicate(String fileId) {
		boolean asset = Assets.is(fileId);
		int end = asset ? fileId.lastIndexOf('.') : fileId.length();
		String name = fileId.substring(0, end) + "_copy";
		String extension = fileId.substring(end);
		String copy = name + extension;
		for (int i = 2; tree.has(copy); i++) copy = name + "_" + i + extension;
		if (copy.length() > EditorFiles.MAX_ID) {
			status.setText(Component.translatable("ucm.editor.file.duplicate.long"));
			return;
		}
		String free = copy;
		if (asset) {
			assets.copy(fileId, free);
			return;
		}
		withOpen(fileId, () -> {
			blockView.flush();
			String typed = String.join("\n", json.getValue());
			String text = file != null && file.kind() == ScriptFile.Kind.TABLE ? TableForm.whole(fileId, typed) : typed;
			String copied = DamageFiles.isDamageType(free.substring(free.indexOf(':') + 1))
				? Starters.copiedDamageType(text, ResourceLocation.parse(free)) : text;
			leave(() -> {
				open(free, copied);
				save();
			});
		});
	}

	void copyToPack(String fileId) {
		if (Assets.is(fileId)) assets.copy(fileId, fileId);
		else withOpen(fileId, this::copyToPack);
	}

	private void copyToPack() {
		open(id, String.join("\n", json.getValue()), base);
	}

	private void create(String fileId) {
		if (tree.has(fileId)) {
			load(fileId);
			status.setText(Component.translatable("ucm.editor.new.exists", fileId));
			return;
		}
		String folder = fileId.substring(fileId.indexOf(':') + 1, fileId.indexOf('/'));
		open(fileId, folder.equals("damage_type") ? Starters.damageType(ResourceLocation.parse(fileId)) : Starters.of(folder));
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
		unchecked = true;
		refresh();
	}

	@Override
	public void prompt(String title, String value, String regex, Consumer<String> onDone) {
		show(Asks.text(title, value, regex, onDone));
	}

	@Override
	public void ask(Dialog dialog) {
		show(dialog);
	}

	static UIElement field(String label, UIElement input) {
		input.layout(l -> l.flex(1));
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(new Label().setText(label).layout(l -> l.width(56)), input);
	}

	private void confirm(Component message, String action, Runnable onConfirm) {
		show(Asks.confirm(message, action, onConfirm));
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
		tree.refresh();
		tree.reveal(id);
		packs.refresh();
		if (id == null) startPage.refresh();
	}

	private void refresh() {
		refreshTitle();
		refreshButtons();
		blocks.setActive(file != null && file.hasBlocks());
		tree.reveal(id);
		showErrors();
	}

	private void refreshButtons() {
		boolean free = id != null && sent == null && renaming == null;
		boolean script = free && editable && EditorFiles.isScript(ResourceLocation.parse(id));
		save.setActive(Assets.is(id) ? free && unsent() : script);
		rename.setActive(script && tree.has(id));
		delete.setActive(free && tree.has(id) && tree.file(id).editable());
	}

	private void showErrors() {
		markErrors();
		if (showingBlocks) blockView.mark(marked());
		errorSection.show(syntaxError == null ? errors : List.of(new LoadError(ResourceLocation.parse(id), "", syntaxError.getString())), failures);
	}

	private List<LoadError> marked() {
		return Stream.concat(errors.stream(), failures.stream()).toList();
	}

	Component describe(LoadError error) {
		if (error.path().isEmpty()) return Component.literal(error.message());
		Component place = showingBlocks ? blockView.where(error.path()) : Component.literal(error.path());
		return Component.translatable("ucm.editor.error", place, error.message());
	}

	void goTo(LoadError error) {
		selectedPath = error.path();
		if (showingBlocks) blockView.reveal(error.path());
		else if (syntaxError != null) json.reveal(Math.max(syntaxLine, 0));
		else json.reveal(Cursor.line(String.join("\n", json.getValue()), error.path()) - 1);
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
