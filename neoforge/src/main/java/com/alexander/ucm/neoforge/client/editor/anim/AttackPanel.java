package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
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
	private final UIElement boxes = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2));
	private final ScrollerView boxScroll = new ScrollerView();
	private int scrolledTo = -1;
	private final List<Button> numbers = new ArrayList<>();
	private final Button create = new Button(), add = new Button(), earlier = new Button(), later = new Button(), remove = new Button();
	private final UIElement boxLine;
	private final Selector<Move.Shape> shape = new Selector<>();
	private final Selector<InteractionHand> hand = new Selector<>();
	private final UIElement hands;
	@Nullable
	private Attack listed;
	private String startTip = "";
	private final Button key = new Button();
	private final UIElement flight = new UIElement().layout(l -> l.widthPercent(100).gapAll(3));
	private final Toggle returns = new Toggle(), recall = new Toggle();
	private final Toggle interrupt = new Toggle();
	private final Map<String, NumberRow> rows = new LinkedHashMap<>();
	private final Section effects = new Section("effects"), interrupts = new Section("interrupt"), timing = new Section("timing");
	private final Selector<String> crit = new Selector<>();
	private final Toggle ignoreIframes = new Toggle();
	private final EffectPicker hitSound, hitParticle, interruptSound, interruptParticle;
	private final UIElement interruptEffects = new UIElement().layout(l -> l.widthPercent(100).gapAll(3));

	AttackPanel(AnimationScreen screen) {
		this.screen = screen;
		layout(l -> l.widthPercent(100).gapAll(3));
		none.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		none.layout(l -> l.widthPercent(100));
		create.setText("ucm.animator.move.hit.add").setOnClick(e -> screen.toggleHit());
		create.layout(l -> l.widthPercent(100));
		phases.setCandidateUIProvider(phase -> new Label().setText(name(phase)));
		phases.setOnValueChanged(screen::hitPhase);
		phases.layout(l -> l.widthPercent(100));
		shape.setCandidateUIProvider(s -> new Label().setText("ucm.animator.shape." + (s == null ? Move.Shape.ARC : s).name().toLowerCase(Locale.ROOT)));
		shape.setOnValueChanged(picked -> screen.changeMove(() -> screen.attack().shape(screen.hitPhase(), box(), picked)));
		shape.layout(l -> l.widthPercent(100));
		iconButton(add, Themes.ADD, "add", () -> {
			int count = screen.attack().move().phases().get(screen.hitPhase()).hits().size();
			if (screen.changeMove(() -> screen.attack().addHitbox(screen.hitPhase()))) screen.hitKeys().pick(count);
		});
		iconButton(earlier, Themes.UP, "earlier", () -> shiftBox(-1));
		iconButton(later, Themes.DOWN, "later", () -> shiftBox(1));
		iconButton(remove, Themes.REMOVE, "remove", () -> {
			int box = box();
			if (screen.changeMove(() -> screen.attack().removeHitbox(screen.hitPhase(), box))) screen.hitKeys().pick(Math.max(0, box - 1));
		});
		boxScroll.scrollerStyle(s -> s.mode(ScrollerMode.HORIZONTAL).horizontalScrollDisplay(ScrollDisplay.NEVER).adaptiveHeight(true)).layout(l -> l.flex(1));
		boxScroll.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
		boxScroll.viewPort.layout(l -> l.paddingAll(0));
		boxScroll.addScrollViewChild(boxes);
		boxLine = line().addChildren(boxScroll, add, earlier, later, remove);
		hand.setCandidates(List.of(InteractionHand.values()));
		hand.setCandidateUIProvider(h -> new Label().setText("ucm.animator.hit.hand." + (h == InteractionHand.OFF_HAND ? "off" : "main")));
		hand.setOnValueChanged(picked -> screen.changeMove(() -> screen.attack().hand(screen.hitPhase(), box(), picked)));
		hand.layout(l -> l.flex(1));
		hands = named("hand", hand);
		hands.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.hand.tooltip")));
		addChildren(title, none, create, phases, boxLine, shape, hands);
		keyed("range", 0.1F, 64);
		keyed("angle", 1, 360);
		vector("size", SIZE, 0.1F, Move.Area::size);
		keyed("yaw", -360, 360);
		vector("offset", OFFSET, -64, Move.Area::offset);
		rows.values().forEach(this::addChild);
		returns.setText("ucm.animator.hit.returns").setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().hitFlag(screen.hitPhase(), box(), "returns", on ? null : false)));
		returns.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.returns.tooltip")));
		returns.layout(l -> l.widthPercent(100));
		recall.setText("ucm.animator.hit.recall").setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().hitFlag(screen.hitPhase(), box(), "recall", on ? true : null)));
		recall.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.recall.tooltip")));
		recall.layout(l -> l.widthPercent(100));
		flight.addChildren(thrown("range", 1, 64), thrown("speed", 0.1F, 4), thrown("width", 0.1F, 4),
			row("thrown_pierce", 0, 100, value -> screen.changedAttack(() -> screen.attack().set(screen.hitPhase(), box(), "pierce", Math.round(value)))).zero(Component.translatable("ucm.animator.hit.thrown_pierce.all")),
			returns, recall, thrown("spin", -180, 180), thrown("tilt", -180, 180));
		addChild(flight);
		key.setOnClick(e -> {
			if (screen.hitKeys().onKey()) screen.hitKeys().delete();
			else screen.hitKeys().add();
		});
		key.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.key.tooltip")));
		key.layout(l -> l.widthPercent(100));
		addChild(key);
		addChildren(number("damage", 0, 100), number("cleave", 0, 100), number("knockback", 0, 100));
		addChild(row("hitstun", 0, 72000, value -> screen.changedAttack(() -> screen.attack().set(screen.hitPhase(), box(), "hitstun", Math.round(value)))));
		hitSound = EffectPicker.sounds("ucm.animator.effect.none", "ucm.animator.hit.sound.tooltip", id -> effect("sound", id));
		hitParticle = EffectPicker.particles("ucm.animator.effect.none", "ucm.animator.hit.particle.tooltip", id -> effect("particle", id));
		crit.setCandidates(List.of("vanilla", "always", "never"));
		crit.setCandidateUIProvider(c -> new Label().setText("ucm.animator.hit.crit." + (c == null ? "vanilla" : c)));
		crit.setOnValueChanged(picked -> screen.changeMove(() -> screen.attack().hitFlag(screen.hitPhase(), box(), "crit", picked.equals("vanilla") ? null : picked.equals("always"))));
		crit.layout(l -> l.flex(1));
		ignoreIframes.setText("ucm.animator.hit.ignore_iframes").setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().hitFlag(screen.hitPhase(), box(), "ignore_iframes", on ? true : null)));
		ignoreIframes.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.ignore_iframes.tooltip")));
		ignoreIframes.layout(l -> l.widthPercent(100));
		UIElement crits = named("crit", crit);
		crits.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.crit.tooltip")));
		effects.body.addChildren(named("sound", hitSound), named("particle", hitParticle),
			row("freeze", 0, 10, value -> screen.changedAttack(() -> screen.attack().set(screen.hitPhase(), box(), "freeze", Math.round(value)))),
			number("shake", 0, 5), crits, ignoreIframes);
		interruptSound = EffectPicker.sounds("ucm.animator.effect.default", "ucm.animator.hit.interrupt_sound.tooltip", id -> interruptEffect("sound", id));
		interruptParticle = EffectPicker.particles("ucm.animator.effect.default", "ucm.animator.hit.interrupt_particle.tooltip", id -> interruptEffect("particle", id));
		interruptEffects.addChildren(named("sound", interruptSound), named("particle", interruptParticle));
		interrupt.setText("ucm.animator.hit.interrupt").setOnToggleChanged(on -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), box(), on)));
		interrupt.style(s -> s.tooltips(Component.translatable("ucm.animator.hit.interrupt.tooltip")));
		interrupt.layout(l -> l.widthPercent(100));
		interrupts.body.addChildren(interrupt,
			row("interrupt_damage", 0, 100, value -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), box(), "damage", value))),
			row("interrupt_hitstun", 0, 72000, value -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), box(), "hitstun", Math.round(value)))),
			row("interrupt_freeze", 0, 10, value -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), box(), "freeze", Math.round(value)))),
			row("interrupt_shake", 0, 5, value -> screen.changeMove(() -> screen.attack().interrupt(screen.hitPhase(), box(), "shake", value))),
			interruptEffects);
		for (String field : List.of("after", "before", "from", "to")) {
			timing.body.addChild(row(field, 0, 1, value -> screen.changeMove(() -> screen.attack().span(screen.hitPhase(), box(), field, value))));
		}
		addChildren(effects, interrupts, timing);
		for (String tipped : List.of("thrown_range", "thrown_speed", "thrown_width", "thrown_pierce", "thrown_spin", "thrown_tilt", "interrupt_damage", "interrupt_hitstun", "interrupt_freeze", "interrupt_shake", "freeze", "shake", "damage", "cleave",
			"hitstun", "before", "from", "to")) {
			rows.get(tipped).style(s -> s.tooltips(Component.translatable("ucm.animator.hit." + tipped + ".tooltip")));
		}
	}

	private static UIElement line() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private static UIElement named(String key, UIElement field) {
		return line().addChildren(new Label().setText("ucm.animator.hit." + key).layout(l -> l.width(NAMES)), field);
	}

	private void effect(String field, @Nullable ResourceLocation id) {
		screen.changeMove(() -> screen.attack().hitEffect(screen.hitPhase(), box(), field, id));
	}

	private void interruptEffect(String field, @Nullable ResourceLocation id) {
		screen.changeMove(() -> screen.attack().interruptEffect(screen.hitPhase(), box(), field, id));
	}

	private static void iconButton(Button button, IGuiTexture icon, String name, Runnable click) {
		button.noText().addPreIcon(icon).setOnClick(e -> click.run());
		button.style(s -> s.tooltips(Component.translatable("ucm.animator.hitbox." + name)));
		button.layout(l -> l.width(14));
	}

	private int box() {
		return screen.hitKeys().box();
	}

	private void shiftBox(int by) {
		int from = box();
		if (screen.changeMove(() -> screen.attack().moveHitbox(screen.hitPhase(), from, from + by))) screen.hitKeys().pick(from + by);
	}

	private void keyed(String key, float min, float max) {
		row(key, min, max, value -> screen.hitKeys().shape(at -> screen.attack().set(screen.hitPhase(), box(), at, key, value)));
	}

	private void vector(String key, String[] names, float min, Function<Move.Area, Vec3> of) {
		for (Direction.Axis axis : Direction.Axis.values()) {
			row(names[axis.ordinal()], min, 64, value -> screen.hitKeys().shape(at -> screen.attack().set(screen.hitPhase(), box(), at, key, of.apply(area()).with(axis, value))));
		}
	}

	private NumberRow number(String key, float min, float max) {
		return row(key, min, max, value -> screen.changedAttack(() -> screen.attack().set(screen.hitPhase(), box(), key, value)));
	}

	private NumberRow thrown(String field, float min, float max) {
		return row("thrown_" + field, min, max, value -> screen.changedAttack(() -> screen.attack().set(screen.hitPhase(), box(), field, value)));
	}

	private NumberRow row(String key, float min, float max, Consumer<Float> set) {
		NumberRow row = new NumberRow(Component.translatable("ucm.animator.hit." + key), NAMES, min, max, (value, typed) -> {
			if (typed) screen.attack().startDrag();
			set.accept(value);
		});
		rows.put(key, row);
		return row;
	}

	private Component name(Integer phase) {
		return phase == null || screen.attack() == null ? Component.empty() : Component.literal(screen.attack().move().phases().get(phase).name());
	}

	private Move.Area area() {
		return screen.shownHit().at(screen.hitKeys().time());
	}

	void refresh() {
		Attack attack = screen.attack();
		boolean hits = attack != null && !attack.hits().isEmpty();
		title.setText(attack == null ? Component.empty() : Component.literal(attack.move().id().getPath()));
		none.setText(attack == null ? "ucm.animator.hit.no_attack" : "ucm.animator.hit.none");
		none.setDisplay(!hits);
		create.setDisplay(attack != null && !hits);
		phases.setDisplay(hits && attack.hits().size() > 1);
		boxLine.setDisplay(hits);
		shape.setDisplay(hits);
		hands.setDisplay(hits);
		flight.setDisplay(hits);
		key.setDisplay(hits);
		effects.setDisplay(hits);
		interrupts.setDisplay(hits);
		timing.setDisplay(hits);
		rows.values().forEach(row -> row.setDisplay(hits));
		if (!hits) return;
		if (attack != listed || !phases.getCandidates().equals(attack.hits())) phases.setCandidates(attack.hits());
		listed = attack;
		phases.setSelected(screen.hitPhase(), false);
		refreshBoxes(attack.move().phases().get(screen.hitPhase()).hits().size());
		Move.Hit hit = screen.shownHit();
		Move.Area area = area();
		List<Move.Shape> shapes = Stream.of(Move.Shape.values()).filter(s -> s != Move.Shape.BLADE || attack.move().swing(screen.hitPhase()) >= 0).toList();
		if (!shape.getCandidates().equals(shapes)) shape.setCandidates(shapes);
		shape.setSelected(area.shape(), false);
		Move.Thrown thrown = hit.thrown();
		hands.setDisplay(thrown == null);
		hand.setSelected(hit.hand(), false);
		boolean editable = screen.hitKeys().canShape(), box = area.shape() == Move.Shape.BOX, blade = screen.onBlade(), placed = !blade && thrown == null;
		rows.get("range").setDisplay(!box && thrown == null);
		rows.get("angle").setDisplay(area.shape() == Move.Shape.ARC);
		for (String side : SIZE) rows.get(side).setDisplay(box);
		for (String way : OFFSET) rows.get(way).setDisplay(placed);
		rows.get("yaw").setDisplay(placed);
		key.setDisplay(placed);
		rows.get("range").show(blade ? screen.player.reach(screen.shownHit()) : area.range(), 0.1F, 10, 0.1F, editable);
		rows.get("angle").show(area.angle(), 1, 360, 5, editable);
		rows.get("yaw").show(area.yaw(), -180, 180, 5, editable);
		for (Direction.Axis axis : Direction.Axis.values()) {
			rows.get(SIZE[axis.ordinal()]).show((float) area.size().get(axis), 0.1F, 10, 0.1F, editable);
			rows.get(OFFSET[axis.ordinal()]).show((float) area.offset().get(axis), -5, 5, 0.1F, editable);
		}
		flight.setDisplay(thrown != null);
		if (thrown != null) {
			rows.get("thrown_range").show(area.range(), 1, 20, 0.5F, true);
			rows.get("thrown_speed").show(thrown.speed(), 0.1F, 4, 0.1F, true);
			rows.get("thrown_width").show(thrown.width(), 0.1F, 4, 0.1F, true);
			rows.get("thrown_pierce").show(thrown.pierce(), 0, 10, 1, true);
			returns.setOn(thrown.returns(), false);
			recall.setOn(thrown.recall(), false);
			rows.get("thrown_spin").show(thrown.spin(), -180, 180, 5, true);
			rows.get("thrown_tilt").show(thrown.tilt(), -180, 180, 5, true);
		}
		key.setText(screen.hitKeys().onKey() ? "ucm.animator.key.delete" : "ucm.animator.key.add");
		key.setActive(screen.hitKeys().canKey());
		rows.get("damage").show(hit.damage(), 0, 5, 0.05F, true);
		rows.get("cleave").show(hit.cleave(), 0, 2, 0.05F, true);
		rows.get("knockback").show(hit.knockback(), 0, 5, 0.05F, true);
		rows.get("hitstun").show(hit.hitstun(), 0, 60, 1, true);
		rows.get("after").show(hit.after(), 0, 1, 0.05F, true);
		String tip = thrown == null ? "ucm.animator.hit.after.tooltip" : "ucm.animator.hit.after.thrown.tooltip";
		if (!tip.equals(startTip)) rows.get("after").style(s -> s.tooltips(Component.translatable(tip)));
		startTip = tip;
		rows.get("before").setDisplay(thrown == null);
		rows.get("before").show(hit.before(), 0, 1, 0.05F, true);
		rows.get("from").setDisplay(blade);
		rows.get("to").setDisplay(blade);
		rows.get("from").show(hit.from(), 0, 1, 0.05F, true);
		rows.get("to").show(hit.to(), 0, 1, 0.05F, true);
		hitSound.current(attack.hitEffect(screen.hitPhase(), box(), "sound"));
		hitParticle.current(attack.hitEffect(screen.hitPhase(), box(), "particle"));
		rows.get("freeze").show(hit.freeze(), 0, 10, 1, true);
		rows.get("shake").show(hit.shake(), 0, 5, 0.1F, true);
		crit.setSelected(hit.crit() == null ? "vanilla" : hit.crit() ? "always" : "never", false);
		ignoreIframes.setOn(hit.ignoreIframes(), false);
		interrupt.setOn(hit.interrupt() != null, false);
		interruptEffects.setDisplay(hit.interrupt() != null);
		rows.get("interrupt_damage").setDisplay(hit.interrupt() != null);
		rows.get("interrupt_hitstun").setDisplay(hit.interrupt() != null);
		rows.get("interrupt_freeze").setDisplay(hit.interrupt() != null);
		rows.get("interrupt_shake").setDisplay(hit.interrupt() != null);
		if (hit.interrupt() == null) return;
		interruptSound.current(attack.interruptEffect(screen.hitPhase(), box(), "sound"));
		interruptParticle.current(attack.interruptEffect(screen.hitPhase(), box(), "particle"));
		rows.get("interrupt_damage").show(hit.interrupt().damage(), 0, 3, 0.05F, true);
		rows.get("interrupt_hitstun").show(hit.interrupt().hitstun(), 0, 60, 1, true);
		rows.get("interrupt_freeze").show(hit.interrupt().freeze(), 0, 10, 1, true);
		rows.get("interrupt_shake").show(hit.interrupt().shake(), 0, 5, 0.1F, true);
	}

	private void refreshBoxes(int count) {
		if (numbers.size() != count) {
			boxes.clearAllChildren();
			numbers.clear();
			for (int i = 0; i < count; i++) {
				int box = i;
				Button number = new Button();
				number.setText(Component.literal(String.valueOf(i + 1))).setOnClick(e -> screen.hitKeys().pick(box));
				number.layout(l -> l.width(14).flexShrink(0));
				numbers.add(number);
				boxes.addChild(number);
			}
			boxes.layout(l -> l.width(count * 16 - 2));
		}
		for (int i = 0; i < count; i++) Themes.mark(numbers.get(i), i == box());
		if (box() != scrolledTo) boxScroll.horizontalScroller.setNormalizedValue(count > 1 ? (float) box() / (count - 1) : 0);
		scrolledTo = box();
		earlier.setActive(box() > 0);
		later.setActive(box() < count - 1);
		remove.setActive(count > 1);
	}

	private static final class Section extends UIElement {
		private final UIElement arrow = new UIElement(), body = new UIElement();
		private boolean open;

		Section(String key) {
			layout(l -> l.widthPercent(100).gapAll(3));
			arrow.layout(l -> l.width(7).height(7));
			body.layout(l -> l.widthPercent(100).gapAll(3));
			UIElement header = line().addChildren(arrow, new Label().setText("ucm.animator.hit.section." + key));
			header.addEventListener(UIEvents.MOUSE_DOWN, e -> {
				open = !open;
				show();
			});
			addChildren(header, body);
			show();
		}

		private void show() {
			arrow.style(s -> s.backgroundTexture((open ? Timeline.OPEN : Timeline.CLOSED).copy().setColor(EditorTheme.current().text)));
			body.setDisplay(open);
		}
	}
}
