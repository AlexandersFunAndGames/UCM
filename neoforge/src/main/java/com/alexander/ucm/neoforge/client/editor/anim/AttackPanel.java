package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.move.Move;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

final class AttackPanel extends UIElement {
	private static final int NAMES = 56;
	private static final String[] SIZE = {"width", "height", "depth"}, OFFSET = {"forward", "up", "right"};

	private final AnimationScreen screen;
	private final Label title = new Label(), none = new Label();
	private final Selector<Integer> phases = new Selector<>();
	private final Selector<Move.Shape> shape = new Selector<>();
	@Nullable
	private Attack listed;
	private final Button key = new Button();
	private final Toggle interrupt = new Toggle();
	private final Map<String, NumberRow> rows = new LinkedHashMap<>();

	AttackPanel(AnimationScreen screen) {
		this.screen = screen;
		layout(l -> l.widthPercent(100).gapAll(3));
		none.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		none.layout(l -> l.widthPercent(100));
		phases.setCandidateUIProvider(phase -> new Label().setText(name(phase)));
		phases.setOnValueChanged(screen::hitPhase);
		phases.layout(l -> l.widthPercent(100));
		shape.setCandidateUIProvider(s -> new Label().setText("ucm.animator.shape." + (s == null ? Move.Shape.ARC : s).name().toLowerCase(Locale.ROOT)));
		shape.setOnValueChanged(picked -> screen.changedAttack(() -> screen.attack().shape(screen.hitPhase(), picked)));
		shape.layout(l -> l.widthPercent(100));
		addChildren(title, none, phases, shape);
		keyed("range", 0.1F, 64);
		keyed("angle", 1, 360);
		vector("size", SIZE, 0.1F, Move.Area::size);
		keyed("yaw", -360, 360);
		vector("offset", OFFSET, -64, Move.Area::offset);
		key.setOnClick(e -> {
			if (screen.hitKeys().onKey()) screen.hitKeys().delete();
			else screen.hitKeys().add();
		});
		key.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.key.tooltip")));
		key.layout(l -> l.widthPercent(100));
		addChild(key);
		number("damage", 0, 100);
		number("cleave", 0, 100);
		number("knockback", 0, 100);
		row("hitstun", 0, 72000, value -> screen.changedAttack(() -> screen.attack().set(screen.hitPhase(), "hitstun", Math.round(value))));
		interrupt.setText("ucm.animator.hit.interrupt").setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), on)));
		interrupt.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.interrupt.tooltip")));
		interrupt.layout(l -> l.widthPercent(100));
		addChild(interrupt);
		row("interrupt_damage", 1, 10, value -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), "damage", value)));
		row("interrupt_hitstun", 0, 72000, value -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), "hitstun", Math.round(value))));
		rows.get("interrupt_damage").style(s -> s.tooltips(Component.translatable("ucm.animator.hit.interrupt_damage.tooltip")));
		rows.get("interrupt_hitstun").style(s -> s.tooltips(Component.translatable("ucm.animator.hit.interrupt_hitstun.tooltip")));
		rows.get("damage").style(s -> s.tooltips(Component.translatable("ucm.animator.hit.damage.tooltip")));
		rows.get("cleave").style(s -> s.tooltips(Component.translatable("ucm.animator.hit.cleave.tooltip")));
		rows.get("hitstun").style(s -> s.tooltips(Component.translatable("ucm.animator.hit.hitstun.tooltip")));
	}

	private void keyed(String key, float min, float max) {
		row(key, min, max, value -> screen.hitKeys().shape(at -> screen.attack().set(screen.hitPhase(), at, key, value)));
	}

	private void vector(String key, String[] names, float min, Function<Move.Area, Vec3> of) {
		for (Direction.Axis axis : Direction.Axis.values()) {
			row(names[axis.ordinal()], min, 64, value -> screen.hitKeys().shape(at -> screen.attack().set(screen.hitPhase(), at, key, of.apply(area()).with(axis, value))));
		}
	}

	private void number(String key, float min, float max) {
		row(key, min, max, value -> screen.changedAttack(() -> screen.attack().set(screen.hitPhase(), key, value)));
	}

	private void row(String key, float min, float max, Consumer<Float> set) {
		NumberRow row = new NumberRow(Component.translatable("ucm.animator.hit." + key), NAMES, min, max, (value, typed) -> {
			if (typed) screen.attack().startDrag();
			set.accept(value);
		});
		rows.put(key, row);
		addChild(row);
	}

	private Component name(Integer phase) {
		return phase == null || screen.attack() == null ? Component.empty() : Component.literal(screen.attack().move().phases().get(phase).name());
	}

	private Move.Area area() {
		return screen.attack().hit(screen.hitPhase()).at(screen.hitKeys().time());
	}

	void refresh() {
		Attack attack = screen.attack();
		boolean hits = attack != null && !attack.hits().isEmpty();
		title.setText(attack == null ? Component.empty() : Component.literal(attack.move().id().getPath()));
		none.setText(attack == null ? "ucm.animator.hit.no_attack" : "ucm.animator.hit.none");
		none.setDisplay(!hits);
		phases.setDisplay(hits && attack.hits().size() > 1);
		shape.setDisplay(hits);
		key.setDisplay(hits);
		interrupt.setDisplay(hits);
		rows.values().forEach(row -> row.setDisplay(hits));
		if (!hits) return;
		if (attack != listed || !phases.getCandidates().equals(attack.hits())) phases.setCandidates(attack.hits());
		listed = attack;
		phases.setSelected(screen.hitPhase(), false);
		Move.Hit hit = attack.hit(screen.hitPhase());
		Move.Area area = area();
		List<Move.Shape> shapes = Stream.of(Move.Shape.values()).filter(s -> s != Move.Shape.BLADE || attack.move().swing(screen.hitPhase()) >= 0).toList();
		if (!shape.getCandidates().equals(shapes)) shape.setCandidates(shapes);
		shape.setSelected(area.shape(), false);
		boolean editable = screen.hitKeys().canShape(), box = area.shape() == Move.Shape.BOX, blade = screen.onBlade();
		rows.get("range").setDisplay(!box);
		rows.get("angle").setDisplay(area.shape() == Move.Shape.ARC);
		for (String side : SIZE) rows.get(side).setDisplay(box);
		for (String placed : OFFSET) rows.get(placed).setDisplay(!blade);
		rows.get("yaw").setDisplay(!blade);
		key.setDisplay(!blade);
		rows.get("range").show(blade ? screen.reach() : area.range(), 0.1F, 10, 0.1F, editable);
		rows.get("angle").show(area.angle(), 1, 360, 5, editable);
		rows.get("yaw").show(area.yaw(), -180, 180, 5, editable);
		for (Direction.Axis axis : Direction.Axis.values()) {
			rows.get(SIZE[axis.ordinal()]).show((float) area.size().get(axis), 0.1F, 10, 0.1F, editable);
			rows.get(OFFSET[axis.ordinal()]).show((float) area.offset().get(axis), -5, 5, 0.1F, editable);
		}
		key.setText(screen.hitKeys().onKey() ? "ucm.animator.key.delete" : "ucm.animator.key.add");
		key.setActive(screen.hitKeys().canKey());
		rows.get("damage").show(hit.damage(), 0, 5, 0.05F, true);
		rows.get("cleave").show(hit.cleave(), 0, 2, 0.05F, true);
		rows.get("knockback").show(hit.knockback(), 0, 5, 0.05F, true);
		rows.get("hitstun").show(hit.hitstun(), 0, 60, 1, true);
		interrupt.setOn(hit.interrupt() != null, false);
		rows.get("interrupt_damage").setDisplay(hit.interrupt() != null);
		rows.get("interrupt_hitstun").setDisplay(hit.interrupt() != null);
		if (hit.interrupt() == null) return;
		rows.get("interrupt_damage").show(hit.interrupt().damage(), 1, 3, 0.05F, true);
		rows.get("interrupt_hitstun").show(hit.interrupt().hitstun(), 0, 60, 1, true);
	}
}
