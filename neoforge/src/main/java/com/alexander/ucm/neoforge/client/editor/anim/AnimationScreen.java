package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.Flight;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.EditorClient;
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
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class AnimationScreen extends ModularUIScreen implements EditorClient.Listener {
	private static final Animation NOTHING = new Animation(ResourceLocation.withDefaultNamespace("empty"), 1, Animation.Loop.ONCE, false, Map.of());
	private static final List<Float> SPEEDS = List.of(1F, 0.5F, 0.25F, 0.1F);

	enum Tab {
		BONES, HIT, MOVE
	}

	record Pose(Animation animation, float seconds, Vec3 spot, @Nullable Vec3 enemy) {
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
	private final Saving saving = new Saving();
	@Nullable
	private Component message;
	private List<Band> bands = List.of();
	private final MoveKeys moveKeys = new MoveKeys(this);
	private final Shortcuts shortcuts = new Shortcuts(this, picker);
	@Nullable
	private Flight flight;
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
		bottom.layout(l -> l.widthPercent(100)).addChildren(new Divider(false, by -> {
			if (!whole()) timelineHeight(Math.max(timeline.getSizeHeight() - by, 42));
		}), transport, timeline);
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
		timeline.layout(l -> l.height(whole() ? 45 : picked == 0 ? Math.min(height * 0.45F, 167) : Math.min(picked, height * 0.7F)));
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
		saving.reloaded();
		clips.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(json(open.file(), open.name())));
		attacks.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		List<Entry> entries = Entry.all();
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
	private Entry find(List<Entry> entries, Entry old) {
		return entries.stream().filter(entry -> entry.id().equals(old.id()) && Objects.equals(entry.move(), old.move())).findFirst()
			.or(() -> Optional.of(old).filter(this::onlyHere))
			.or(() -> entries.stream().filter(entry -> old.move() != null && old.move().equals(entry.move())).findFirst())
			.or(() -> entries.stream().filter(entry -> entry.id().equals(old.id())).findFirst()).orElse(null);
	}

	private boolean onlyHere(Entry entry) {
		Attack open = entry.move() == null ? null : attacks.get(entry.move().withPrefix(Moves.MOVES));
		return open != null && open.dirty() && open.plays(entry.id()) && (clips.containsKey(entry.id()) || json(entry.file(), entry.name()) != null);
	}

	@Nullable
	private static JsonElement json(ResourceLocation file, String name) {
		return ClientAnimations.files().get(file) instanceof JsonObject object && object.get("animations") instanceof JsonObject list ? list.get(name) : null;
	}

	void open(Entry picked) {
		boolean same = picked.equals(entry);
		entry = last = picked;
		Clip opened = clip(picked);
		if (opened != clip) {
			clip = opened;
			time = Math.min(time, length());
			if (!saving.busy()) message = null;
		}
		ResourceLocation file = picked.move() == null ? null : picked.move().withPrefix(Moves.MOVES);
		attack = file == null ? null : attacks.computeIfAbsent(file, f -> new Attack(f, moves.files().get(f).getAsJsonObject()));
		findBands();
		if (band() == null || !band().hit()) bands.stream().filter(Band::hit).findFirst().ifPresent(band -> hitPhase = band.phase());
		refresh();
		if (!same) fit();
	}

	private Clip clip(Entry of) {
		return clips.computeIfAbsent(of.id(), id -> new Clip(of.file(), of.name(), json(of.file(), of.name()).getAsJsonObject()));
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

	boolean canOpen(ResourceLocation id) {
		return animations.contains(id) || clips.containsKey(id);
	}

	boolean isPlaying() {
		return playing;
	}

	int movePhase() {
		return movePhase;
	}

	boolean mouseDown() {
		return pressed != null;
	}

	MoveKeys moveKeys() {
		return moveKeys;
	}

	boolean onPhase(Band band) {
		return tab == Tab.MOVE && band.phase() == movePhase;
	}

	void movePhase(int phase) {
		bands.stream().filter(band -> band.phase() == phase).findFirst().ifPresent(band -> scrub(band.from()));
		pickPhase(Math.max(0, phase));
	}

	void pickPhase(int phase) {
		movePhase = phase;
		refreshValues();
	}

	boolean changeMove(Supplier<String> edit) {
		String refused = edit.get();
		if (!saving.busy()) message = refused == null ? null : Component.literal(refused);
		leaveUnused();
		refreshValues();
		return refused == null;
	}

	void ownFirstPerson() {
		Move.Phase phase = attack.move().phases().get(movePhase);
		ResourceLocation own = phase.model() ? phase.firstPerson() : null;
		float at = time - flight.starts()[movePhase] / 20F;
		if (own == null) {
			Clip from = clip(entry(phase.animation()));
			String name = from.name() + ".first_person";
			Clip made = from.copy(name);
			for (int i = 2; shown(made.animation().id()) != null; i++) made = from.copy(name + i);
			own = made.animation().id();
			clips.put(own, made);
			JsonObject view = Attack.ownBody(own);
			if (!changeMove(() -> attack.firstPerson(movePhase, view))) return;
		}
		tab(Tab.BONES);
		open(entry(own));
		scrub(at);
		throughEyes = true;
		showView();
	}

	private void leaveUnused() {
		if (clip == null || !isUnused(clip)) return;
		int last = attack.move().phases().size() - 1;
		Entry plays = plays(Math.min(movePhase, last));
		if (plays == null) plays = plays(last);
		if (plays != null) open(plays);
	}

	private boolean isUnused(Draft draft) {
		return draft instanceof Clip open && open.isNew() && attacks.values().stream().noneMatch(other -> other.plays(open.animation().id()));
	}

	void addPhase() {
		if (changeMove(() -> attack.addPhase(movePhase))) movePhase(movePhase + 1);
	}

	void toggleHit() {
		if (attack.hit(movePhase) != null) {
			changeMove(() -> attack.removeHit(movePhase));
		} else if (changeMove(() -> attack.addHit(movePhase))) {
			tab(Tab.HIT);
			hitPhase(movePhase);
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
			if (id != null) return entry(id);
		}
		return null;
	}

	@Nullable
	private Entry entry(ResourceLocation id) {
		List<Entry> playing = Entry.all().stream().filter(other -> other.id().equals(id)).toList();
		return playing.stream().filter(other -> attack.move().id().equals(other.move())).findFirst()
			.or(() -> playing.stream().findFirst().map(other -> new Entry(id, other.file(), other.name(), attack.move().id(), entry.group(), Component.literal(id.getPath()))))
			.or(() -> Optional.ofNullable(clips.get(id)).map(open -> new Entry(id, open.file(), open.name(), attack.move().id(), entry.group(), Component.literal(id.getPath())))).orElse(null);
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
		return reach(shownHit());
	}

	float reach(Move.Hit hit) {
		LocalPlayer self = Minecraft.getInstance().player;
		return Hits.reach(self, moves.weapon(self.getMainHandItem()), hit);
	}

	void tab(Tab picked) {
		if (tab == picked) return;
		Tab old = tab;
		float at = time;
		int phase = bands.isEmpty() ? -1 : bands.getFirst().phase();
		Entry plays = null;
		if (whole()) {
			phase = started(flight.phase(time * 20));
			at = phase < 0 ? 0 : time - flight.starts()[phase] / 20F;
			Move.Phase playing = phase < 0 ? null : attack.move().phases().get(phase);
			boolean open = playing != null && (entry.id().equals(playing.animation()) || entry.id().equals(playing.firstPerson()));
			plays = open ? entry : plays(phase);
		}
		if (old == Tab.BONES) thirdPerson.zoomBack(false);
		tab = picked;
		findBands();
		if (plays != null) open(plays);
		arrange();
		if (whole()) {
			time = phase < 0 ? 0 : Math.min(flight.starts()[phase] / 20F + at, length());
			movePhase = Math.max(0, flight.phase(time * 20));
		} else {
			time = Mth.clamp(at, 0, length());
		}
		refreshValues();
		if (old != Tab.BONES) thirdPerson.zoomBack(true);
		fit();
	}

	private void fit() {
		if (whole()) thirdPerson.fit(flight);
		else thirdPerson.fit(shownHit());
	}

	boolean whole() {
		return tab == Tab.MOVE && flight != null;
	}

	Flight flight() {
		return flight;
	}

	double peak() {
		return flight.peak();
	}

	private int started(int phase) {
		while (phase >= 0 && attack.move().phases().get(phase).played() == null) phase--;
		return phase;
	}

	Pose pose() {
		if (!whole()) return new Pose(animation(), time, Vec3.ZERO, null);
		float tick = time * 20;
		int phase = started(flight.phase(tick));
		Move.Phase playing = phase < 0 ? null : attack.move().phases().get(phase);
		ResourceLocation id = playing == null ? null : throughEyes && playing.firstPerson() != null ? playing.firstPerson() : playing.animation();
		Animation shown = id == null ? null : shown(id);
		float seconds = phase < 0 ? 0 : time - flight.starts()[phase] / 20F;
		if (shown == null || shown.loop() == Animation.Loop.ONCE && seconds > shown.length()) shown = NOTHING;
		return new Pose(shown, shown.wrap(seconds), flight.spot(tick), flight.enemy(tick));
	}

	@Nullable
	Animation shown(ResourceLocation id) {
		return clips.containsKey(id) ? clips.get(id).animation() : ClientAnimations.animation(id);
	}

	Vec3 phaseEnd() {
		return flight.spots().get(flight.starts()[movePhase + 1]);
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
		if (!saving.busy()) message = null;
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
		return whole() ? flight.end() / 20F : Math.max(0.05F, animation().length());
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
		if (whole()) movePhase = moveKeys.under(time);
		refreshNumbers();
	}

	void play(boolean on) {
		if (playing && !on) time = Math.min(Timeline.snap(time, 0.025F), length());
		if (on && time >= length()) time = 0;
		if (playing && whole()) movePhase = moveKeys.under(time);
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
		if (!saving.busy()) message = null;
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
		if (whole()) {
			moveKeys.delete();
			return;
		}
		if (onAttack()) {
			deleteHitKey();
			return;
		}
		if (clip != null) changed(() -> clip.delete(bone, kind, time));
	}

	void copyPose() {
		if (clip == null) return;
		tab(Tab.BONES);
		copied = clip.pose(time);
	}

	void pastePose() {
		if (clip == null || copied == null) return;
		play(false);
		changed(() -> clip.paste(copied, time));
	}

	void keyPose() {
		if (whole()) {
			moveKeys.add();
			return;
		}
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

	@Nullable
	private Draft editing() {
		return onAttack() ? attack : clip;
	}

	void undo() {
		if (editing() == null) return;
		modularUI.clearFocus();
		editing().undo();
		undone();
	}

	void redo() {
		if (editing() == null) return;
		modularUI.clearFocus();
		editing().redo();
		undone();
	}

	private void undone() {
		time = Math.min(time, length());
		if (!saving.busy()) message = null;
		leaveUnused();
		refreshValues();
	}

	void save() {
		List<Draft> drafts = toSave();
		if (saving.busy() || drafts.isEmpty()) return;
		message = saving.start(drafts);
		refreshValues();
	}

	private List<Draft> toSave() {
		Stream<Clip> made = attack == null ? Stream.empty() : clips.values().stream().filter(open -> open.isNew() && attack.plays(open.animation().id()));
		return Stream.concat(made, Stream.of(clip, attack).filter(Objects::nonNull)).distinct().filter(draft -> draft.dirty() && !isUnused(draft)).toList();
	}

	@Override
	public void result(EditorFiles.Result result) {
		Component said = saving.result(result);
		if (said == null) return;
		message = said;
		refreshValues();
	}

	private void arrange() {
		timelineHeight(timelineHeight);
		trail.setDisplay(!throughEyes && !whole());
	}

	private void refresh() {
		findBands();
		arrange();
		timeline.rebuild();
		refreshValues();
	}

	private void findBands() {
		flight = attack == null ? null : Flight.of(attack.move(), attackSpeed(), Flight.jump(attack.move().id(), moves.weapons()));
		bands = clip == null || attack == null ? List.of() : whole() ? Band.whole(attack.move(), flight) : Band.of(animation().id(), attack.move());
	}

	private void refreshValues() {
		findBands();
		if (attack != null && !attack.hits().contains(hitPhase) && !attack.hits().isEmpty()) hitPhase = attack.hits().getFirst();
		if (attack != null) movePhase = Math.min(movePhase, attack.move().phases().size() - 1);
		timeline.showPhases();
		time = Math.min(time, length());
		thirdPerson.target(kind, tab);
		refreshPanel();
		boolean dirty = !toSave().isEmpty();
		status.setText(message != null ? message : dirty ? Component.translatable("ucm.animator.unsaved") : Component.empty());
		picker.name(entry == null ? Component.translatable("ucm.animator.none") : Component.translatable(dirty ? "ucm.animator.open.unsaved" : "ucm.animator.open", entry.group(), entry.label()));
		save.setActive(dirty && !saving.busy());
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
		note.setText(clip != null && throughEyes ? firstPerson.note() : Component.empty());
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
				if (repeat || !whole() && animation().loop() == Animation.Loop.LOOP) {
					time %= length();
				} else {
					play(false);
					time = length();
				}
			}
			if (whole()) movePhase = moveKeys.under(time);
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
			thirdPerson.release();
			moveKeys.release();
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
			if (Screen.hasControlDown() && (shortcuts.control(key) || !typing && shortcuts.pose(key))) return true;
			if (!typing && shortcuts.single(key)) return true;
			if (key == GLFW.GLFW_KEY_ENTER) endDrags();
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	void jump(boolean forward) {
		if (clip == null) return;
		TreeSet<Float> keys = new TreeSet<>();
		if (whole()) keys.addAll(moveKeys.times());
		else if (shownHit() != null && band() != null) attack.times(hitPhase).forEach(at -> keys.add(band().time(at)));
		else clip.tracks().forEach(track -> keys.addAll(clip.times(track.bone(), track.kind())));
		Float key = forward ? keys.higher(time + 0.0005F) : keys.lower(time - 0.0005F);
		if (key != null) scrub(key);
	}

	private List<Draft> unsaved() {
		return Stream.concat(clips.values().stream(), attacks.values().stream()).filter(draft -> draft.dirty() && !isUnused(draft)).toList();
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
