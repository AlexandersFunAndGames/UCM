package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.EditorAnimationPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public class AnimationScreen extends ModularUIScreen implements EditorClient.Listener {
	private static final Animation NOTHING = new Animation(ResourceLocation.withDefaultNamespace("empty"), 1, Animation.Loop.ONCE, false, Map.of());
	private static final List<Float> SPEEDS = List.of(1F, 0.5F, 0.25F, 0.1F);

	private record Entry(ResourceLocation id, ResourceLocation file, String name, Component label) {
	}

	record Band(String name, float from, float to, boolean hit) {
	}

	@Nullable
	private static Map<Clip.Track, float[]> copied;

	private final UIElement root;
	private final Selector<Entry> picker = new Selector<>();
	private final Label status = new Label();
	private final Button save = new Button(), undo = new Button(), redo = new Button(), play = new Button(), view = new Button();
	private final Label clock = new Label();
	private final TextField length = new TextField();
	private final Selector<Animation.Loop> loop = new Selector<>();
	private final UIElement stage = new UIElement();
	private final Label note = new Label();
	private final PreviewPlayer player = new PreviewPlayer(Minecraft.getInstance().player);
	private final ThirdPersonView thirdPerson;
	private final FirstPersonView firstPerson;
	private final Inspector inspector;
	private final Timeline timeline;

	private Map<ResourceLocation, JsonElement> files = Map.of();
	private final Map<ResourceLocation, Clip> clips = new HashMap<>();
	@Nullable
	private Clip clip;
	@Nullable
	private Clip pressed;
	private int pressedButton;
	@Nullable
	private Clip saving;
	@Nullable
	private JsonObject sent;
	@Nullable
	private Clip overwrite;
	@Nullable
	private Component message;
	private List<Band> bands = List.of();
	private String bone = "right_arm";
	private Kind kind = Kind.ROTATION;
	private float time;
	private float speed = 1;
	private boolean playing;
	private boolean throughEyes;
	private long lastFrame;
	@Nullable
	private Dialog dialog;

	private AnimationScreen(UIElement root) {
		super(ModularUI.of(UI.of(root, StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC))), Component.translatable("ucm.animator.title"));
		this.root = root;
		EditorClient.listener = this;
		thirdPerson = new ThirdPersonView(this, player);
		firstPerson = new FirstPersonView(this, player);
		inspector = new Inspector(this);
		timeline = new Timeline(this);

		picker.setCandidateUIProvider(entry -> new Label().setText(entry == null ? Component.translatable("ucm.animator.none") : entry.label()));
		picker.setOnValueChanged(entry -> {
			if (entry != null) open(entry);
		});
		picker.layout(l -> l.flex(1));
		status.layout(l -> l.flex(1));
		status.textStyle(t -> t.textWrap(TextWrap.ROLL));
		undo.setText("ucm.animator.undo").setOnClick(e -> undo()).style(s -> s.tooltips(Component.literal("Ctrl+Z")));
		redo.setText("ucm.animator.redo").setOnClick(e -> redo()).style(s -> s.tooltips(Component.literal("Ctrl+Y")));
		save.setText("ucm.editor.save").setOnClick(e -> save()).style(s -> s.tooltips(Component.literal("Ctrl+S")));
		view.setOnClick(e -> {
			throughEyes = !throughEyes;
			showView();
		});
		UIElement top = row().addChildren(picker, status, undo, redo, save, new Button().setText("ucm.editor.close").setOnClick(e -> onClose()));

		thirdPerson.layout(l -> l.widthPercent(100).flex(1));
		firstPerson.layout(l -> l.widthPercent(100).flex(1));
		stage.layout(l -> l.flex(1).heightPercent(100));
		ScrollerView side = new ScrollerView().addScrollViewChild(inspector);
		side.layout(l -> l.width(150).heightPercent(100));
		UIElement middle = new UIElement().layout(l -> l.flex(1).flexDirection(FlexDirection.ROW).gapAll(4)).addChildren(stage, side);

		play.setOnClick(e -> play(!playing));
		play.layout(l -> l.width(36));
		play.style(s -> s.tooltips(Component.translatable("ucm.animator.play.tooltip")));
		Selector<Float> speeds = new Selector<Float>().setCandidates(SPEEDS).setSelected(1F, false);
		speeds.setCandidateUIProvider(s -> new Label().setText(Component.translatable("ucm.animator.speed", Clip.text(s == null ? 1 : s))));
		speeds.setOnValueChanged(s -> speed = s);
		speeds.layout(l -> l.width(48));
		clock.layout(l -> l.flex(1));
		length.setNumbersOnlyFloat(0.05F, 60).setWheelDur(3, 0.05F);
		length.setTextResponder(text -> {
			if (clip != null && !text.equals(Clip.text(length()))) typed(() -> clip.length(Float.parseFloat(text)));
		});
		length.layout(l -> l.width(40));
		loop.setCandidates(List.of(Animation.Loop.values()));
		loop.setCandidateUIProvider(l -> new Label().setText("ucm.animator.loop." + (l == null ? Animation.Loop.ONCE : l).name().toLowerCase(Locale.ROOT)));
		loop.setOnValueChanged(l -> {
			if (clip != null) changed(() -> clip.loop(l));
		});
		loop.layout(l -> l.width(70));
		UIElement transport = row().addChildren(play, speeds, clock, thirdPerson.trailToggle(), view, new Label().textStyle(s -> s.adaptiveWidth(true)).setText("ucm.animator.length"), length, loop);

		timeline.layout(l -> l.widthPercent(100).heightPercent(30));
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100).gapAll(3)).addChildren(top, middle, transport, timeline);

		clips.putAll(EditorClient.DRAFTS);
		EditorClient.DRAFTS.clear();
		if (!clips.isEmpty()) clip = clips.values().iterator().next();
		showView();
		play(false);
		reload();
	}

	public AnimationScreen() {
		this(new UIElement());
	}

	public static void open() {
		Minecraft.getInstance().setScreen(new AnimationScreen());
	}

	private static UIElement row() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4));
	}

	private void reload() {
		files = ClientAnimations.files();
		overwrite = null;
		clips.values().removeIf(open -> open != saving && !open.dirty() && !open.json().equals(json(open.file(), open.name())));
		List<Entry> entries = entries();
		picker.setCandidates(entries);
		Entry current = clip == null ? null : find(entries, clip.animation().id());
		if (current == null && !entries.isEmpty()) current = entries.getFirst();
		picker.setSelected(current, false);
		if (current != null) {
			open(current);
			return;
		}
		clip = null;
		refresh();
	}

	@Nullable
	private static Entry find(List<Entry> entries, ResourceLocation id) {
		return entries.stream().filter(entry -> entry.id().equals(id)).findFirst().orElse(null);
	}

	private static List<Entry> entries() {
		Map<ResourceLocation, Entry> fitting = new TreeMap<>();
		new TreeMap<>(ClientAnimations.files()).forEach((file, json) -> {
			if (!(json instanceof JsonObject object) || !(object.get("animations") instanceof JsonObject list)) return;
			for (String name : list.keySet()) {
				Animation animation = Animations.parse(file, name, list.get(name));
				if (animation == null || !PreviewPlayer.BONES.containsAll(animation.bones().keySet())) continue;
				fitting.putIfAbsent(animation.id(), new Entry(animation.id(), file, name, Component.literal(animation.id().getPath())));
			}
		});
		Map<ResourceLocation, Entry> entries = new LinkedHashMap<>();
		for (Move move : new TreeMap<>(ClientMoves.moves().moves()).values()) {
			for (Move.Phase phase : move.phases()) {
				if (phase.animation() != null) attack(entries, fitting.get(phase.animation()), move, "ucm.animator.attack");
				if (phase.firstPerson() != null) attack(entries, fitting.get(phase.firstPerson()), move, "ucm.animator.attack.first_person");
			}
		}
		fitting.forEach(entries::putIfAbsent);
		return List.copyOf(entries.values());
	}

	private static void attack(Map<ResourceLocation, Entry> entries, @Nullable Entry entry, Move move, String label) {
		if (entry == null) return;
		Component text = entry.id().equals(move.id()) ? entry.label() : Component.translatable(label, move.id().getPath(), entry.id().getPath());
		entries.putIfAbsent(entry.id(), new Entry(entry.id(), entry.file(), entry.name(), text));
	}

	@Nullable
	private static JsonElement json(ResourceLocation file, String name) {
		return ClientAnimations.files().get(file) instanceof JsonObject object && object.get("animations") instanceof JsonObject list ? list.get(name) : null;
	}

	private void open(Entry entry) {
		Clip opened = clips.computeIfAbsent(entry.id(), id -> new Clip(entry.file(), entry.name(), json(entry.file(), entry.name()).getAsJsonObject()));
		if (opened != clip) {
			clip = opened;
			time = Math.min(time, length());
			if (saving == null) message = null;
		}
		refresh();
	}

	@Nullable
	Clip clip() {
		return clip;
	}

	Animation animation() {
		return clip == null ? NOTHING : clip.animation();
	}

	String bone() {
		return bone;
	}

	Kind kind() {
		return kind;
	}

	float time() {
		return time;
	}

	float length() {
		return Math.max(0.05F, animation().length());
	}

	boolean canEdit() {
		return clip != null && clip.editable(bone, kind);
	}

	boolean holds(String item) {
		HumanoidArm side = item.startsWith("right") ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
		return !(player.getMainArm() == side ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
	}

	void select(String picked) {
		if (picked.equals(bone)) return;
		bone = picked;
		refresh();
	}

	void kind(Kind picked) {
		if (picked == kind) return;
		kind = picked;
		refresh();
	}

	void scrub(float seconds) {
		play(false);
		time = Mth.clamp(seconds, 0, length());
		inspector.refresh();
	}

	private void play(boolean on) {
		if (playing && !on) time = Math.min(Timeline.snap(time, 0.025F), length());
		playing = on;
		play.setText(on ? "ucm.animator.pause" : "ucm.animator.play");
	}

	void setValue(Kind of, float x, float y, float z) {
		if (clip == null) return;
		play(false);
		changed(() -> clip.set(bone, of, time, x, y, z));
	}

	void changed(Runnable edit) {
		edit.run();
		time = Math.min(time, length());
		if (saving == null) message = null;
		refreshValues();
	}

	void typed(Runnable edit) {
		clip.startDrag();
		changed(edit);
	}

	boolean moveKeys(List<Clip.Track> tracks, float from, float to) {
		if (clip == null || from == to || tracks.isEmpty() || !clip.move(tracks, from, to)) return false;
		time = to;
		changed(() -> {
		});
		return true;
	}

	void deleteKeys(List<Clip.Track> tracks, float at) {
		changed(() -> clip.delete(tracks, at));
	}

	void deleteKey() {
		if (clip != null) changed(() -> clip.delete(bone, kind, time));
	}

	void copyPose() {
		if (clip != null) copied = clip.pose(time);
	}

	void pastePose() {
		if (clip == null || copied == null) return;
		play(false);
		changed(() -> clip.paste(copied, time));
	}

	void keyPose() {
		if (clip == null) return;
		play(false);
		changed(() -> clip.paste(clip.pose(time), time));
	}

	List<Band> bands() {
		return bands;
	}

	private static List<Band> bands(ResourceLocation id) {
		for (Move move : new TreeMap<>(ClientMoves.moves().moves()).values()) {
			List<Band> bands = new ArrayList<>();
			int[] durations = move.durations(Minecraft.getInstance().player.getAttributeValue(Attributes.ATTACK_SPEED));
			float at = 0;
			for (int i = 0; i < durations.length; i++) {
				Move.Phase phase = move.phases().get(i);
				boolean plays = id.equals(phase.animation()) || id.equals(phase.firstPerson());
				if (bands.isEmpty() && !plays) continue;
				if (!bands.isEmpty() && phase.played() != null) break;
				bands.add(new Band(phase.name(), at, at + durations[i] / 20F, phase.hit() != null));
				at += durations[i] / 20F;
			}
			if (!bands.isEmpty()) return bands;
		}
		return List.of();
	}

	private void undo() {
		if (clip == null) return;
		modularUI.clearFocus();
		changed(clip::undo);
	}

	private void redo() {
		if (clip == null) return;
		modularUI.clearFocus();
		changed(clip::redo);
	}

	private void save() {
		if (clip == null || !clip.dirty() || saving != null) return;
		String text = EditorFiles.pretty(clip.json());
		String base = overwrite == clip ? "" : clip.saved().toString();
		if (Math.max(text.length(), base.length()) > EditorFiles.MAX_JSON) {
			message = Component.translatable("ucm.editor.too_large");
			refreshValues();
			return;
		}
		saving = clip;
		sent = clip.json().deepCopy();
		message = Component.translatable("ucm.animator.saving");
		refreshValues();
		overwrite = null;
		PacketDistributor.sendToServer(new EditorAnimationPayload(clip.file().toString(), clip.name(), text, base));
	}

	@Override
	public void result(EditorFiles.Result result) {
		if (saving == null || !result.id().equals(saving.file().toString())) return;
		if (result.ok()) saving.saved(sent);
		if (result.message().equals(EditorFiles.CHANGED)) overwrite = saving;
		saving = null;
		message = Component.translatable(result.message());
		refreshValues();
	}

	private void refresh() {
		thirdPerson.kind(kind);
		bands = bands(animation().id());
		timeline.rebuild();
		note.setText(clip != null && throughEyes && FirstPersonView.isVanilla(animation().id()) ? "ucm.animator.vanilla" : "");
		refreshValues();
	}

	private void refreshValues() {
		inspector.refresh();
		boolean dirty = clip != null && clip.dirty();
		status.setText(message != null ? message : dirty ? Component.translatable("ucm.animator.unsaved") : Component.empty());
		save.setActive(dirty && saving == null);
		undo.setActive(clip != null && clip.canUndo());
		redo.setActive(clip != null && clip.canRedo());
		loop.setSelected(animation().loop(), false);
		if (!length.isFocused()) length.setText(Clip.text(animation().length()), false);
	}

	private void showView() {
		view.setText(throughEyes ? "ucm.animator.view.first" : "ucm.animator.view.third");
		if (stage.getChildren().isEmpty()) stage.addChildren(thirdPerson, firstPerson, note);
		thirdPerson.setDisplay(!throughEyes);
		firstPerson.setDisplay(throughEyes);
		refresh();
	}

	@Override
	public void tick() {
		super.tick();
		if (files != ClientAnimations.files()) reload();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		long now = Util.getMillis();
		if (playing) {
			time = (time + (now - lastFrame) / 1000F * speed) % length();
			inspector.refresh();
		}
		lastFrame = now;
		clock.setText(Component.translatable("ucm.animator.clock", Clip.text(Math.round(time * 1000) / 1000F), Clip.text(animation().length())));
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (pressed == null && clip != null) {
			pressed = clip;
			pressedButton = button;
			clip.endDrag();
			clip.startDrag();
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		boolean used = super.mouseReleased(mouseX, mouseY, button);
		if (pressed != null && button == pressedButton) {
			pressed.endDrag();
			pressed = null;
			refreshValues();
		}
		return used;
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (dialog == null || dialog.getParent() == null) {
			if (pressed != null && key != GLFW.GLFW_KEY_ESCAPE) return true;
			boolean typing = modularUI.getFocusedElement() instanceof TextField;
			if (!typing && clip != null) clip.endDrag();
			if (Screen.hasControlDown() && (shortcut(key) || !typing && poseShortcut(key))) return true;
			if (!typing && single(key)) return true;
			if (key == GLFW.GLFW_KEY_ENTER && clip != null) clip.endDrag();
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	private boolean shortcut(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_Z -> {
				if (Screen.hasShiftDown()) redo();
				else undo();
			}
			case GLFW.GLFW_KEY_Y -> redo();
			case GLFW.GLFW_KEY_S -> save();
			default -> {
				return false;
			}
		}
		return true;
	}

	private boolean poseShortcut(int key) {
		if (key == GLFW.GLFW_KEY_C) copyPose();
		else if (key == GLFW.GLFW_KEY_V) pastePose();
		else return false;
		return true;
	}

	private boolean single(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_SPACE -> play(!playing);
			case GLFW.GLFW_KEY_DELETE -> deleteKey();
			case GLFW.GLFW_KEY_K -> keyPose();
			case GLFW.GLFW_KEY_LEFT -> scrub(Timeline.snap(time, 0.025F) - 0.025F);
			case GLFW.GLFW_KEY_RIGHT -> scrub(Timeline.snap(time, 0.025F) + 0.025F);
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	public void onClose() {
		if (dialog != null && dialog.getParent() != null) {
			dialog.close();
			return;
		}
		List<String> unsaved = new ArrayList<>();
		for (Clip open : clips.values()) {
			if (open.dirty()) unsaved.add(open.animation().id().getPath());
		}
		if (unsaved.isEmpty()) {
			super.onClose();
			return;
		}
		dialog = new Dialog();
		dialog.titleBar.setDisplay(false);
		dialog.addContent(new Label().textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).setText(Component.translatable("ucm.editor.discard", String.join(", ", unsaved))).layout(l -> l.widthPercent(100)));
		dialog.addButton(new Button().setText("ucm.editor.discard.confirm").setOnClick(e -> {
			clips.clear();
			super.onClose();
		}));
		dialog.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> dialog.close()));
		dialog.show(root);
	}

	@Override
	public void removed() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		clips.forEach((id, open) -> {
			if (open.dirty()) EditorClient.DRAFTS.put(id, open);
		});
		super.removed();
	}
}
