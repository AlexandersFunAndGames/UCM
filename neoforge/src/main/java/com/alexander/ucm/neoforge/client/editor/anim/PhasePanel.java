package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;

final class PhasePanel extends UIElement {
	private static final int NAMES = 56;
	private static final String[] PUSH = {"forward", "up", "right"};
	private static final ResourceLocation KEEP = ResourceLocation.withDefaultNamespace("keep");
	private static final ResourceLocation STOP = ResourceLocation.withDefaultNamespace("stop");
	private static final List<String> STATES = List.of("any", "yes", "no");
	private static final List<String> LENGTHS = List.of("phases", "speed", "fixed");

	private final AnimationScreen screen;
	private final Label title = new Label(), none = new Label(), moving = new Label(), height = new Label();
	private final UIElement all = new UIElement();
	private final Selector<Integer> phases = new Selector<>();
	private List<String> listed = List.of();
	private final TextField name = new TextField(), attackName = new TextField();
	private ResourceLocation placeholderFor;
	private final NumberRow ticks, steer, cooldown, lengthTicks;
	private final Selector<String> length = new Selector<>();
	private final EffectPicker sound;
	private final WeaponPane weapons;
	private final NumberRow[] push = new NumberRow[3];
	private final Selector<ResourceLocation> animation = new Selector<>();
	private final Selector<JsonElement> firstPerson = new Selector<>();
	private final Button own = new Button();
	private final UIElement views;
	private final Map<Toggle, Function<Move.Phase, Boolean>> flags = new LinkedHashMap<>();
	private final Toggle hitAgain;
	private final Toggle early = new Toggle();
	private final Selector<Easing> easing = new Selector<>();
	private final UIElement eased;
	private final Button delete = new Button(), key = new Button(), hit = new Button();
	private final Selector<Integer> branches = new Selector<>();
	private final Selector<Move.Trigger> on = new Selector<>();
	private final Selector<ResourceLocation> then = new Selector<>();
	private final Map<String, Selector<String>> states = new LinkedHashMap<>();
	private final NumberRow after, before, held, hits, within;
	private final UIElement branchFields = new UIElement();
	private final Button upBranch = new Button(), downBranch = new Button(), deleteBranch = new Button();
	private List<Component> listedBranches = List.of();
	private int branch, branchesOf = -1;
	@Nullable
	private Attack branchesIn;
	private Moves targetsOf;
	private List<ResourceLocation> targets = List.of();

