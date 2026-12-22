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
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class AnimationScreen extends ModularUIScreen implements EditorClient.Listener {
	static final Animation NOTHING = new Animation(ResourceLocation.withDefaultNamespace("empty"), 1, Animation.Loop.ONCE, false, Map.of(), null, false);
	private static final List<Float> SPEEDS = List.of(1F, 0.5F, 0.25F, 0.1F);

	private static final Map<EntityType<?>, Entry> LAST = new HashMap<>();
	private static boolean repeat;
	private static float sideWidth = 150, timelineHeight;
	private static final int WIDE_TIMELINE = 440;

	@Nullable
	private static Map<Clip.Track, float[]> copied;

	private final UIElement root;
	final Drafts drafts = new Drafts();
	private final Picker picker = new Picker(this, drafts);
	private final Label status = new Label();
	private final Button save = new Button(), undo = new Button(), redo = new Button(), play = new Button();
	private final Button theme = Themes.button(this::refresh);
	private final ScrollerView scroller = new ScrollerView();
	private final Button bones = new Button(), hits = new Button(), moving = new Button();
	private final UIElement bottom = new UIElement(), left = new UIElement();
	private final PreviewPlayer player = new PreviewPlayer(Minecraft.getInstance().player);
	private final Who who = new Who(this, player);
	private final Stage stage = new Stage(this, player, status);
	private final ThirdPersonView thirdPerson = stage.thirdPerson;
	private final CopyPanel copyPanel;
	private final Inspector inspector;
	private final AttackPanel attackPanel;
	private final PhasePanel phasePanel;
	private final Timeline timeline;

	private final Saving saving = drafts.saving;
	@Nullable
	private Entry entry;
	@Nullable
	private Clip clip;
	@Nullable
	private Attack attack;
	private Tab tab = Tab.BONES;
	private int hitPhase, movePhase;
	@Nullable
	private List<Draft> pressed;
	private int pressedButton;
	@Nullable
	private Component message;
	private List<Band> bands = List.of();
	private final MoveKeys moveKeys = new MoveKeys(this);
	private final HitKeys hitKeys = new HitKeys(this);
	private final Shortcuts shortcuts = new Shortcuts(this, picker);
	@Nullable
	private Flight flight;
	private String bone = "right_arm";
	private Kind kind = Kind.ROTATION;
	private float time;
	private float speed = 1;
	private boolean playing;
	private long lastFrame;
	@Nullable
	private Dialog dialog;

	private AnimationScreen(UIElement root) {
		super(Themes.ui(root), Component.translatable("ucm.animator.title"));
		this.root = root;
		EditorClient.listener = this;
		copyPanel = new CopyPanel(this, drafts);
		inspector = new Inspector(this, thirdPerson.aim);
		attackPanel = new AttackPanel(this);
		phasePanel = new PhasePanel(this);
		timeline = new Timeline(this);

		picker.layout(l -> l.flex(1));
		undo.setText("ucm.animator.undo").setOnClick(e -> undo()).style(s -> s.tooltips(Component.literal("Ctrl+Z")));
		redo.setText("ucm.animator.redo").setOnClick(e -> redo()).style(s -> s.tooltips(Component.literal("Ctrl+Y")));
		save.setText("ucm.editor.save").setOnClick(e -> save()).style(s -> s.tooltips(Component.literal("Ctrl+S")));
		UIElement top = row().addChildren(who, picker, undo, redo, save, theme, new Button().setText("ucm.editor.close").setOnClick(e -> onClose()));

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

		bones.setText("ucm.animator.tab.bones").setOnClick(e -> tab(Tab.BONES)).layout(l -> l.flexGrow(1)).style(s -> s.tooltips(Component.translatable("ucm.animator.tab.bones.tooltip")));
		hits.setText("ucm.animator.tab.attack").setOnClick(e -> tab(Tab.HIT)).layout(l -> l.flexGrow(1)).style(s -> s.tooltips(Component.translatable("ucm.animator.tab.attack.tooltip")));
		moving.setText("ucm.animator.tab.move").setOnClick(e -> tab(Tab.MOVE)).layout(l -> l.flexGrow(1)).style(s -> s.tooltips(Component.translatable("ucm.animator.tab.move.tooltip")));
		scroller.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		scroller.addScrollViewChild(copyPanel).addScrollViewChild(inspector).addScrollViewChild(attackPanel).addScrollViewChild(phasePanel).layout(l -> l.widthPercent(100).flex(1));
		float least = Math.max(120, Stream.of("bones", "attack", "move").mapToInt(tab -> Minecraft.getInstance().font.width(Component.translatable("ucm.animator.tab." + tab)) + 12).sum() + 6);
		UIElement side = new UIElement().layout(l -> l.width(sideWidth).minWidth(least).maxWidthPercent(60).heightPercent(100).gapAll(3)).addChildren(row().addChildren(bones, hits, moving), scroller);
		Divider divider = new Divider(true, by -> {
			sideWidth = Mth.clamp(side.getSizeWidth() - by, least, getModularUI().getWidth() * 0.6F);
			side.layout(l -> l.width(sideWidth));
		});
		UIElement middle = new UIElement().layout(l -> l.widthPercent(100).flex(1).flexDirection(FlexDirection.ROW)).addChildren(left, divider, side);
		root.addClasses("panel_bg", "ucm_editor").layout(l -> l.widthPercent(100).heightPercent(100).gapAll(3)).addChildren(top, middle);

		play(false);
		reopen();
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
		timeline.rebuild();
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

	void pick(@Nullable EntityType<?> picked) {
		if (picked == mob()) return;
		tab(Tab.BONES);
		scrub(0);
		who.become(picked);
		reopen();
	}

	private void reopen() {
		List<String> all = preview().bones();
		if (!all.isEmpty() && !all.contains(bone)) bone = all.getFirst();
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

	boolean hasOwn(EntityType<?> type) {
		return drafts.hasOwn(type);
	}

	void show(Dialog asking) {
		dialog = asking;
		dialog.show(root);
		dialog.style(s -> s.zIndex(2));
	}

	boolean make(String name) {
		Clip made = drafts.make(who.file(), name);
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
		return rows();
	}

	private List<Entry> rows() {
		List<Entry> entries = mob() == null ? Entry.all(drafts) : Entry.all(mob(), EditorClient.mobAttacks, drafts);
		picker.entries(entries);
		return entries;
	}

	private void reload() {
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
		attack = null;
		refresh();
	}

	void open(Entry picked) {
		boolean same = picked.equals(entry);
		entry = picked;
		LAST.put(mob(), picked);
		attack = picked.move() == null ? null : drafts.attack(picked.move());
		openVersion();
		if (hitBand() == null || !hitBand().hit()) bands.stream().filter(Band::hit).findFirst().ifPresent(band -> hitPhase = band.phase());
		refresh();
		if (!same) fit();
	}

	void openVersion() {
		ResourceLocation own = stage.throughEyes() ? ownVersion(phase(phase())) : null;
		Clip opened = entry == null ? null : drafts.clip(own != null ? own : entry.id());
		if (opened == clip) {
			refreshValues();
			return;
		}
		clip = opened;
		if (!saving.busy()) message = null;
		refresh();
	}

	@Nullable
	ResourceLocation ownVersion(@Nullable Move.Phase phase) {
		return phase == null || phase.firstPerson() == null || !drafts.canOpen(phase.firstPerson()) ? null : phase.firstPerson();
	}

	private int phase() {
		if (attack == null) return -1;
		List<Move.Phase> phases = attack.move().phases();
		int at = started(Math.min(movePhase, phases.size() - 1));
		if (at >= 0 && entry.id().equals(phases.get(at).played())) return at;
		return IntStream.range(0, phases.size()).filter(i -> entry.id().equals(phases.get(i).played())).findFirst().orElse(-1);
	}

	@Nullable
	Move.Phase phase(int phase) {
		return phase < 0 ? null : attack.move().phases().get(phase);
	}

	boolean onlyHands() {
		Move.Phase phase = phase(phase());
		return tab == Tab.BONES && phase != null && phase.animation() == null;
	}

	boolean inFirstPerson() {
		return mob() == null && (stage.throughEyes() || onlyHands());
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

	@Nullable
	Attack attack() {
		return attack;
	}

	boolean onAttack() {
		return tab != Tab.BONES;
	}

	boolean onHits() {
		return tab == Tab.HIT;
	}

	List<ResourceLocation> animations() {
		return drafts.animations();
	}

	boolean canOpen(ResourceLocation id) {
		return drafts.canOpen(id);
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

	HitKeys hitKeys() {
		return hitKeys;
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
		follow();
		refreshValues();
		return refused == null;
	}

	void ownFirstPerson(int phase) {
		Move.Phase playing = phase(phase);
		float at = whole() ? time - flight.starts()[phase] / 20F : time;
		if (!playing.model() || playing.firstPerson() == null) {
			JsonObject view = Attack.ownBody(drafts.copy(drafts.clip(playing.animation())).animation().id());
			if (!changeMove(() -> attack.firstPerson(phase, view))) return;
		}
		tab(Tab.BONES);
		movePhase = phase;
		open(entry(playing.animation()));
		look(true);
		scrub(at);
	}

	private void follow() {
		List<Entry> rows = rows();
		if (attack != null && phase() < 0) {
			int last = attack.move().phases().size() - 1;
			Entry plays = plays(Math.min(movePhase, last));
			if (plays == null) plays = plays(last);
			if (plays != null) {
				open(plays);
				return;
			}
		} else if (entry != null) {
			entry = drafts.find(rows, entry);
		}
		openVersion();
	}

	void addPhase() {
		if (changeMove(() -> attack.addPhase(movePhase))) movePhase(movePhase + 1);
	}

	void toggleHit() {
		if (!attack.move().phases().get(movePhase).hits().isEmpty()) {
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
		Entry plays = hitBand() == null ? plays(phase) : null;
		if (plays != null) {
			movePhase = phase;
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
		Entry row = new Entry(id, attack.move().id(), entry.weapon(), entry.group(), entry.slot(), null, null);
		if (picker.entries().contains(row)) return row;
		if (!drafts.canOpen(id)) return null;
		return new Entry(id, row.move(), row.weapon(), row.group(), row.slot(), attack.move().phases().stream().filter(phase -> id.equals(phase.played())).findFirst().orElseThrow().name(), null);
	}

	@Nullable
	Band hitBand() {
		return bands.stream().filter(band -> band.phase() == hitPhase).findFirst().orElse(null);
	}

	@Nullable
	Move.Hit shownHit() {
		return tab == Tab.HIT && attack != null && attack.hits().contains(hitPhase) ? attack.hit(hitPhase, hitKeys.box()) : null;
	}

	boolean onBlade() {
		return shownHit() != null && shownHit().area().shape() == Move.Shape.BLADE;
	}

	boolean inHit(float time) {
		return hitBand() != null && time >= hitBand().from() - 0.0005F && time < hitBand().to() + 0.0005F;
	}

	boolean bladeHits(Move.Hit hit, float time) {
		return onBlade() && inHit(time) && hit.active(hitBand().progress(time), hitBand().progress(time)) && entry.id().equals(attack.move().phases().get(attack.move().swing(hitPhase)).animation());
	}

	float reach(Move.Hit hit) {
		return Hits.reach(player.armed(), drafts.moves().weapon(player.getMainHandItem()), hit);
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
			plays = playing != null && entry.id().equals(playing.played()) ? entry : plays(phase);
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

	private int started(int phase) {
		while (phase >= 0 && attack.move().phases().get(phase).played() == null) phase--;
		return phase;
	}

	Pose pose(boolean eyes) {
		float tick = time * 20;
		int at = whole() ? started(flight.phase(tick)) : phase();
		Move.Phase playing = phase(at);
		ResourceLocation id = playing != null ? playing.animation() : whole() || entry == null ? null : entry.id();
		if (eyes && ownVersion(playing) != null) id = playing.firstPerson();
		Animation shown = id == null ? null : drafts.shown(id);
		float seconds = !whole() ? time : at < 0 ? 0 : time - flight.starts()[at] / 20F;
		if (shown == null || whole() && shown.loop() == Animation.Loop.ONCE && seconds > shown.length()) {
			shown = NOTHING;
			at = -1;
		}
		if (!whole()) return new Pose(shown, Math.min(seconds, shown.length()), at, Vec3.ZERO, null);
		return new Pose(shown, shown.wrap(seconds), at, flight.spot(tick), flight.enemy(tick));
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

	double attackSpeed() {
		return player.armed().getAttributeValue(Attributes.ATTACK_SPEED);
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
		if (copyPanel.asksFirst()) return;
		edit.run();
		time = Math.min(time, length());
		if (!saving.busy()) message = null;
		refreshValues();
	}

	boolean moveKeys(List<Clip.Track> tracks, float from, float to) {
		if (clip == null || from == to || tracks.isEmpty() || copyPanel.asksFirst() || !clip.move(tracks, from, to)) return false;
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
			hitKeys.delete();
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
			hitKeys.add();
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
		boolean made = clip != null && clip.isNew() && !clip.canUndo() && attack != null && attack.lastAdded(clip.animation().id());
		return drafts.newest(attack, onAttack() || made ? attack : clip, Draft::canUndo);
	}

	@Nullable
	private Draft redoing() {
		return drafts.newest(attack, onAttack() || phase() >= 0 && drafts.isNew(attack.nextAdded(phase())) ? attack : clip, Draft::canRedo);
	}

	void undo() {
		if (editing() == null) return;
		modularUI.clearFocus();
		endDrags();
		if (phasePanel.weapons.canUndo(editing())) phasePanel.weapons.undo(editing());
		else if (drafts.canRemove(clip, who.file())) {
			drafts.remove(clip);
			reload();
		} else {
			editing().undo();
			undone();
		}
	}

	void redo() {
		modularUI.clearFocus();
		endDrags();
		if (phasePanel.weapons.canRedo(redoing())) phasePanel.weapons.redo();
		else if (redoing() != null && redoing().canRedo()) {
			redoing().redo();
			undone();
		} else if (drafts.canPutBack(who.file())) openNew(drafts.putBack());
	}

	private void undone() {
		time = Math.min(time, length());
		if (!saving.busy()) message = null;
		follow();
		refreshValues();
	}

	void save() {
		List<Draft> unsaved = drafts.unsaved();
		if (!saving.busy() && !unsaved.isEmpty()) say(saving.start(unsaved));
	}

	@Override
	public void result(int batch, EditorFiles.Result result) {
		Component said = saving.result(batch, result);
		if (said != null) say(said);
	}

	void say(Component said) {
		message = said;
		refreshValues();
	}

	private void arrange() {
		timelineHeight(timelineHeight);
		stage.refresh();
	}

	private void refresh() {
		findBands();
		arrange();
		timeline.rebuild();
		refreshValues();
	}

	private void findBands() {
		if (clip != null && entry.goal() != null) {
			flight = null;
			bands = Band.of(entry.goal(), entry.id(), animation().length());
			return;
		}
		flight = attack == null ? null : Flight.of(attack.move(), attackSpeed(), Flight.jump(attack.move().id(), drafts.weapons()));
		bands = clip == null || attack == null ? List.of() : whole() ? Band.whole(attack.move(), flight, attackSpeed()) : Band.of(phase(), attack.move(), attackSpeed());
	}

	void refreshValues() {
		stage.refreshItem();
		findBands();
		if (attack != null && !attack.hits().contains(hitPhase) && !attack.hits().isEmpty()) hitPhase = attack.hits().getFirst();
		if (attack != null) movePhase = Math.min(movePhase, attack.move().phases().size() - 1);
		timeline.showPhases();
		time = Math.min(time, length());
		thirdPerson.target(kind, tab);
		refreshPanel();
		boolean dirty = !drafts.toSave(clip, attack).isEmpty();
		boolean unsaved = !drafts.unsaved().isEmpty();
		status.setText(message != null ? message : unsaved ? Component.translatable("ucm.animator.unsaved") : Component.empty());
		picker.name(entry == null ? Component.translatable(mob() == null ? "ucm.animator.none" : "ucm.animator.none.mob") : Component.translatable(dirty ? "ucm.animator.open.unsaved" : "ucm.animator.open", entry.group(), entry.title(drafts)));
		save.setActive(unsaved && !saving.busy());
		undo.setActive(editing() != null && (editing().canUndo() || phasePanel.weapons.canUndo(editing()) || drafts.canRemove(clip, who.file())));
		redo.setActive(redoing() != null && redoing().canRedo() || phasePanel.weapons.canRedo(redoing()) || drafts.canPutBack(who.file()));
	}

	private void refreshPanel() {
		Themes.mark(bones, tab == Tab.BONES);
		Themes.mark(hits, tab == Tab.HIT);
		Themes.mark(moving, tab == Tab.MOVE);
		hits.setDisplay(mob() == null);
		moving.setDisplay(mob() == null);
		inspector.setDisplay(tab == Tab.BONES);
		attackPanel.setDisplay(tab == Tab.HIT);
		phasePanel.setDisplay(tab == Tab.MOVE);
		refreshNumbers();
	}

	private void refreshNumbers() {
		stage.refreshNote();
		copyPanel.refresh();
		switch (tab) {
			case BONES -> inspector.refresh();
			case HIT -> attackPanel.refresh();
			case MOVE -> phasePanel.refresh();
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (drafts.outdated()) reload();
		Component late = saving.tick();
		if (late != null) say(late);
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
			pressed = Stream.of(clip, attack, phasePanel.weapon()).filter(Objects::nonNull).toList();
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
		if (phasePanel.weapon() != null) phasePanel.weapon().endDrag();
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		boolean asking = dialog != null && dialog.getParent() != null;
		if (!asking && pressed != null && key != GLFW.GLFW_KEY_ESCAPE) return true;
		SearchList open = SearchList.open();
		if (open != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE) open.hide();
			else if (key == GLFW.GLFW_KEY_ENTER) open.pickFirst();
			else return super.keyPressed(key, scanCode, modifiers);
			return true;
		}
		if (!asking) {
			boolean typing = modularUI.getFocusedElement() instanceof TextField;
			if (!typing) endDrags();
			if (Screen.hasControlDown() && (shortcuts.control(key) || !typing && shortcuts.pose(key))) return true;
			if (!typing && shortcuts.single(key)) return true;
			if (key == GLFW.GLFW_KEY_ENTER) endDrags();
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	@Override
	public void onClose() {
		if (dialog != null && dialog.getParent() != null) {
			dialog.close();
			return;
		}
		if (saving.busy()) {
			saving.then(this::closeSaved);
			say(Component.translatable("ucm.animator.save.closing"));
			return;
		}
		List<String> unsaved = drafts.unsavedNames();
		if (unsaved.isEmpty()) super.onClose();
		else show(Dialogs.unsaved(unsaved, () -> {
			save();
			saving.then(this::closeSaved);
		}, () -> {
			drafts.clear();
			super.onClose();
		}));
	}

	private void closeSaved() {
		if (dialog != null && dialog.getParent() != null) dialog.close();
		onClose();
	}

	@Override
	public void removed() {
		if (EditorClient.listener == this) EditorClient.listener = null;
		EditorClient.DRAFTS.addAll(drafts.unsaved());
		super.removed();
	}
}
