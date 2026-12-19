package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.EditorAnimationPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorMovePayload;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class AnimationScreen extends ModularUIScreen implements EditorClient.Listener {
	private static final Animation NOTHING = new Animation(ResourceLocation.withDefaultNamespace("empty"), 1, Animation.Loop.ONCE, false, Map.of());
	private static final List<Float> SPEEDS = List.of(1F, 0.5F, 0.25F, 0.1F);

	enum Tab {
		BONES, HIT, MOVE
	}

	record Entry(ResourceLocation id, ResourceLocation file, String name, @Nullable ResourceLocation move, Component group, Component label) {
	}

	record Band(int phase, String name, float from, float to, boolean hit) {
		boolean at(float time) {
			return time >= from && time < to;
		}

		float progress(float time) {
			return Mth.clamp((time - from) / (to - from), 0, 1);
		}

		float time(float progress) {
			return Mth.lerp(progress, from, to);
		}
	}

	@Nullable
	private static Entry last;
	private static boolean repeat;
	private static float sideWidth = 150, timelineHeight;
	private static final int WIDE_TIMELINE = 440;

	@Nullable
	private static Map<Clip.Track, float[]> copied;

	private final UIElement root;
	private final Picker picker = new Picker(this);
	private final Label status = new Label();
	private final Button save = new Button(), undo = new Button(), redo = new Button(), play = new Button(), view = new Button();
	private final Button theme = Themes.button(this::refresh);
	private final ScrollerView scroller = new ScrollerView();
	private final Button bones = new Button(), hits = new Button(), moving = new Button();
	private final UIElement stage = new UIElement(), bottom = new UIElement(), left = new UIElement(), trail, space;
	private final Label note = new Label();
	private final PreviewPlayer player = new PreviewPlayer(Minecraft.getInstance().player);
	private final ThirdPersonView thirdPerson;
	private final FirstPersonView firstPerson;
	private final Inspector inspector;
	private final AttackPanel attackPanel;
	private final PhasePanel phasePanel;
	private final Timeline timeline;

	private Map<ResourceLocation, JsonElement> files = Map.of();
	private final Map<ResourceLocation, Clip> clips = new HashMap<>();
	private final Map<ResourceLocation, Attack> attacks = new HashMap<>();
	private Moves moves = Moves.EMPTY;
	@Nullable
	private Entry entry;
	@Nullable
	private Clip clip;
	@Nullable
	private Attack attack;
	private Tab tab = Tab.BONES;
	private int hitPhase, movePhase;
	private List<ResourceLocation> animations = List.of();
	@Nullable
	private List<Draft> pressed;
	private int pressedButton;
	@Nullable
	private Draft saving;
	@Nullable
	private Draft next;
	@Nullable
	private JsonObject sent;
	@Nullable
	private Draft overwrite;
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
		super(Themes.ui(root), Component.translatable("ucm.animator.title"));
		this.root = root;
		EditorClient.listener = this;
		thirdPerson = new ThirdPersonView(this, player);
		trail = thirdPerson.trailToggle();
		space = thirdPerson.spaceButton();
		firstPerson = new FirstPersonView(this, player);
		inspector = new Inspector(this);
		attackPanel = new AttackPanel(this);
		phasePanel = new PhasePanel(this);
		timeline = new Timeline(this);

		picker.layout(l -> l.flex(1));
		undo.setText("ucm.animator.undo").setOnClick(e -> undo()).style(s -> s.tooltips(Component.literal("Ctrl+Z")));
		redo.setText("ucm.animator.redo").setOnClick(e -> redo()).style(s -> s.tooltips(Component.literal("Ctrl+Y")));
		save.setText("ucm.editor.save").setOnClick(e -> save()).style(s -> s.tooltips(Component.literal("Ctrl+S")));
		UIElement top = row().addChildren(picker, undo, redo, save, theme, new Button().setText("ucm.editor.close").setOnClick(e -> onClose()));

		view.setOnClick(e -> {
			throughEyes = !throughEyes;
			showView();
		});
		thirdPerson.layout(l -> l.widthPercent(100).flex(1));
		firstPerson.layout(l -> l.widthPercent(100).flex(1));
		UIElement tools = new UIElement().layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(1).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(view, space, trail);
		UIElement notes = new UIElement().layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(3).bottom(1).widthPercent(95).gapAll(1)).addChildren(note, status);
		stage.layout(l -> l.flex(1).widthPercent(100)).addChildren(thirdPerson, firstPerson, notes, tools);

		play.setOnClick(e -> play(!playing));
		play.layout(l -> l.width(36));
		play.style(s -> s.tooltips(Component.translatable("ucm.animator.play.tooltip")));
		Selector<Float> speeds = new Selector<Float>().setCandidates(SPEEDS).setSelected(1F, false);
		speeds.setCandidateUIProvider(s -> new Label().setText(Component.translatable("ucm.animator.speed", Clip.text(s == null ? 1 : s))));
		speeds.setOnValueChanged(s -> speed = s);
		speeds.layout(l -> l.width(48));
		UIElement repeats = new Toggle().setText("ucm.animator.repeat").setOn(repeat, false).setOnToggleChanged(on -> repeat = on).layout(l -> l.width(70))
			.style(s -> s.tooltips(Component.translatable("ucm.animator.repeat.tooltip")));
		UIElement transport = row().addChildren(play, speeds, repeats);

		timeline.layout(l -> l.widthPercent(100));
		bottom.layout(l -> l.widthPercent(100)).addChildren(new Divider(false, by -> timelineHeight(Math.max(timeline.getSizeHeight() - by, 42))), transport, timeline);
		left.layout(l -> l.flex(1).heightPercent(100)).addChildren(stage, bottom);

		bones.setText("ucm.animator.tab.bones").setOnClick(e -> tab(Tab.BONES)).layout(l -> l.flex(1));
		hits.setText("ucm.animator.tab.attack").setOnClick(e -> tab(Tab.HIT)).layout(l -> l.flex(1));
		moving.setText("ucm.animator.tab.move").setOnClick(e -> tab(Tab.MOVE)).layout(l -> l.flex(1));
		scroller.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		scroller.addScrollViewChild(inspector).addScrollViewChild(attackPanel).addScrollViewChild(phasePanel).layout(l -> l.widthPercent(100).flex(1));
		UIElement side = new UIElement().layout(l -> l.width(sideWidth).minWidth(120).maxWidthPercent(60).heightPercent(100).gapAll(3)).addChildren(row().addChildren(bones, hits, moving), scroller);
		Divider divider = new Divider(true, by -> {
			sideWidth = Mth.clamp(side.getSizeWidth() - by, 120, getModularUI().getWidth() * 0.6F);
			side.layout(l -> l.width(sideWidth));
		});
		UIElement middle = new UIElement().layout(l -> l.widthPercent(100).flex(1).flexDirection(FlexDirection.ROW)).addChildren(left, divider, side);
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100).gapAll(3)).addChildren(top, middle);

		for (Draft draft : EditorClient.DRAFTS) {
			if (draft instanceof Clip open) clips.put(open.animation().id(), open);
			else if (draft instanceof Attack open) attacks.put(open.file(), open);
		}
		EditorClient.DRAFTS.clear();
		entry = last;
		reload();
		showView();
		play(false);
	}

	@Override
	public void init() {
		super.init();
		UIElement under = height >= WIDE_TIMELINE ? root : left;
		if (bottom.getParent() != under) {
			bottom.getParent().removeChild(bottom);
			under.addChild(bottom);
		}
		timelineHeight(timelineHeight);
	}

	private void timelineHeight(float picked) {
		timelineHeight = picked;
		timeline.layout(l -> l.height(picked == 0 ? Math.min(height * 0.45F, 167) : Math.min(picked, height * 0.7F)));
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
		moves = ClientMoves.moves();
		overwrite = null;
		clips.values().removeIf(open -> open != saving && !open.dirty() && !open.json().equals(json(open.file(), open.name())));
		attacks.values().removeIf(open -> open != saving && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		List<Entry> entries = entries();
		animations = entries.stream().map(Entry::id).distinct().sorted().toList();
		picker.entries(entries);
		Entry current = entry == null ? null : find(entries, entry);
		if (current == null && !entries.isEmpty()) current = entries.getFirst();
		if (current != null) {
			open(current);
			return;
		}
		entry = null;
		clip = null;
		attack = null;
		refresh();
	}

	@Nullable
	private static Entry find(List<Entry> entries, Entry old) {
		return entries.stream().filter(entry -> entry.id().equals(old.id()) && Objects.equals(entry.move(), old.move())).findFirst()
			.or(() -> entries.stream().filter(entry -> old.move() != null && old.move().equals(entry.move())).findFirst())
			.or(() -> entries.stream().filter(entry -> entry.id().equals(old.id())).findFirst()).orElse(null);
	}

	private static List<Entry> entries() {
		Map<ResourceLocation, Entry> fitting = new TreeMap<>();
		new TreeMap<>(ClientAnimations.files()).forEach((file, json) -> {
			if (!(json instanceof JsonObject object) || !(object.get("animations") instanceof JsonObject list)) return;
			for (String name : list.keySet()) {
				Animation animation = Animations.parse(file, name, list.get(name));
				if (animation == null || !PreviewPlayer.BONES.containsAll(animation.bones().keySet())) continue;
				fitting.putIfAbsent(animation.id(), new Entry(animation.id(), file, name, null, Component.translatable("ucm.animator.group.animations"), Component.literal(animation.id().toString())));
			}
		});
		Moves moves = ClientMoves.moves();
		Weapon held = moves.weapon(Minecraft.getInstance().player.getMainHandItem());
		Set<Entry> entries = new LinkedHashSet<>();
		List<Weapon> weapons = new ArrayList<>(moves.weapons());
		weapons.sort(Comparator.comparing((Weapon weapon) -> weapon != held).thenComparing(Weapon::id));
		for (Weapon weapon : weapons) {
			Component group = Component.literal(weapon.id().getPath());
			combo(entries, fitting, group, "attack", weapon.attacks());
			combo(entries, fitting, group, "sprint", weapon.sprint());
			combo(entries, fitting, group, "air", weapon.air());
			combo(entries, fitting, group, "sneak", weapon.sneak());
			new TreeMap<>(weapon.keys()).forEach((key, move) -> attack(entries, fitting, group, Component.translatable("ucm.animator.slot.key", key), move));
		}
		Set<ResourceLocation> grouped = entries.stream().map(Entry::move).collect(Collectors.toSet());
		for (Move move : new TreeMap<>(moves.moves()).values()) {
			if (!grouped.contains(move.id())) attack(entries, fitting, Component.translatable("ucm.animator.group.attacks"), Component.literal(move.id().getPath()), move);
		}
		Set<ResourceLocation> played = entries.stream().map(Entry::id).collect(Collectors.toSet());
		fitting.values().stream().filter(entry -> !played.contains(entry.id())).forEach(entries::add);
		return List.copyOf(entries);
	}

	private static void combo(Set<Entry> entries, Map<ResourceLocation, Entry> fitting, Component group, String slot, List<Move> combo) {
		for (int i = 0; i < combo.size(); i++) attack(entries, fitting, group, Component.translatable("ucm.animator.slot." + slot, i + 1), combo.get(i));
	}

	private static void attack(Set<Entry> entries, Map<ResourceLocation, Entry> fitting, Component group, Component slot, Move move) {
		for (Move.Phase phase : move.phases()) {
			if (phase.animation() != null) attack(entries, fitting.get(phase.animation()), group, slot, move, "ucm.animator.attack");
			if (phase.firstPerson() != null) attack(entries, fitting.get(phase.firstPerson()), group, slot, move, "ucm.animator.attack.first_person");
		}
	}

	private static void attack(Set<Entry> entries, @Nullable Entry entry, Component group, Component slot, Move move, String label) {
		if (entry != null) entries.add(new Entry(entry.id(), entry.file(), entry.name(), move.id(), group, Component.translatable(label, slot, entry.id().getPath())));
	}

	@Nullable
	private static JsonElement json(ResourceLocation file, String name) {
		return ClientAnimations.files().get(file) instanceof JsonObject object && object.get("animations") instanceof JsonObject list ? list.get(name) : null;
	}

	void open(Entry picked) {
		entry = last = picked;
		Clip opened = clips.computeIfAbsent(picked.id(), id -> new Clip(picked.file(), picked.name(), json(picked.file(), picked.name()).getAsJsonObject()));
		if (opened != clip) {
			clip = opened;
			time = Math.min(time, length());
			if (saving == null) message = null;
		}
		ResourceLocation file = picked.move() == null ? null : picked.move().withPrefix(Moves.MOVES);
		attack = file == null ? null : attacks.computeIfAbsent(file, f -> new Attack(f, moves.files().get(f).getAsJsonObject()));
		findBands();
		if (band() == null || !band().hit()) bands.stream().filter(Band::hit).findFirst().ifPresent(band -> hitPhase = band.phase());
		refresh();
		thirdPerson.fit(shownHit());
	}

	@Nullable
	Entry entry() {
		return entry;
	}

	boolean unsaved(Entry other) {
		Clip open = clips.get(other.id());
		Attack played = other.move() == null ? null : attacks.get(other.move().withPrefix(Moves.MOVES));
		return open != null && open.dirty() || played != null && played.dirty();
	}

	@Nullable
	Attack attack() {
		return attack;
	}

	boolean onAttack() {
		return tab != Tab.BONES;
	}

	List<ResourceLocation> animations() {
		return animations;
	}

	int movePhase() {
		return movePhase;
	}

	boolean onPhase(Band band) {
		return tab == Tab.MOVE && band.phase() == movePhase;
	}

	void movePhase(int phase) {
		movePhase = phase;
		Entry plays = bands.stream().anyMatch(band -> band.phase() == phase) ? null : plays(phase);
		if (plays != null) open(plays);
		bands.stream().filter(band -> band.phase() == phase).findFirst().ifPresent(band -> scrub(band.from()));
		refreshValues();
	}

	boolean changeMove(Supplier<String> edit) {
		String refused = edit.get();
		if (saving == null) message = refused == null ? null : Component.literal(refused);
		refreshValues();
		return refused == null;
	}

	void addPhase() {
		if (changeMove(() -> attack.addPhase(movePhase))) movePhase(movePhase + 1);
	}

	void toggleHit() {
		if (attack.hit(movePhase) != null) {
			changeMove(() -> attack.removeHit(movePhase));
		} else if (changeMove(() -> attack.addHit(movePhase))) {
			hitPhase = movePhase;
			tab(Tab.HIT);
		}
	}

	int hitPhase() {
		return hitPhase;
	}

	void hitPhase(int phase) {
		hitPhase = phase;
		Entry plays = band() == null ? plays(phase) : null;
		if (plays != null) {
			open(plays);
			return;
		}
		refreshValues();
		thirdPerson.fit(shownHit());
	}

	@Nullable
	private Entry plays(int phase) {
		for (int i = phase; i >= 0; i--) {
			ResourceLocation id = attack.move().phases().get(i).played();
			if (id == null) continue;
			List<Entry> playing = entries().stream().filter(other -> other.id().equals(id)).toList();
			return playing.stream().filter(other -> attack.move().id().equals(other.move())).findFirst()
				.or(() -> playing.stream().findFirst().map(other -> new Entry(id, other.file(), other.name(), attack.move().id(), entry.group(), Component.literal(id.getPath())))).orElse(null);
		}
		return null;
	}

	@Nullable
	private Band band() {
		return bands.stream().filter(band -> band.phase() == hitPhase).findFirst().orElse(null);
	}

	float hitTime() {
		Band band = band();
		return band == null ? 0 : band.progress(time);
	}

	boolean canKeyHit() {
		return shownHit() != null && !onBlade() && inHit(time);
	}

	boolean canShapeHit() {
		return shownHit() != null && (band() != null || shownHit().keys().isEmpty());
	}

	boolean onHitKey() {
		return canKeyHit() && !Float.isNaN(attack.keyAt(hitPhase, hitTime()));
	}

	void addHitKey() {
		play(false);
		if (canKeyHit()) changedAttack(() -> attack.addKey(hitPhase, hitTime()));
	}

	void deleteHitKey() {
		if (onHitKey()) changedAttack(() -> attack.deleteKey(hitPhase, hitTime()));
	}

	void shapeHit(Consumer<Float> edit) {
		play(false);
		changedAttack(() -> edit.accept(hitTime()));
	}

	@Nullable
	Move.Hit shownHit() {
		return tab == Tab.HIT && attack != null && attack.hits().contains(hitPhase) ? attack.hit(hitPhase) : null;
	}

	boolean onBlade() {
		return shownHit() != null && shownHit().area().shape() == Move.Shape.BLADE;
	}

	private boolean inHit(float time) {
		return band() != null && time >= band().from() - 0.0005F && time < band().to() + 0.0005F;
	}

	boolean bladeHits(float time) {
		return onBlade() && inHit(time) && animation().id().equals(attack.move().phases().get(attack.move().swing(hitPhase)).animation());
	}

	float reach() {
		LocalPlayer self = Minecraft.getInstance().player;
		return Hits.reach(self, moves.weapon(self.getMainHandItem()), shownHit());
	}

	void tab(Tab picked) {
		if (tab == picked) return;
		boolean zoomed = tab == Tab.HIT;
		tab = picked;
		refreshValues();
		if (zoomed || picked == Tab.HIT) thirdPerson.zoomBack(zoomed);
		thirdPerson.fit(shownHit());
	}

	void show(Band band) {
		scrub(band.from());
		if (tab == Tab.MOVE) {
			movePhase(band.phase());
			return;
		}
		if (!band.hit()) return;
		tab(Tab.HIT);
		hitPhase(band.phase());
	}

	static double attackSpeed() {
		return Minecraft.getInstance().player.getAttributeValue(Attributes.ATTACK_SPEED);
	}

	void resizePhase(Move from, int phase, int ticks) {
		changedAttack(() -> attack.resize(from, phase, ticks, attackSpeed()));
	}

	void changedAttack(Runnable edit) {
		edit.run();
		if (saving == null) message = null;
		refreshValues();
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
		tab(Tab.BONES);
		if (picked.equals(bone)) return;
		bone = picked;
		refresh();
	}

	void kind(Kind picked) {
		tab(Tab.BONES);
		if (picked == kind) return;
		kind = picked;
		refresh();
	}

	void scrub(float seconds) {
		play(false);
		time = Mth.clamp(seconds, 0, length());
		refreshNumbers();
	}

	private void play(boolean on) {
		if (playing && !on) time = Math.min(Timeline.snap(time, 0.025F), length());
		if (on && time >= length()) time = 0;
		playing = on;
		play.setText(on ? "ucm.animator.pause" : "ucm.animator.play");
	}

	void setValue(Kind of, float x, float y, float z) {
		if (clip == null) return;
		play(false);
		changed(() -> clip.set(bone, of, time, x, y, z));
	}

	void changed(Runnable edit) {
		tab(Tab.BONES);
		edit.run();
		time = Math.min(time, length());
		if (saving == null) message = null;
		refreshValues();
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
		if (onAttack()) {
			deleteHitKey();
			return;
		}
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
		if (onAttack()) {
			addHitKey();
			return;
		}
		if (clip == null) return;
		play(false);
		changed(() -> clip.paste(clip.pose(time), time));
	}

	List<Band> bands() {
		return bands;
	}

	private static List<Band> bands(ResourceLocation id, Move move) {
		List<Band> bands = new ArrayList<>();
		int[] durations = move.durations(attackSpeed());
		float at = 0;
		for (int i = 0; i < durations.length; i++) {
			Move.Phase phase = move.phases().get(i);
			boolean plays = id.equals(phase.animation()) || id.equals(phase.firstPerson());
			if (bands.isEmpty() && !plays) continue;
			if (!bands.isEmpty() && phase.played() != null) break;
			bands.add(new Band(i, phase.name(), at, at + durations[i] / 20F, phase.hit() != null));
			at += durations[i] / 20F;
		}
		return bands;
	}

	@Nullable
	private Draft editing() {
		return onAttack() ? attack : clip;
	}

	private void undo() {
		if (editing() == null) return;
		modularUI.clearFocus();
		editing().undo();
		undone();
	}

	private void redo() {
		if (editing() == null) return;
		modularUI.clearFocus();
		editing().redo();
		undone();
	}

	private void undone() {
		time = Math.min(time, length());
		if (saving == null) message = null;
		refreshValues();
	}

	private void save() {
		if (saving != null) return;
		List<Draft> dirty = Stream.of(clip, attack).filter(draft -> draft != null && draft.dirty()).toList();
		if (dirty.isEmpty()) return;
		next = dirty.size() > 1 ? dirty.get(1) : null;
		save(dirty.getFirst());
	}

	private void save(Draft draft) {
		String text = EditorFiles.pretty(draft.json());
		String base = overwrite == draft ? "" : draft.saved().toString();
		if (Math.max(text.length(), base.length()) > EditorFiles.MAX_JSON) {
			message = Component.translatable("ucm.editor.too_large");
			refreshValues();
			return;
		}
		saving = draft;
		sent = draft.json().deepCopy();
		message = Component.translatable("ucm.animator.saving");
		refreshValues();
		overwrite = null;
		String file = draft.file().toString();
		PacketDistributor.sendToServer(draft instanceof Clip open ? new EditorAnimationPayload(file, open.name(), text, base) : new EditorMovePayload(file, text, base));
	}

	@Override
	public void result(EditorFiles.Result result) {
		if (saving == null || !result.id().equals(saving.file().toString())) return;
		if (result.ok()) saving.saved(sent);
		if (result.message().equals(EditorFiles.CHANGED)) overwrite = saving;
		Draft more = result.ok() ? next : null;
		saving = next = null;
		message = Component.translatable(result.message());
		if (more != null) save(more);
		refreshValues();
	}

	private void refresh() {
		findBands();
		timeline.rebuild();
		note.setText(clip != null && throughEyes && FirstPersonView.isVanilla(animation().id()) ? "ucm.animator.vanilla" : "");
		refreshValues();
	}

	private void findBands() {
		bands = clip == null || attack == null ? List.of() : bands(animation().id(), attack.move());
	}

	private void refreshValues() {
		findBands();
		if (attack != null && !attack.hits().contains(hitPhase) && !attack.hits().isEmpty()) hitPhase = attack.hits().getFirst();
		if (attack != null) movePhase = Math.min(movePhase, attack.move().phases().size() - 1);
		timeline.showPhases();
		thirdPerson.target(kind, tab == Tab.HIT);
		refreshPanel();
		boolean dirty = clip != null && clip.dirty() || attack != null && attack.dirty();
		status.setText(message != null ? message : dirty ? Component.translatable("ucm.animator.unsaved") : Component.empty());
		picker.name(entry == null ? Component.translatable("ucm.animator.none") : Component.translatable(dirty ? "ucm.animator.open.unsaved" : "ucm.animator.open", entry.group(), entry.label()));
		save.setActive(dirty && saving == null);
		undo.setActive(editing() != null && editing().canUndo());
		redo.setActive(editing() != null && editing().canRedo());
	}

	private void refreshPanel() {
		Themes.mark(bones, tab == Tab.BONES);
		Themes.mark(hits, tab == Tab.HIT);
		Themes.mark(moving, tab == Tab.MOVE);
		inspector.setDisplay(tab == Tab.BONES);
		attackPanel.setDisplay(tab == Tab.HIT);
		phasePanel.setDisplay(tab == Tab.MOVE);
		refreshNumbers();
	}

	private void refreshNumbers() {
		switch (tab) {
			case BONES -> inspector.refresh();
			case HIT -> attackPanel.refresh();
			case MOVE -> phasePanel.refresh();
		}
	}

	private void showView() {
		view.setText(throughEyes ? "ucm.animator.view.first" : "ucm.animator.view.third");
		thirdPerson.setDisplay(!throughEyes);
		firstPerson.setDisplay(throughEyes);
		trail.setDisplay(!throughEyes);
		space.setDisplay(!throughEyes);
		refresh();
	}

	@Override
	public void tick() {
		super.tick();
		if (files != ClientAnimations.files() || moves != ClientMoves.moves()) reload();
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, EditorTheme.current().back);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		long now = Util.getMillis();
		if (playing) {
			time += (now - lastFrame) / 1000F * speed;
			if (time >= length()) {
				if (repeat || animation().loop() == Animation.Loop.LOOP) {
					time %= length();
				} else {
					play(false);
					time = length();
				}
			}
			refreshNumbers();
		}
		lastFrame = now;
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (pressed == null) {
			pressed = Stream.of(clip, attack).filter(Objects::nonNull).toList();
			pressedButton = button;
			endDrags();
			pressed.forEach(Draft::startDrag);
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		boolean used = super.mouseReleased(mouseX, mouseY, button);
		if (pressed != null && button == pressedButton) {
			pressed.forEach(Draft::endDrag);
			pressed = null;
			refreshValues();
		}
		return used;
	}

	private void endDrags() {
		if (clip != null) clip.endDrag();
		if (attack != null) attack.endDrag();
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (dialog == null || dialog.getParent() == null) {
			if (pressed != null && key != GLFW.GLFW_KEY_ESCAPE) return true;
			if (picker.isOpen()) {
				if (key == GLFW.GLFW_KEY_ESCAPE) picker.hide();
				else if (key == GLFW.GLFW_KEY_ENTER) picker.pickFirst();
				else return super.keyPressed(key, scanCode, modifiers);
				return true;
			}
			boolean typing = modularUI.getFocusedElement() instanceof TextField;
			if (!typing) endDrags();
			if (Screen.hasControlDown() && (shortcut(key) || !typing && poseShortcut(key))) return true;
			if (!typing && single(key)) return true;
			if (key == GLFW.GLFW_KEY_ENTER) endDrags();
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
			case GLFW.GLFW_KEY_F -> picker.show();
			default -> {
				return false;
			}
		}
		return true;
	}

	private boolean poseShortcut(int key) {
		if (key == GLFW.GLFW_KEY_C) copyPose();
		else if (key == GLFW.GLFW_KEY_V) pastePose();
		else if (key == GLFW.GLFW_KEY_LEFT) jump(false);
		else if (key == GLFW.GLFW_KEY_RIGHT) jump(true);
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
			case GLFW.GLFW_KEY_HOME -> scrub(0);
			case GLFW.GLFW_KEY_END -> scrub(length());
			default -> {
				return false;
			}
		}
		return true;
	}

	private void jump(boolean forward) {
		if (clip == null) return;
		TreeSet<Float> keys = new TreeSet<>();
		if (shownHit() != null && band() != null) attack.times(hitPhase).forEach(at -> keys.add(band().time(at)));
		else clip.tracks().forEach(track -> keys.addAll(clip.times(track.bone(), track.kind())));
		Float key = forward ? keys.higher(time + 0.0005F) : keys.lower(time - 0.0005F);
		if (key != null) scrub(key);
	}

	private List<Draft> unsaved() {
		return Stream.concat(clips.values().stream(), attacks.values().stream()).filter(Draft::dirty).toList();
	}

	@Override
	public void onClose() {
		if (dialog != null && dialog.getParent() != null) {
			dialog.close();
			return;
		}
		List<String> unsaved = unsaved().stream().map(draft -> draft instanceof Clip open ? open.animation().id().getPath() : draft.file().getPath()).toList();
		if (unsaved.isEmpty()) {
			super.onClose();
			return;
		}
		dialog = new Dialog();
		dialog.titleBar.setDisplay(false);
		dialog.addContent(new Label().textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true)).setText(Component.translatable("ucm.editor.discard", String.join(", ", unsaved))).layout(l -> l.widthPercent(100)));
		dialog.addButton(new Button().setText("ucm.editor.discard.confirm").setOnClick(e -> {
			clips.clear();
			attacks.clear();
			super.onClose();
		}));
		dialog.addButton(new Button().setText("ucm.editor.cancel").setOnClick(e -> dialog.close()));
		dialog.show(root);
	}

	@Override
	public void removed() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		EditorClient.DRAFTS.addAll(unsaved());
		super.removed();
	}
}
