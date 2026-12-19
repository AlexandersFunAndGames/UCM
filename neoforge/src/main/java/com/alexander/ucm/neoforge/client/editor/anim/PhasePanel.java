package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.move.Move;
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
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;

final class PhasePanel extends UIElement {
	private static final int NAMES = 56;
	private static final String[] PUSH = {"forward", "up", "right"};
	private static final ResourceLocation KEEP = ResourceLocation.withDefaultNamespace("keep");

	private final AnimationScreen screen;
	private final Label title = new Label(), none = new Label(), height = new Label();
	private final UIElement all = new UIElement();
	private final Selector<Integer> phases = new Selector<>();
	private List<String> listed = List.of();
	private final TextField name = new TextField();
	private final NumberRow ticks, steer;
	private final NumberRow[] push = new NumberRow[3];
	private final Selector<ResourceLocation> animation = new Selector<>();
	private final Map<Toggle, Function<Move.Phase, Boolean>> flags = new LinkedHashMap<>();
	private final Button delete = new Button(), hit = new Button();

	PhasePanel(AnimationScreen screen) {
		this.screen = screen;
		layout(l -> l.widthPercent(100));
		all.layout(l -> l.widthPercent(100).gapAll(3));
		for (Label text : List.of(none, height)) {
			text.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
			text.layout(l -> l.widthPercent(100));
		}
		none.setText("ucm.animator.move.no_attack");
		phases.setCandidateUIProvider(phase -> new Label().setText(phaseName(phase)));
		phases.setOnValueChanged(screen::movePhase);
		phases.layout(l -> l.widthPercent(100));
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
		all.addChildren(title, phases, named("name", name), ticks, named("animation", animation));
		for (Direction.Axis axis : Direction.Axis.values()) {
			push[axis.ordinal()] = row(PUSH[axis.ordinal()], -4, 4, value -> screen.attack().push(screen.movePhase(), impulse().with(axis, value)));
			all.addChild(push[axis.ordinal()]);
		}
		all.addChild(height);
		flag("reset", phase -> phase.movement() != null && phase.movement().reset());
		steer = row("input", 0, 4, value -> screen.attack().steer(screen.movePhase(), value));
		all.addChild(steer);
		flag("turn", phase -> phase.movement() == null || phase.movement().turn());
		flag("carry", Move.Phase::carry);
		flag("land", Move.Phase::land);
		Button add = new Button();
		add.setText("ucm.animator.move.add").setOnClick(e -> screen.addPhase());
		delete.setText("ucm.animator.move.delete").setOnClick(e -> screen.changeMove(() -> screen.attack().deletePhase(screen.movePhase())));
		hit.setOnClick(e -> screen.toggleHit());
		for (Button button : List.of(add, delete)) button.layout(l -> l.flex(1));
		hit.layout(l -> l.widthPercent(100));
		all.addChildren(hit, line().addChildren(add, delete));
		addChildren(none, all);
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

	private void flag(String key, Function<Move.Phase, Boolean> of) {
		Toggle toggle = new Toggle();
		toggle.setText("ucm.animator.move." + key).setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().flag(screen.movePhase(), key, on)));
		toggle.style(s -> s.tooltips(Component.translatable("ucm.animator.move." + key + ".tooltip")));
		toggle.layout(l -> l.widthPercent(100));
		flags.put(toggle, of);
		all.addChild(toggle);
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

	void refresh() {
		Attack attack = screen.attack();
		none.setDisplay(attack == null);
		all.setDisplay(attack != null);
		if (attack == null) return;
		Move move = attack.move();
		Move.Phase phase = phase();
		title.setText(Component.literal(move.id().getPath()));
		List<String> names = move.phases().stream().map(Move.Phase::name).toList();
		if (!names.equals(listed)) phases.setCandidates(IntStream.range(0, names.size()).boxed().toList());
		listed = names;
		phases.setSelected(screen.movePhase(), false);
		if (!name.isFocused()) name.setText(phase.name(), false);
		boolean weights = move.length() != 0;
		ticks.name(Component.translatable(weights ? "ucm.animator.move.weight" : phase.land() ? "ucm.animator.move.ticks.land" : "ucm.animator.move.ticks"));
		ticks.show(phase.duration(), weights ? 0.1F : 1, weights ? 20 : 60, weights ? 0.1F : 1, true);
		List<ResourceLocation> animations = new ArrayList<>(screen.animations());
		animations.addFirst(KEEP);
		if (phase.animation() != null && !animations.contains(phase.animation())) animations.add(phase.animation());
		if (!animation.getCandidates().equals(animations)) animation.setCandidates(animations);
		animation.setSelected(phase.animation() == null ? KEEP : phase.animation(), false);
		for (Direction.Axis axis : Direction.Axis.values()) push[axis.ordinal()].show((float) impulse().get(axis), -2, 2, 0.05F, true);
		steer.show(phase.movement() == null ? 1 : phase.movement().input(), 0, 1, 0.05F, true);
		flags.forEach((toggle, of) -> toggle.setOn(of.apply(phase), false));
		double peak = move.peak(AnimationScreen.attackSpeed());
		height.setDisplay(peak > 0.1);
		height.setText(Component.translatable("ucm.animator.move.height", String.format("%.1f", peak)));
		hit.setText(phase.hit() == null ? "ucm.animator.move.hit.add" : "ucm.animator.move.hit.remove");
		delete.setActive(move.phases().size() > 1);
	}
}