	PhasePanel(AnimationScreen screen) {
		this.screen = screen;
		layout(l -> l.widthPercent(100));
		all.layout(l -> l.widthPercent(100).gapAll(3));
		for (Label text : List.of(none, moving, height)) {
			text.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
			text.layout(l -> l.widthPercent(100));
		}
		none.setText("ucm.animator.move.no_attack");
		phases.setCandidateUIProvider(phase -> new Label().setText(phaseName(phase)));
		phases.setOnValueChanged(screen::movePhase);
		phases.layout(l -> l.widthPercent(100)).style(s -> s.tooltips(Component.translatable("ucm.animator.phases.words")));
		attackName.setAnyString();
		attackName.setTextResponder(text -> {
			if (text.equals(screen.attack().name())) return;
			screen.attack().startDrag();
			screen.changeMove(() -> screen.attack().name(text));
		});
		attackName.layout(l -> l.flex(1));
		attackName.style(s -> s.tooltips(Component.translatable("ucm.animator.move.attack_name.tooltip")));
		name.setAnyString();
		name.setTextResponder(text -> {
			if (text.equals(phase().name())) return;
			screen.attack().startDrag();
			screen.changeMove(() -> screen.attack().rename(screen.movePhase(), text));
		});
		name.layout(l -> l.flex(1));
		ticks = row("ticks", 0.001F, 72000, value -> screen.attack().duration(screen.movePhase(), value));
		animation.setCandidateUIProvider(id -> new Label().setText(id == null || id.equals(KEEP) ? Component.translatable("ucm.animator.move.animation.keep") : Component.literal(id.getPath())));
		animation.setOnValueChanged(id -> screen.changeMove(() -> screen.attack().animation(screen.movePhase(), id.equals(KEEP) ? null : id)));
		animation.style(s -> s.tooltips(Component.translatable("ucm.animator.move.animation.tooltip")));
		animation.layout(l -> l.flex(1));
		firstPerson.setCandidateUIProvider(view -> new Label().setText(viewName(view)));
		firstPerson.setOnValueChanged(view -> screen.changeMove(() -> screen.attack().firstPerson(screen.movePhase(), view)));
		firstPerson.style(s -> s.tooltips(Component.translatable("ucm.animator.move.first_person.tooltip")));
		firstPerson.layout(l -> l.flex(1));
		own.setOnClick(e -> screen.ownFirstPerson(screen.movePhase()));
		own.style(s -> s.tooltips(Component.translatable("ucm.animator.move.first_person.own.tooltip")));
		own.layout(l -> l.widthPercent(100));
		views = new UIElement().layout(l -> l.widthPercent(100).gapAll(3)).addChildren(named("first_person", firstPerson), own);
		early.setText("ucm.animator.move.early_clicks").setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().earlyClicks(on)));
		early.style(s -> s.tooltips(Component.translatable("ucm.animator.move.early_clicks.tooltip")));
		early.layout(l -> l.widthPercent(100));
		cooldown = row("cooldown", 0, 72000, value -> screen.attack().cooldown(Math.round(value)));
		length.setCandidates(LENGTHS);
		length.setCandidateUIProvider(mode -> new Label().setText("ucm.animator.move.length." + (mode == null ? "phases" : mode)));
		length.setOnValueChanged(mode -> screen.changeMove(() -> screen.attack().length(length(mode), screen.attackSpeed())));
		length.style(s -> s.tooltips(Component.translatable("ucm.animator.move.length.tooltip")));
		length.layout(l -> l.flex(1));
		lengthTicks = row("length_ticks", 1, 72000, value -> screen.attack().length(Math.max(1, Math.round(value)), screen.attackSpeed()));
		sound = EffectPicker.sounds("ucm.animator.effect.none", "ucm.animator.move.sound.tooltip", id -> screen.changeMove(() -> screen.attack().phaseSound(screen.movePhase(), id)));
		weapons = new WeaponPane(screen);
		all.addChildren(title, named("attack_name", attackName), early, cooldown, named("length", length), lengthTicks, weapons.section, phases, named("name", name), ticks, named("animation", animation), views, named("sound", sound), moving);
		for (Direction.Axis axis : Direction.Axis.values()) {
			push[axis.ordinal()] = new NumberRow(Component.translatable("ucm.animator.move." + PUSH[axis.ordinal()]), NAMES, -64, 64, (value, typed) -> {
				if (typed) screen.attack().startDrag();
				if (keyed()) screen.moveKeys().set(screen.moveKeys().shown().with(axis, value));
				else screen.changeMove(() -> screen.attack().push(screen.movePhase(), impulse().with(axis, value)));
			});
			push[axis.ordinal()].style(s -> s.tooltips(Component.translatable("ucm.animator.move." + PUSH[axis.ordinal()] + ".tooltip")));
			all.addChild(push[axis.ordinal()]);
		}
		easing.setCandidates(Arrays.stream(Easing.values()).filter(e -> e != Easing.STEP && e != Easing.CATMULLROM).toList());
		easing.setCandidateUIProvider(e -> new Label().setText(Component.literal(Clip.name(e == null ? Easing.LINEAR : e))));
		easing.setOnValueChanged(e -> screen.moveKeys().ease(e));
		easing.layout(l -> l.flex(1));
		eased = line().addChildren(new Label().setText("ucm.animator.easing").layout(l -> l.width(NAMES)), easing);
		eased.style(s -> s.tooltips(Component.translatable("ucm.animator.move.easing.tooltip")));
		key.setOnClick(e -> {
			if (screen.moveKeys().current() == null) screen.moveKeys().add();
			else screen.moveKeys().delete();
		});
		key.layout(l -> l.widthPercent(100));
		all.addChildren(eased, key, height);
		flag("reset", phase -> phase.movement() != null && phase.movement().reset());
		steer = row("input", 0, 4, value -> screen.attack().steer(screen.movePhase(), value));
		all.addChild(steer);
		flag("turn", phase -> phase.movement() == null || phase.movement().turn());
		flag("carry", Move.Phase::carry);
		flag("land", Move.Phase::land);
		flag("combo", Move.Phase::combo);
		hitAgain = flag("hit_again", Move.Phase::hitAgain);
		branches.setCandidateUIProvider(i -> new Label().setText(branchName(i)));
		branches.setOnValueChanged(i -> {
			branch = i;
			refresh();
		});
		branches.layout(l -> l.widthPercent(100)).style(s -> s.tooltips(Component.translatable("ucm.animator.branch.tooltip")));
		Button addBranch = iconButton(new Button(), Themes.ADD, "add", this::addBranch);
		iconButton(upBranch, Themes.UP, "up", () -> shiftBranch(-1));
		iconButton(downBranch, Themes.DOWN, "down", () -> shiftBranch(1));
		iconButton(deleteBranch, Themes.REMOVE, "delete", () -> screen.changeMove(() -> screen.attack().deleteBranch(screen.movePhase(), branch)));
		on.setCandidates(List.of(Move.Trigger.values()));
		on.setCandidateUIProvider(trigger -> new Label().setText("ucm.animator.branch.on." + (trigger == null ? Move.Trigger.CLICK : trigger).name().toLowerCase(Locale.ROOT)));
		on.setOnValueChanged(trigger -> screen.changeMove(() -> screen.attack().branchOn(screen.movePhase(), branch, trigger)));
		on.style(s -> s.tooltips(Component.translatable("ucm.animator.move.on.tooltip")));
		on.layout(l -> l.flex(1));
		then.setCandidateUIProvider(id -> new Label().setText(id == null || id.equals(STOP) ? Component.translatable("ucm.animator.branch.stop") : Component.literal(id.getPath())));
		then.setOnValueChanged(id -> screen.changeMove(() -> screen.attack().branchTarget(screen.movePhase(), branch, id.equals(STOP) ? null : id)));
		then.style(s -> s.tooltips(Component.translatable("ucm.animator.move.then.tooltip")));
		then.layout(l -> l.flex(1));
		after = row("after", 0, 1, value -> screen.attack().branchAfter(screen.movePhase(), branch, value));
		before = row("before", 0, 1, value -> screen.attack().branchBefore(screen.movePhase(), branch, value));
		held = row("held", 0, 72000, value -> screen.attack().branchHeld(screen.movePhase(), branch, Math.round(value)));
		hits = row("hits", 0, 100, value -> screen.attack().branchRecentHits(screen.movePhase(), branch, Math.round(value)));
		within = row("within", 1, 72000, value -> screen.attack().branchWithin(screen.movePhase(), branch, Math.round(value)));
		branchFields.layout(l -> l.widthPercent(100).gapAll(3)).addChildren(named("on", on), named("then", then), after, before);
		for (String state : List.of("ground", "sprinting", "sneaking", "falling")) branchFields.addChild(named(state, condition(state)));
		branchFields.addChildren(held, hits, within);
		all.addChildren(line().addChildren(new Label().setText("ucm.animator.branches").layout(l -> l.flex(1)), addBranch, upBranch, downBranch, deleteBranch), branches, branchFields);
		Button add = new Button();
		add.setText("ucm.animator.move.add").setOnClick(e -> screen.addPhase());
		delete.setText("ucm.animator.move.delete").setOnClick(e -> screen.changeMove(() -> screen.attack().deletePhase(screen.movePhase())));
		hit.setOnClick(e -> screen.toggleHit());
		for (Button button : List.of(add, delete)) button.layout(l -> l.flex(1));
		hit.layout(l -> l.widthPercent(100));
		all.addChildren(hit, line().addChildren(add, delete));
		addChildren(none, all, weapons);
	}

	@Nullable
	Draft weapon() {
		return weapons.draft();
	}

	private int length(String mode) {
		if (mode.equals("phases")) return 0;
		return mode.equals("speed") ? Move.ATTACK_SPEED : Arrays.stream(screen.attack().move().durations(screen.attackSpeed())).sum();
	}

	private static UIElement line() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private static UIElement named(String key, UIElement field) {
		return line().addChildren(new Label().setText("ucm.animator.move." + key).layout(l -> l.width(NAMES)), field);
	}

	private NumberRow row(String key, float min, float max, Function<Float, String> set) {
		NumberRow row = new NumberRow(Component.translatable("ucm.animator.move." + key), NAMES, min, max, (value, typed) -> {
			if (typed) screen.attack().startDrag();
			screen.changeMove(() -> set.apply(value));
		});
		row.style(s -> s.tooltips(Component.translatable("ucm.animator.move." + key + ".tooltip")));
		return row;
	}

	private Selector<String> condition(String key) {
		Selector<String> selector = new Selector<String>().setCandidates(STATES);
		selector.setCandidateUIProvider(value -> new Label().setText("ucm.animator.branch." + (value == null ? "any" : value)));
		selector.setOnValueChanged(value -> screen.changeMove(() -> screen.attack().branchState(screen.movePhase(), branch, key, value.equals("any") ? null : value.equals("yes"))));
		selector.style(s -> s.tooltips(Component.translatable("ucm.animator.move." + key + ".tooltip")));
		selector.layout(l -> l.flex(1));
		states.put(key, selector);
		return selector;
	}

	private static Button iconButton(Button button, IGuiTexture icon, String name, Runnable click) {
		button.noText().addPreIcon(icon).setOnClick(e -> click.run());
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.branch." + name)));
		button.layout(l -> l.width(14));
		return button;
	}

	private static String stateName(@Nullable Boolean value) {
		return value == null ? "any" : value ? "yes" : "no";
	}

	private void addBranch() {
		int at = phase().branches().isEmpty() ? -1 : branch;
		if (!screen.changeMove(() -> screen.attack().addBranch(screen.movePhase(), at))) return;
		branch = at + 1;
		refresh();
	}

	private void shiftBranch(int by) {
		int from = branch;
		if (!screen.changeMove(() -> screen.attack().moveBranch(screen.movePhase(), from, from + by))) return;
		branch = from + by;
		refresh();
	}

	private Component branchName(@Nullable Integer index) {
		if (index == null || screen.attack() == null || index >= phase().branches().size()) return Component.empty();
		Move.Branch shown = phase().branches().get(index);
		Component target = shown.move() == null ? Component.translatable("ucm.animator.branch.stop") : Component.literal(shown.move().getPath());
		return Component.translatable("ucm.animator.branch.summary", Component.translatable("ucm.animator.branch.on." + shown.on().name().toLowerCase(Locale.ROOT)), target);
	}

	private void refreshBranches(Move.Phase phase) {
		List<Move.Branch> list = phase.branches();
		if (screen.movePhase() != branchesOf || screen.attack() != branchesIn) branch = 0;
		branchesOf = screen.movePhase();
		branchesIn = screen.attack();
		branch = Mth.clamp(branch, 0, Math.max(0, list.size() - 1));
		List<Component> names = IntStream.range(0, list.size()).mapToObj(this::branchName).toList();
		if (!names.equals(listedBranches)) branches.setCandidates(IntStream.range(0, list.size()).boxed().toList());
		listedBranches = names;
		branches.setDisplay(!list.isEmpty());
		branchFields.setDisplay(!list.isEmpty());
		deleteBranch.setActive(!list.isEmpty());
		upBranch.setActive(branch > 0);
		downBranch.setActive(branch < list.size() - 1);
		if (list.isEmpty()) return;
		Move.Branch picked = list.get(branch);
		Move.Conditions c = picked.conditions();
		branches.setSelected(branch, false);
		on.setSelected(picked.on(), false);
		if (targetsOf != ClientMoves.moves()) {
			targetsOf = ClientMoves.moves();
			targets = new ArrayList<>(targetsOf.moves().keySet().stream().sorted().toList());
			targets.addFirst(STOP);
		}
		List<ResourceLocation> targets = this.targets;
		if (picked.move() != null && !targets.contains(picked.move())) {
			targets = new ArrayList<>(targets);
			targets.add(picked.move());
		}
		if (!then.getCandidates().equals(targets)) then.setCandidates(targets);
		then.setSelected(picked.move() == null ? STOP : picked.move(), false);
		after.show(picked.after(), 0, 1, 0.05F, true);
		before.show(picked.before(), 0, 1, 0.05F, true);
		states.get("ground").setSelected(stateName(c.ground()), false);
		states.get("sprinting").setSelected(stateName(c.sprinting()), false);
		states.get("sneaking").setSelected(stateName(c.sneaking()), false);
		states.get("falling").setSelected(stateName(c.falling()), false);
		held.show(c.held(), 0, 60, 1, true);
		hits.show(c.recentHits(), 0, 10, 1, true);
		within.show(c.within(), 1, 200, 1, true);
		within.setDisplay(c.recentHits() > 0);
	}

	private Toggle flag(String key, Function<Move.Phase, Boolean> of) {
		Toggle toggle = new Toggle();
		toggle.setText("ucm.animator.move." + key).setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().flag(screen.movePhase(), key, on)));
		toggle.style(s -> s.tooltips(Component.translatable("ucm.animator.move." + key + ".tooltip")));
		toggle.layout(l -> l.widthPercent(100));
		flags.put(toggle, of);
		all.addChild(toggle);
		return toggle;
	}

	private Component viewName(@Nullable JsonElement view) {
		if (view == null || view.equals(Attack.BODY)) return Component.translatable("ucm.animator.move.first_person.same");
		if (view.equals(Attack.HANDS)) return Component.translatable("ucm.animator.move.first_person.vanilla");
		if (view instanceof JsonObject body) {
			String path = path(body.get("model")), made = phase().animation() == null ? "" : phase().animation().getPath() + ".first_person";
			return !made.isEmpty() && path.startsWith(made) ? Component.translatable("ucm.animator.move.first_person.own", path.substring(made.length())) : Component.literal(path);
		}
		return Component.translatable("ucm.animator.move.first_person.hands", path(view));
	}

	private static String path(JsonElement id) {
		return ResourceLocation.parse(id.getAsString()).getPath();
	}

	private void refreshViews(Attack attack, Move.Phase phase) {
		views.setDisplay(phase.animation() != null);
		if (phase.animation() == null) return;
		JsonElement view = attack.firstPerson(screen.movePhase());
		List<JsonElement> all = new ArrayList<>(List.of(Attack.BODY, Attack.HANDS));
		screen.animations().stream().filter(id -> !id.equals(phase.animation())).map(Attack::ownBody).forEach(all::add);
		if (!all.contains(view)) all.add(view);
		if (!firstPerson.getCandidates().equals(all)) firstPerson.setCandidates(all);
		firstPerson.setSelected(view, false);
		own.setText(view instanceof JsonObject ? "ucm.animator.move.first_person.open" : "ucm.animator.move.first_person.make");
		own.setActive(screen.canOpen(view instanceof JsonObject ? phase.firstPerson() : phase.animation()));
	}

	private Component phaseName(Integer phase) {
		return phase == null || screen.attack() == null || phase >= screen.attack().move().phases().size() ? Component.empty() : Component.literal(screen.attack().move().phases().get(phase).name());
	}

	private Move.Phase phase() {
		return screen.attack().move().phases().get(screen.movePhase());
	}

	private Vec3 impulse() {
		return phase().movement() == null ? Vec3.ZERO : phase().movement().impulse();
	}

	private boolean keyed() {
		return !screen.moveKeys().list().isEmpty();
	}

	void refresh() {
		Attack attack = screen.attack();
		none.setDisplay(attack == null);
		boolean pane = weapons.refresh();
		all.setDisplay(attack != null && !pane);
		if (attack == null || pane) return;
		Move move = attack.move();
		Move.Phase phase = phase();
		title.setText(Component.literal(move.id().getPath()));
		early.setOn(move.earlyClicks(), false);
		cooldown.show(move.cooldown(), 0, 200, 1, true);
		length.setSelected(move.length() == 0 ? "phases" : move.length() == Move.ATTACK_SPEED ? "speed" : "fixed", false);
		lengthTicks.setDisplay(move.length() > 0);
		if (move.length() > 0) lengthTicks.show(move.length(), 1, 100, 1, true);
		sound.current(attack.phaseSound(screen.movePhase()));
		List<String> names = move.phases().stream().map(Move.Phase::name).toList();
		if (!names.equals(listed)) phases.setCandidates(IntStream.range(0, names.size()).boxed().toList());
		listed = names;
		phases.setSelected(screen.movePhase(), false);
		if (!name.isFocused()) name.setText(phase.name(), false);
		if (!move.id().equals(placeholderFor)) {
			placeholderFor = move.id();
			attackName.textFieldStyle(s -> s.placeholder(Component.literal(Move.readable(move.id()))));
		}
		boolean component = attack.json().get("name") instanceof JsonObject;
		if (component == attackName.isActive()) {
			attackName.setActive(!component);
			attackName.style(s -> s.tooltips(Component.translatable("ucm.animator.move.attack_name." + (component ? "component" : "tooltip"))));
		}
		if (!attackName.isFocused()) attackName.setText(attack.name(), false);
		boolean weights = move.length() != 0;
		ticks.name(Component.translatable(weights ? "ucm.animator.move.weight" : phase.land() ? "ucm.animator.move.ticks.land" : "ucm.animator.move.ticks"));
		ticks.show(phase.duration(), weights ? 0.1F : 1, weights ? 20 : 60, weights ? 0.1F : 1, true);
		List<ResourceLocation> animations = new ArrayList<>(screen.animations());
		animations.addFirst(KEEP);
		if (phase.animation() != null && !animations.contains(phase.animation())) animations.add(phase.animation());
		if (!animation.getCandidates().equals(animations)) animation.setCandidates(animations);
		animation.setSelected(phase.animation() == null ? KEEP : phase.animation(), false);
		refreshViews(attack, phase);
		boolean keyed = keyed();
		Move.Spot current = screen.whole() ? screen.moveKeys().current() : null;
		Vec3 shown = keyed ? screen.moveKeys().shown() : impulse();
		for (Direction.Axis axis : Direction.Axis.values()) push[axis.ordinal()].show((float) shown.get(axis), keyed ? -10 : -2, keyed ? 10 : 2, 0.05F, true);
		moving.setText(keyed ? Component.translatable(current == null ? "ucm.animator.move.between" : "ucm.animator.move.on_key", screen.moveKeys().tick()) : Component.translatable("ucm.animator.move.push"));
		eased.setDisplay(current != null);
		if (current != null) easing.setSelected(current.easing(), false);
		key.setText(!keyed ? "ucm.animator.move.use_keys" : current == null ? "ucm.animator.key.add" : "ucm.animator.key.delete");
		steer.show(phase.movement() == null ? 1 : phase.movement().input(), 0, 1, 0.05F, true);
		flags.forEach((toggle, of) -> toggle.setOn(of.apply(phase), false));
		hitAgain.setDisplay(!phase.hits().isEmpty() && attack.hits().getFirst() < screen.movePhase());
		double peak = screen.flight().peak();
		height.setDisplay(peak > 0.1);
		height.setText(Component.translatable("ucm.animator.move.height", String.format("%.1f", peak)));
		hit.setText(phase.hits().isEmpty() ? "ucm.animator.move.hit.add" : "ucm.animator.move.hit.remove");
		delete.setActive(move.phases().size() > 1);
		refreshBranches(phase);
	}
}
