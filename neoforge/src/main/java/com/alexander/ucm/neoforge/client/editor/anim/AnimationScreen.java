package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.neoforge.EditorAskUsersPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorDeletePayload;
import com.alexander.ucm.neoforge.EditorSectionPayload;
import com.alexander.ucm.neoforge.EditorUsersPayload;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.editor.Asks;
import com.alexander.ucm.neoforge.client.editor.BlockWindow;
import com.alexander.ucm.neoforge.client.editor.Divider;
import com.alexander.ucm.neoforge.client.editor.EditorWindow;
import com.alexander.ucm.neoforge.client.editor.FileOps;
import com.alexander.ucm.neoforge.client.editor.FittedScreen;
import com.alexander.ucm.neoforge.client.editor.Motion;
import com.alexander.ucm.neoforge.client.editor.PackPicker;
import com.alexander.ucm.neoforge.client.editor.Showing;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import com.google.common.collect.Iterables;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class AnimationScreen extends FittedScreen {
	static final Animation NOTHING = new Animation(ResourceLocation.withDefaultNamespace("empty"), 1, Animation.Loop.ONCE, false, Map.of(), null, false, false, null, Map.of());

	private static final Map<EntityType<?>, Entry> LAST = new HashMap<>();
	private static float sideWidth = 150, timelineHeight;
	private static final int WIDE_TIMELINE = 440;

	private final UIElement root;
	final Drafts drafts = new Drafts();
	final Hinges hinges = new Hinges(this);
	final PlayAlong along = new PlayAlong(this);
	final ComboPreview combo = new ComboPreview(this);
	private final Picker picker = new Picker(this, drafts);
	private final Label status = new Label();
	private final Button save = new Button(), undo = new Button(), redo = new Button(), window = new Button();
	private final ScrollerView scroller = new ScrollerView();
	private final UIElement top = row(), bottom = new UIElement(), left = new UIElement();
	final PreviewPlayer player = new PreviewPlayer(Minecraft.getInstance().player, drafts);
	final Who who = new Who(this, player);
	private final Stage stage = new Stage(this, player, status);
	final ThirdPersonView thirdPerson = stage.thirdPerson;
	final Press press = new Press(this, stage);
	private final CopyPanel copyPanel;
	final Inspector inspector;
	final Timeline timeline;

	private final Saving saving = drafts.saving;
	@Nullable
	private Entry entry;
	@Nullable
	private Clip clip;
	@Nullable
	private Component message;
	private List<Band> bands = List.of();
	final BoneKeys boneKeys = new BoneKeys(this);
	final OpenRows rows = new OpenRows(this);
	final RowPreview rowPreview = new RowPreview(this);
	final RowPanel rowPanel = new RowPanel(this, thirdPerson.dummy);
	private final Shortcuts shortcuts = new Shortcuts(this, picker);
	private String bone = "right_arm";
	private Kind kind = Kind.ROTATION;
	private Divider above;
	@Nullable
	private Menu<?, ?> windowMenu;
	final Playback playback = new Playback(this);
	private final History history = new History(this);
	private boolean discarded;
	@Nullable
	private Clip deleting;

	private AnimationScreen(UIElement root) {
		super(root, Component.translatable("ucm.animator.title"));
		this.root = root;
		EditorClient.listener = this;
		copyPanel = new CopyPanel(this, drafts);
		inspector = new Inspector(this, thirdPerson.aim);
		timeline = new Timeline(this);

		picker.layout(l -> l.flexGrow(1).flexShrink(1).flexBasis(108));
		undo.setText("ucm.animator.undo").setOnClick(e -> undo()).style(s -> s.tooltips(Component.literal("Ctrl+Z")));
		redo.setText("ucm.animator.redo").setOnClick(e -> redo()).style(s -> s.tooltips(Component.literal("Ctrl+Y")));
		save.setText("ucm.editor.save").setOnClick(e -> save()).setId("save");
		window.setText("ucm.animator.window.menu").setOnClick(e -> windowMenu());
		UIElement close = new Button().setText("ucm.editor.close").setOnClick(e -> leave(AnimationScreen::openFiles)).setId("close");
		top.addChildren(who.setId("who"), picker.setId("picker"), undo, redo, save, tutorial, window.setId("window"), close);

		timeline.layout(l -> l.widthPercent(100));
		above = new Divider(false, by -> timelineHeight(Math.max(timeline.getSizeHeight() - by, 42)));
		bottom.layout(l -> l.widthPercent(100)).addChildren(above, playback.row, timeline);
		left.layout(l -> l.flex(1).heightPercent(100)).addChildren(stage.setId("stage"), bottom);

		scroller.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		scroller.addScrollViewChild(copyPanel).addScrollViewChild(inspector).addScrollViewChild(rowPanel).layout(l -> l.widthPercent(100).flex(1));
		UIElement side = new UIElement().layout(l -> l.width(sideWidth).minWidth(120).maxWidthPercent(60).heightPercent(100)).addChildren(scroller);
		Divider divider = new Divider(true, by -> {
			sideWidth = Mth.clamp(side.getSizeWidth() - by, 120, getModularUI().getWidth() * 0.6F);
			side.layout(l -> l.width(sideWidth));
		});
		UIElement middle = new UIElement().layout(l -> l.widthPercent(100).flex(1).flexDirection(FlexDirection.ROW)).addChildren(left, divider, side);
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100).gapAll(3)).addChildren(top, middle);

		reopen();
	}

	private void windowMenu() {
		Component editor = Component.translatable("ucm.animator.window.editor"), preview = Component.translatable("ucm.animator.window.preview");
		Component keys = Component.translatable("ucm.animator.shortcuts");
		TreeBuilder.Menu items = TreeBuilder.Menu.start()
			.leaf(EditorWindow.hosts(this) ? Themes.CHECK : IGuiTexture.EMPTY, editor, this::flipWindow)
			.leaf(stage.isAway() ? Themes.CHECK : IGuiTexture.EMPTY, preview, stage::flipWindow)
			.crossLine()
			.leaf(IGuiTexture.EMPTY, keys, () -> show(Dialogs.shortcuts(height)));
		Menu<Tuple<IGuiTexture, Component>, Runnable> menu = new Menu<>(items.build(), TreeBuilder.Menu::uiProvider);
		Vector2f below = new Vector2f(window.getPositionX(), window.getPositionY() + window.getSizeHeight());
		Vector2f at = root.worldToLocalLayoutOffset(window.localToWorld(below));
		int widest = Stream.of(editor, preview, keys).mapToInt(Minecraft.getInstance().font::width).max().getAsInt();
		menu.setHoverTextureProvider(Themes::menuHover).setCloseOnClick(false).layout(l -> l.left(at.x).top(at.y).width(widest + 30));
		root.addChild(menu);
		windowMenu = menu;
		// Menu picks on mouse down, the release would land in the other window
		menu.getNodeUIs().forEach((node, item) -> {
			if (node.getKey().getB() == keys) item.setId("shortcuts");
			item.addEventListener(UIEvents.CLICK, e -> {
				if (e.button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return;
				menu.close();
				node.getContent().run();
			});
		});
	}

	@Override
	public void init() {
		super.init();
		arrange();
		timeline.rebuild();
	}

	private void timelineHeight(float picked) {
		timelineHeight = picked;
		timeline.layout(l -> l.height(picked == 0 ? Math.min(height * 0.45F, 167) : Math.min(picked, height * 0.7F)));
	}

	public AnimationScreen() {
		this(new UIElement());
	}

	// keeps the screen class out of EditorClient's bytecode
	public static void leftWorld() {
		Hinges.leftWorld();
	}

	public static void open() {
		open(AnimationScreen.class, AnimationScreen::new);
	}

	static UIElement row() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4));
	}

	static <T extends TextElement> T roll(T text) {
		text.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
		text.layout(l -> l.flexShrink(1).minWidth(0));
		return text;
	}

	static void roll(Button button) {
		button.layout(l -> l.minWidth(0));
		button.text.layout(l -> l.flex(1));
		roll(button.text);
	}

	static void wrap(Toggle toggle) {
		toggle.layout(l -> l.heightAuto().minHeight(14));
		// the box is sized off the row height otherwise
		toggle.toggleButton.layout(l -> l.height(12));
		toggle.toggleLabel.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.WRAP).adaptiveHeight(true));
		toggle.toggleLabel.layout(l -> l.heightAuto().flexShrink(1).minWidth(0));
	}

	void pick(@Nullable EntityType<?> picked) {
		if (picked == mob()) return;
		scrub(0);
		who.become(picked);
		reopen();
	}

	private void reopen() {
		List<String> all = preview().bones();
		if (!all.isEmpty() && !bone.isEmpty() && !all.contains(bone)) bone = all.getFirst();
		entry = LAST.get(mob());
		thirdPerson.fit((mob() == null ? EntityType.PLAYER : mob()).getDimensions());
		reload();
	}

	@Nullable
	EntityType<?> mob() {
		return who.mob();
	}

	Preview preview() {
		return who.preview();
	}

	@Override
	protected void show(Dialog asking) {
		toFront();
		dialog = asking;
		dialog.show(root);
		dialog.style(s -> s.zIndex(2).background(Themes.DIM));
	}

	void toFront() {
		if (stage.isAway()) raise();
	}

	void importFile(String name, JsonObject converted, List<Component> leftOut) {
		if (saving.busy()) {
			say(Component.translatable("ucm.editor.busy"));
			return;
		}
		List<Component> notes = new ArrayList<>(leftOut);
		List<Draft> made = drafts.imported(name, converted, notes);
		if (made.isEmpty()) say(Component.translatable("ucm.import.nothing"));
		else {
			say(saving.start(made));
			if (!saving.busy()) {
				drafts.dropImported();
				return;
			}
			openNew((Clip) made.getFirst());
		}
		if (!notes.isEmpty()) show(Dialogs.notes(notes));
	}

	boolean make(String name, UsedFor use) {
		Clip made = use == UsedFor.PLAY ? drafts.make(who.file(), name) : drafts.make(who.file(), name, use.original(mob()), use.length(mob()));
		if (made == null) return false;
		openNew(made);
		return true;
	}

	boolean makeCopy(String name) {
		Clip made = drafts.copy(clip, who.file(), name);
		if (made == null) return false;
		openNew(made);
		return true;
	}

	void openNew(Clip made) {
		list().stream().filter(row -> row.id().equals(made.animation().id())).findFirst().ifPresent(this::open);
	}

	List<Entry> list() {
		drafts.fit(preview().bones(), who.file(), preview().originals());
		return entries();
	}

	private List<Entry> entries() {
		List<Entry> entries = mob() == null ? Entry.all(drafts) : Entry.all(mob(), EditorClient.mobAttacks, drafts);
		picker.entries(entries);
		return entries;
	}

	void reload() {
		drafts.reload();
		List<Entry> entries = list();
		Entry current = entry == null ? null : drafts.find(entries, entry);
		if (current == null && !entries.isEmpty()) current = entries.getFirst();
		if (current != null) {
			open(current);
			return;
		}
		entry = null;
		clip = null;
		refresh();
	}

	void open(Entry picked) {
		boolean same = picked.equals(entry);
		if (entry == null || !picked.id().equals(entry.id())) combo.stop();
		entry = picked;
		LAST.put(mob(), picked);
		openClip();
		refresh();
		if (!same) fit();
	}

	void openClip() {
		Clip opened = entry == null ? null : drafts.clip(entry.id());
		if (opened != null) drafts.openRows(opened);
		if (opened == clip) {
			refreshValues();
			return;
		}
		clip = opened;
		playback.hush();
		if (clip != null) clip.viewer(() -> preview().entity(), () -> drafts.values(opened.animation().id()), drafts.tests);
		boneKeys.clear();
		if (!saving.busy()) message = null;
		refresh();
	}

	boolean inFirstPerson() {
		return mob() == null && stage.throughEyes();
	}

	void look(boolean eyes) {
		stage.look(eyes);
	}

	void flipView() {
		if (mob() == null) look(!inFirstPerson());
	}

	void flipBoth() {
		if (mob() == null) stage.flipBoth();
	}

	@Nullable
	Entry entry() {
		return entry;
	}

	boolean unsaved(Entry other) {
		return drafts.unsaved(other);
	}

	UIElement bottom() {
		return bottom;
	}

	boolean isPlaying() {
		return playback.isPlaying();
	}

	void follow() {
		List<Entry> entries = entries();
		if (entry != null) entry = drafts.find(entries, entry);
		openClip();
	}

	void fit() {
		thirdPerson.fitRows();
	}

	// false for a mob's built in animations and packs that can't be changed
	boolean canDelete(Entry doomed) {
		if (!drafts.canOpen(doomed.id())) return false;
		Clip clip = drafts.clip(doomed.id());
		String file = clip.file().toString();
		return clip.isNew() || EditorClient.files.stream().anyMatch(listed -> listed.editable() && listed.id().equals(file));
	}

	void delete(Entry doomed) {
		if (saving.busy()) {
			say(Component.translatable("ucm.editor.busy"));
			return;
		}
		Clip clip = drafts.clip(doomed.id());
		if (!clip.isNew()) {
			PacketDistributor.sendToServer(new EditorAskUsersPayload(clip.file().toString(), clip.name()));
			return;
		}
		// never saved, there's nothing on the server
		Component message = Component.translatable("ucm.animator.delete.new.confirm", clip.animation().id().getPath());
		show(Asks.confirm(message, "ucm.editor.delete", () -> deleted(clip.animation().id())));
	}

	@Override
	public void users(EditorUsersPayload answer) {
		Clip clip = drafts.clips().stream()
			.filter(open -> open.file().toString().equals(answer.id()) && open.name().equals(answer.name())).findFirst().orElse(null);
		if (clip == null || asking()) return;
		String pack = EditorClient.files.stream().filter(listed -> listed.id().equals(answer.id())).findFirst().orElseThrow().pack();
		Component asked = Component.translatable("ucm.animator.delete.confirm", clip.animation().id().getPath(), PackPicker.name(pack, false));
		show(Asks.confirm(FileOps.usedBy(asked, answer), "ucm.editor.delete", () -> {
			deleting = clip;
			PacketDistributor.sendToServer(new EditorDeletePayload(pack, answer.id(), answer.name()));
		}));
	}

	private void deleted(ResourceLocation id) {
		drafts.forget(id);
		if (entry != null && entry.id().equals(id)) entry = null;
		reload();
	}

	Pose pose(boolean eyes) {
		return combo.shows() ? combo.pose(eyes) : openPose(eyes);
	}

	private Pose openPose(boolean eyes) {
		float time = time();
		Animation shown = entry == null ? null : drafts.shown(entry.id());
		if (shown == null) shown = NOTHING;
		return new Pose(shown, Math.min(time, shown.length()), eyes ? Vec3.ZERO : rowPreview.spot(shown.id(), time));
	}

	void drawPreview(Pose shown, boolean firstPerson, PoseStack stack, MultiBufferSource buffers) {
		List<Animation> under = along.playing(combo.shows() ? combo.seconds() : shown.seconds());
		if (combo.shows()) combo.draw(player, under, firstPerson, stack, buffers);
		else if (firstPerson) player.draw(under, shown.animation(), shown.seconds(), true, stack, buffers);
		else preview().draw(under, shown.animation(), shown.seconds(), stack, buffers);
	}

	void poseAlone(float time) {
		Pose shown = openPose(false);
		preview().draw(List.of(), shown.animation(), time, shown.stack(), layer -> new Corners(new ArrayList<>()));
	}

	void show(Band band) {
		scrub(band.from());
	}

	// a combo pauses on the open animation, or an edit would read another attack's pose
	void editing() {
		play(false);
		combo.edit();
	}

	void changedRows(Runnable edit) {
		if (combo.active()) editing();
		edit.run();
		touched();
		refreshValues();
	}

	void touched() {
		discarded = false;
		if (!saving.busy()) message = null;
	}

	@Nullable
	Clip clip() {
		return clip;
	}

	Animation animation() {
		return clip == null ? NOTHING : drafts.posed(clip.animation());
	}

	String bone() {
		return bone;
	}

	Kind kind() {
		return kind;
	}

	float time() {
		return playback.time();
	}

	float length() {
		return Math.max(0.05F, animation().length());
	}

	// a mod's or mob's own animation needs a copy first
	boolean canEdit() {
		return clip != null && drafts.original(entry.id()) == null;
	}

	void select(String picked) {
		boneKeys.clear();
		hinges.moving(false);
		if (picked.equals(bone)) {
			refreshValues();
			return;
		}
		bone = picked;
		refresh();
	}

	void kind(Kind picked) {
		boneKeys.clear();
		hinges.moving(false);
		if (picked == kind) {
			refreshValues();
			return;
		}
		kind = picked;
		refresh();
	}

	void scrub(float seconds) {
		play(false);
		playback.time(Mth.clamp(seconds, 0, length()));
		boneKeys.scrubbed();
		refreshNumbers();
	}

	boolean asksForCopy() {
		return copyPanel.asksFirst();
	}

	void play(boolean on) {
		playback.play(on);
	}

	void setValue(Kind of, float x, float y, float z) {
		if (clip == null) return;
		editing();
		boneKeys.clear();
		changed(() -> hinges.set(of, x, y, z));
	}

	@Nullable
	String type(int axis, String text) {
		if (clip == null || copyPanel.asksFirst()) return null;
		editing();
		boneKeys.clear();
		String refused = clip.type(bone, kind, time(), axis, text, ClientAnimations.queries());
		edited();
		return refused;
	}

	void changed(Runnable edit) {
		if (copyPanel.asksFirst()) return;
		if (combo.active()) editing();
		edit.run();
		edited();
	}

	private void edited() {
		playback.trim();
		touched();
		refreshValues();
	}

	void deleteKey() {
		if (rows.picked() != null) rows.deletePicked();
		else if (clip != null) boneKeys.delete();
	}

	void keyPose() {
		if (clip == null) return;
		editing();
		boneKeys.clear();
		changed(() -> clip.paste(clip.pose(time()), time()));
	}

	List<Band> bands() {
		return bands;
	}

	void dropFocus() {
		modularUI.clearFocus();
		stage.getModularUI().clearFocus();
	}

	void undo() {
		history.undo();
	}

	void redo() {
		history.redo();
	}

	void save() {
		inspector.commit();
		List<Draft> unsaved = drafts.unsaved();
		if (!saving.busy() && !unsaved.isEmpty()) say(saving.start(unsaved));
	}

	@Override
	public void source(EditorFiles.Source source) {
		if (inspector.play.arrived(source)) refreshValues();
	}

	boolean saving() {
		return saving.busy();
	}

	@Override
	public void section(EditorSectionPayload answer) {
		rows.arrived(answer);
	}

	@Override
	public void result(int batch, EditorFiles.Result result) {
		if (batch == 0 && deleting != null && result.id().equals(deleting.file().toString())) {
			if (result.ok()) deleted(deleting.animation().id());
			deleting = null;
			say(withCopies(Component.translatable(result.message()), result));
			askAboutCopies(result);
			return;
		}
		if (batch == 0 && inspector.play.result(result)) return;
		askAboutCopies(result);
		Component said = saving.result(batch, result);
		if (said != null) say(withCopies(said, result));
	}

	@Override
	protected void say(Component said) {
		message = said;
		refreshValues();
	}

	@Override
	protected Stream<ResourceLocation> unsaved() {
		Stream<ResourceLocation> script = EditorClient.script == null ? Stream.empty() : Stream.of(ResourceLocation.parse(EditorClient.script.id()));
		return Stream.concat(drafts.unsaved().stream().map(Draft::file), script);
	}

	@Override
	protected Showing showing() {
		Motion motion = clip == null ? null : Motion.of(clip, rows.get(), bone, time(), isPlaying(), press.isDown());
		Supplier<String> actions = () -> asking() && dialog instanceof BlockWindow window ? window.text() : "";
		return new Showing(false, clip == null ? "" : clip.file().toString(), actions, !drafts.toSave(clip).isEmpty(), false,
			mob() == null ? List.of() : List.of(EntityType.getKey(mob()).toString()), () -> null, asked(), EditorClient.packs, drafts.unsaved(), motion);
	}

	@Override
	protected void opened(String pack, Component imported) {
		if (unsaved().findAny().isEmpty()) {
			EditorClient.pack = pack;
			EditorClient.packGone = false;
		}
		say(imported);
	}

	void arrange() {
		if (windowMenu != null) windowMenu.close();
		boolean alone = stage.isAway();
		UIElement under = alone || height < WIDE_TIMELINE ? left : root;
		if (bottom.getParent() != under) under.addChild(bottom);
		bottom.layout(l -> l.flexGrow(alone ? 1 : 0));
		timeline.layout(l -> l.flexGrow(alone ? 1 : 0));
		above.setDisplay(!alone);
		timelineHeight(timelineHeight);
		stage.refresh();
	}

	void refresh() {
		findBands();
		arrange();
		timeline.rebuild();
		refreshValues();
	}

	private void findBands() {
		bands = clip != null && entry.goal() != null ? Band.of(entry.goal(), entry.id(), animation().length()) : List.of();
	}

	void refreshValues() {
		picker.refreshAlong();
		combo.refresh();
		stage.refreshItem();
		findBands();
		rows.refresh();
		stage.refreshTarget();
		inspector.play.refresh();
		boneKeys.prune();
		timeline.showPhases();
		playback.trim();
		thirdPerson.target(kind);
		refreshPanel();
		boolean dirty = !drafts.toSave(clip).isEmpty();
		boolean unsaved = !drafts.unsaved().isEmpty();
		status.setText(message != null ? message : stage.status(unsaved));
		if (entry == null) picker.name(Component.translatable(mob() == null ? "ucm.animator.none" : "ucm.animator.none.mob"));
		else picker.name(Component.translatable(dirty ? "ucm.animator.open.unsaved" : "ucm.animator.open", entry.group(), entry.title()));
		save.setActive(unsaved && !saving.busy());
		save.style(s -> s.tooltips(Component.literal("Ctrl+S"), Component.translatable("ucm.animator.save.pack", PackPicker.name(EditorClient.pack, false))));
		undo.setActive(history.canUndo());
		redo.setActive(history.canRedo());
	}

	private void refreshPanel() {
		inspector.setDisplay(rows.picked() == null);
		rowPanel.setDisplay(rows.picked() != null);
		refreshNumbers();
	}

	void refreshNumbers() {
		stage.refreshNote();
		copyPanel.refresh();
		if (rows.picked() == null) inspector.refresh();
		else rowPanel.refresh();
	}

	@Override
	public void tick() {
		super.tick();
		if (drafts.outdated()) reload();
		Component late = saving.tick();
		if (late != null) say(late);
	}

	@Override
	protected void frame() {
		playback.frame();
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		press.down(modularUI, button);
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		boolean used = super.mouseReleased(mouseX, mouseY, button);
		press.up(button);
		return used;
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (key == GLFW.GLFW_KEY_ESCAPE && windowMenu != null && windowMenu.getParent() != null) {
			windowMenu.close();
			return true;
		}
		return shortcut(modularUI, key) || super.keyPressed(key, scanCode, modifiers);
	}

	boolean shortcut(ModularUI in, int key) {
		boolean asking = asking();
		if (!asking && press.isDown() && key != GLFW.GLFW_KEY_ESCAPE) return true;
		Popup open = Popup.open();
		if (open != null && open.pressed(key) || timeline.pressed(key) || thirdPerson.views.pressed(key)) return true;
		if (asking || open instanceof SearchList) return false;
		boolean typing = in.getFocusedElement() instanceof TextField;
		if (!typing) press.endDrags();
		if (KeyState.isCtrlDown() && (shortcuts.control(key) || !typing && shortcuts.keys(key))) return true;
		if (!typing && shortcuts.single(key)) return true;
		if (key == GLFW.GLFW_KEY_ENTER) press.endDrags();
		return false;
	}

	private static void openFiles() {
		Minecraft.getInstance().player.connection.sendCommand("ucm editor");
	}

	@Override
	protected void leave(Runnable then) {
		if (saving.busy()) {
			saving.then(() -> leaveSaved(then));
			say(Component.translatable("ucm.animator.save.closing"));
			return;
		}
		List<String> unsaved = drafts.unsavedNames();
		if (unsaved.isEmpty()) then.run();
		else show(Dialogs.unsaved(unsaved, () -> {
			save();
			saving.then(() -> leaveSaved(then));
		}, () -> {
			discarded = true;
			dialog.close();
			then.run();
		}));
	}

	private void leaveSaved(Runnable then) {
		afterCopies(() -> {
			if (asking()) dialog.close();
			if (!asking()) leave(then);
		});
	}

	@Override
	protected void gone() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		playback.hush();
		if (!discarded) EditorClient.DRAFTS.addAll(drafts.unsaved());
		EditorClient.HISTORY.addAll(drafts.history(discarded));
		// clips' viewer suppliers would keep this screen alive
		for (Draft draft : Iterables.concat(EditorClient.DRAFTS, EditorClient.HISTORY)) {
			if (draft instanceof Clip kept) kept.viewer(null, Map::of, Map.of());
		}
		stage.closeWindow();
	}

	@Override
	protected FittedScreen fresh() {
		StageWindow preview = stage.leaveWindow();
		removed();
		AnimationScreen next = new AnimationScreen();
		next.along.take(along);
		next.timeline.view = timeline.view;
		next.drafts.tests.putAll(drafts.tests);
		next.refreshValues();
		if (preview != null) next.stage.goInto(preview);
		return next;
	}
}
