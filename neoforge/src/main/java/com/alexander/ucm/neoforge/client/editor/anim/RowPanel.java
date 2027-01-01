package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.RowKeys.Place;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.move.Fields;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.alexander.ucm.neoforge.client.editor.ClientIds;
import com.alexander.ucm.neoforge.client.editor.Dropdown;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Toggle;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import static com.alexander.ucm.neoforge.client.editor.Themes.roll;

final class RowPanel extends UIElement {
	private static final String LANG = "ucm.animator.rows.";
	private static final int NAMES = 60;
	static final int HELD_NAMES = NAMES - 14;
	private static final List<String> SIZE = List.of("width", "height", "depth");
	private static final List<String> OFFSET = List.of("forward", "up", "right");
	private static final List<String> SPOT = List.of("spot_forward", "spot_up", "spot_right");
	private static final List<String> PUSH = List.of("push_forward", "push_up", "push_right");
	private static final List<String> PART = List.of("part_from", "part_to");
	private static final Set<String> ON = Set.of("returns", "turn");
	private static final List<String> INPUTS = List.of("click", "use", "key_1", "key_2", "key_3", "key_4");

	private final AnimationScreen screen;
	private final TargetPreview dummy;
	private final Label title = new Label(), actions = new Label(), condition = new Label(), keyframe = new Label(),
		errors = Themes.wrapped(Component.empty()), touched = Themes.wrapped(Component.empty()),
		gameOnly = Themes.wrapped(Component.empty());
	private final EasingPicker easing = new EasingPicker();
	private final EffectFields effect;
	private final Button key = new Button();
	private final Map<String, UIElement> fields = new HashMap<>();
	private final Map<String, NumberRow> numbers = new HashMap<>();
	private final Map<String, Selector<String>> choices = new HashMap<>();
	private final Map<String, Toggle> toggles = new HashMap<>();
	private final Map<String, HeldField> held = new HashMap<>();
	private final TextField name, target;
	private final UIElement arrow = new UIElement(), more = new UIElement();
	private final Set<String> used = new HashSet<>();
	private boolean moreOpen;
	private String typed = "";

	RowPanel(AnimationScreen screen, TargetPreview dummy) {
		this.screen = screen;
		this.dummy = dummy;
		layout(l -> l.widthPercent(100).gapAll(3));
		roll(title).layout(l -> l.widthPercent(100));
		addChildren(title, errors, touched, gameOnly);
		time("time", screen.rows::move);
		time("from", screen.rows::moveStart);
		time("to", screen.rows::moveEnd);
		Button edit = new Button();
		edit.setText(LANG + "actions.edit");
		edit.setOnClick(e -> screen.rows.editActions()).setId("field_actions");
		UIElement blocks = line().addChildren(roll(actions).layout(l -> l.flex(1)), edit);
		fields.put("actions", blocks);
		addChild(blocks);
		effect = new EffectFields(screen, this);
		add("effect", named("effect", effect.picker), this);

		choice("shape", List.of("arc", "box", "sphere", "blade", "thrown"),
			picked -> attempt((rows, spot) -> rows.shape(spot, Fields.enumOf(Move.Shape.class, picked))));
		choice("hand", List.of("main", "off"), picked -> write("hand", picked.equals("main") ? null : new JsonPrimitive(picked)));
		// under 0.03 the file doesn't load
		number("every", 0, 2, value -> write("every", value <= 0 ? null : Clip.number(Math.max(0.03F, value), 3)))
			.zero(Component.translatable(LANG + "every.once"));
		add("passed", effect.values, this);
		number("part_from", 0, 1, value -> part(0, value));
		number("part_to", 0, 1, value -> part(1, value));
		choice("mode", List.of("keyframes", "impulse"), picked -> attempt((rows, spot) -> {
			if (picked.equals("impulse")) rows.push(spot);
			else rows.keyframes(spot);
		}));
		keyframe.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true));
		add("keyframe", keyframe.layout(l -> l.widthPercent(100)), this);
		number("blade_range", 0, 64, value -> write("range", value < 0.1F ? null : Clip.number(value, 3)))
			.zero(Component.translatable(LANG + "blade_range.weapon"));
		number("range", 0.1F, 64, value -> shape("range", area -> Clip.number(value, 3)));
		number("angle", 1, 360, value -> shape("angle", area -> Clip.number(value, 3)));
		vector(SIZE, 0.1F, 64, (axis, value) -> shape("size", area -> Rows.vector(area.size().with(axis, value))));
		number("arc_height", 0, 64, value -> shape("height", area -> Clip.number(value, 3))).zero(Component.translatable(LANG + "arc_height.attacker"));
		number("yaw", -360, 360, value -> shape("yaw", area -> Clip.number(value, 3)));
		vector(OFFSET, -64, 64, (axis, value) -> shape("offset", area -> Rows.vector(area.offset().with(axis, value))));
		vector(SPOT, -64, 64, (axis, value) -> keyed("to", (rows, spot) -> Rows.vector(rows.keys().way(spot, screen.time()).with(axis, value))));
		number("camera_roll", -360, 360, value -> write("roll", value, 0));
		number("camera_yaw", -360, 360, value -> write("yaw", value, 0));
		number("camera_pitch", -360, 360, value -> write("pitch", value, 0));
		easing();
		key.setOnClick(e -> key());
		roll(key);
		add("key", key.layout(l -> l.widthPercent(100)).setId("field_key"), this);
		number("thrown_range", 1, 64, value -> write("range", Clip.number(value, 3)));
		number("speed", 0.1F, 4, 1.2F);
		number("width_thrown", 0.1F, 4, value -> write("width", value, 0.8F));
		number("pierce", 0, 100, value -> write("pierce", Math.round(value), 0)).zero(Component.translatable(LANG + "pierce.all"));
		toggle("returns", this);
		toggle("recall", this);
		number("spin", -180, 180, 40);
		number("tilt", -180, 180, 0);
		fold();

		vector(PUSH, -4, 4, (axis, value) -> write("impulse", (rows, spot) -> Rows.vector(movement(rows, rows.row(spot)).impulse().with(axis, value))));
		choice("relative", List.of("look", "body"), picked -> write("relative", picked.equals("look") ? null : new JsonPrimitive(picked)));
		toggle("reset", this);
		number("input", 0, 4, 1);
		toggle("turn", this);
		toggle("aim", this, on -> write("aim", on ? new JsonObject() : null));
		number("aim_range", 0, 64, value -> aim("range", value));
		number("aim_angle", 0, 360, value -> aim("angle", value));
		number("aim_gap", 0, 64, value -> aim("gap", value));
		number("aim_stretch", 0, MoveParser.MAX_STRETCH, value -> aim("stretch", value));

		name = text("name", this, screen.rows::rename);
		number("linger", 0, 72000, value -> write("linger", Math.round(value), linger(screen.rows.picked())));
		toggle("early", this);
		choice("input_key", INPUTS, picked -> write("input", new JsonPrimitive(picked)));
		choice("when", List.of("land", "hit", "wall", "release", "block"), picked -> {
			if (picked.equals("block")) editCondition();
			else write("when", new JsonPrimitive(picked));
		});
		Button editCondition = new Button();
		editCondition.setText(LANG + "actions.edit");
		editCondition.setOnClick(e -> editCondition()).setId("field_condition");
		add("condition", line().addChildren(roll(condition).layout(l -> l.flex(1)), editCondition), this);
		number("try_at", 0, 3600, value -> {
			Rows rows = screen.rows.get();
			AnimationSkip skip = skip(rows, screen.rows.picked());
			if (skip == null) return;
			screen.rowPreview.tryAt(rows, skip.index(), value);
			screen.refreshValues();
		});

		target = text("target", more, screen.rows::target);
	}

	private void editCondition() {
		Rows.Row row = screen.rows.picked();
		if (row == null) return;
		screen.play(false);
		JsonElement now = screen.rows.get().get(row.spot(), "when");
		screen.rows.editBlock(Component.translatable(LANG + "when"), ValueType.BOOLEAN, AnimationSkip.isBlock(now) ? now : new JsonPrimitive(true),
			value -> write("when", value));
		// the list goes back if the window closes without saving
		refresh();
	}

	@Nullable
	private static AnimationSkip skip(Rows rows, Rows.Row row) {
		Rows.Spot spot = row.spot();
		return rows.skips().stream().filter(skip -> skip.index() == (spot.at().isEmpty() ? 0 : Integer.parseInt(spot.at()))).findFirst().orElse(null);
	}

	static UIElement line() {
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private void add(String key, UIElement field, UIElement to) {
		HeldField.In in = in(key);
		UIElement shown = in == null ? field : new HeldField(screen, this, key, in, field);
		if (shown instanceof HeldField each) held.put(key, each);
		shown.style(s -> s.tooltips(Component.translatable(LANG + key + ".tooltip")));
		fields.put(key, shown);
		to.addChild(shown);
	}

	@Nullable
	private static HeldField.In in(String key) {
		if (SIZE.contains(key)) return new HeldField.In("size", true, SIZE);
		if (OFFSET.contains(key)) return new HeldField.In("offset", true, OFFSET);
		if (SPOT.contains(key)) return new HeldField.In("to", true, SPOT);
		if (PUSH.contains(key)) return new HeldField.In("impulse", false, PUSH);
		if (PART.contains(key)) return new HeldField.In("part", false, PART);
		return switch (key) {
			case "range", "angle", "yaw" -> new HeldField.In(key, true, List.of());
			case "arc_height" -> new HeldField.In("height", true, List.of());
			case "blade_range", "thrown_range" -> new HeldField.In("range", false, List.of());
			case "width_thrown" -> new HeldField.In("width", false, List.of());
			case "camera_roll", "camera_yaw", "camera_pitch" -> new HeldField.In(key.substring("camera_".length()), false, List.of());
			case "speed", "pierce", "spin", "tilt", "input", "returns", "recall", "allies", "through_walls", "reset", "turn"
				-> new HeldField.In(key, false, List.of());
			default -> null;
		};
	}

	static UIElement named(String key, UIElement field) {
		return line().addChildren(roll(new Label()).setText(LANG + key).layout(l -> l.width(NAMES)),
			field.layout(l -> l.flex(1).minWidth(0)).setId("field_" + key));
	}

	private NumberRow number(String key, float min, float max, NumberRow.Edit edit) {
		boolean holds = in(key) != null;
		NumberRow row = new NumberRow(Component.translatable(LANG + key), holds ? HELD_NAMES : NAMES, min, max, (value, byText) -> {
			if (screen.rows.picked() == null) return;
			// scrolling changes a slider without a press
			typing(key);
			edit.set(value, byText);
		});
		row.setId("field_" + key);
		numbers.put(key, row);
		add(key, row, this);
		return row;
	}

	private NumberRow number(String key, float min, float max, Consumer<Float> set) {
		return number(key, min, max, (value, byText) -> set.accept(value));
	}

	private void number(String key, float min, float max, float fallback) {
		number(key, min, max, value -> write(key, value, fallback));
	}

	private void time(String key, NumberRow.Edit move) {
		number(key, 0, 3600, move);
	}

	private void vector(List<String> keys, float min, float max, BiConsumer<Direction.Axis, Float> set) {
		for (Direction.Axis axis : Direction.Axis.values()) number(keys.get(axis.ordinal()), min, max, value -> set.accept(axis, value));
	}

	private void choice(String key, List<String> options, Consumer<String> set) {
		Selector<String> selector = new Dropdown<>();
		selector.setCandidates(options);
		selector.setCandidateUIProvider(option -> {
			UIElement label = roll(new Label()).setText(option == null ? Component.empty() :
				Component.translatableWithFallback(LANG + key + "." + option, PackKeys.name(option)));
			if (ClientIds.ids(IdKind.KEY).contains(option)) label.style(s -> s.tooltips(Component.literal(option)));
			return label;
		});
		selector.setOnValueChanged(set);
		choices.put(key, selector);
		add(key, named(key, selector), this);
	}

	private void toggle(String key, UIElement to) {
		toggle(key, to, on -> write(key, on == ON.contains(key) ? null : new JsonPrimitive(on)));
	}

	private void toggle(String key, UIElement to, BooleanConsumer set) {
		Toggle toggle = new Toggle();
		toggle.setText(LANG + key).setOnToggleChanged(set::accept);
		toggle.layout(l -> l.widthPercent(100)).setId("field_" + key);
		roll(toggle.toggleLabel);
		toggles.put(key, toggle);
		add(key, toggle, to);
	}

	private TextField text(String key, UIElement to, Consumer<String> set) {
		TextField field = new TextField();
		field.setAnyString();
		field.setTextResponder(text -> {
			if (text.isEmpty() || screen.rows.picked() == null) return;
			typing(key);
			set.accept(text);
		});
		add(key, named(key, field), to);
		return field;
	}

	private void easing() {
		easing.setCandidates(Stream.of(Easing.values()).filter(each -> each != Easing.STEP && each != Easing.CATMULLROM).toList());
		easing.setCandidateUIProvider(each -> each == null ? new Label() : Inspector.easing(each));
		easing.setOnValueChanged(picked -> {
			if (!easing.isActive()) return;
			JsonElement written = picked == Easing.LINEAR ? null : new JsonPrimitive(Clip.name(picked));
			edit((rows, spot) -> {
				if (spot.kind() == Rows.Kind.CAMERA) rows.set(spot, "easing", written);
				else rows.keys().set(spot, screen.time(), "easing", written);
			});
		});
		add("easing", new UIElement().layout(l -> l.widthPercent(100).gapAll(3))
			.addChildren(new Label().setText(LANG + "easing"), easing.layout(l -> l.widthPercent(100)).setId("field_easing")),
			this);
	}

	private void fold() {
		arrow.layout(l -> l.width(7).height(7));
		more.layout(l -> l.widthPercent(100).gapAll(3));
		UIElement header = line().addChildren(arrow, new Label().setText(LANG + "more")).setId("field_more");
		header.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			moreOpen = !moreOpen;
			refresh();
		});
		add("more", header, this);
		addChild(more);
		toggle("allies", more);
		toggle("through_walls", more);
	}

	// start and end redo from the undo step's first state, don't share steps
	void typing(String key) {
		if (!key.equals(typed)) screen.rows.get().endDrag();
		typed = key;
		screen.rows.get().startDrag();
	}

	void edit(BiConsumer<Rows, Rows.Spot> change) {
		Rows.Row row = screen.rows.picked();
		if (row != null) screen.rows.changed(() -> change.accept(screen.rows.get(), row.spot()));
	}

	private void attempt(BiConsumer<Rows, Rows.Spot> change) {
		if (screen.rows.picked() == null) return;
		int before = screen.rows.get().changed();
		edit(change);
		if (screen.rows.get().changed() == before) screen.say(Component.translatable(LANG + "no_room"));
	}

	private void aim(String key, float value) {
		write("aim", (rows, spot) -> {
			JsonObject aim = rows.get(spot, "aim") instanceof JsonObject old ? old.deepCopy() : new JsonObject();
			aim.add(key, Rows.keep(aim.get(key), Clip.number(value, 3)));
			return aim;
		});
	}

	void write(String key, @Nullable JsonElement value) {
		edit((rows, spot) -> rows.set(spot, key, value));
	}

	void write(String key, BiFunction<Rows, Rows.Spot, JsonElement> value) {
		edit((rows, spot) -> rows.set(spot, key, Rows.keep(rows.get(spot, key), value.apply(rows, spot))));
	}

	private void write(String key, float value, float fallback) {
		write(key, Clip.text(value).equals(Clip.text(fallback)) ? null : Clip.number(value, 3));
	}

	void shape(String key, Function<Move.Area, JsonElement> value) {
		keyed(key, (rows, spot) -> value.apply(rows.keys().area(spot, screen.time())));
	}

	void keyed(String key, BiFunction<Rows, Rows.Spot, JsonElement> value) {
		overwrite(key, (rows, spot) -> Rows.keep(rows.keys().written(spot, screen.time(), key), value.apply(rows, spot)));
	}

	void overwrite(String key, BiFunction<Rows, Rows.Spot, JsonElement> value) {
		// while playing, each slider step would add its own keyframe
		screen.play(false);
		edit((rows, spot) -> rows.grouped(() -> {
			if (rows.keys().isStill(spot)) rows.set(spot, key, value.apply(rows, spot));
			else if (rows.keys().place(spot, screen.time()) == Place.ON || addKey(rows, spot))
				rows.keys().set(spot, screen.time(), key, value.apply(rows, spot));
		}));
	}

	private boolean addKey(Rows rows, Rows.Spot spot) {
		float at = rows.keys().add(spot, screen.time());
		if (Float.isNaN(at)) return false;
		screen.playback.jump(at);
		return true;
	}

	// check before play(false), pausing snaps the time
	private void key() {
		Rows.Row row = screen.rows.picked();
		boolean on = row != null && screen.rows.get().keys().place(row.spot(), screen.time()) == Place.ON;
		screen.play(false);
		attempt((rows, spot) -> {
			if (on) rows.keys().remove(spot, screen.time());
			else addKey(rows, spot);
		});
	}

	private void part(int end, float value) {
		edit((rows, spot) -> {
			float[] part = part(rows.preview(spot));
			// an empty part range fails to load
			part[end] = end == 0 ? Math.max(0, Math.min(value, part[1] - 0.01F)) : Math.min(1, Math.max(value, part[0] + 0.01F));
			JsonArray written = new JsonArray();
			for (float each : part) written.add(Clip.number(each, 3));
			JsonElement kept = Rows.keep(rows.get(spot, "part"), written);
			rows.set(spot, "part", part[0] == 0 && part[1] == 1 && kept.equals(written) ? null : kept);
		});
	}

	private static float[] part(JsonObject json) {
		float[] part = {0, 1};
		if (!(json.get("part") instanceof JsonArray written) || written.size() != 2) return part;
		for (int i = 0; i < 2; i++) {
			if (written.get(i) instanceof JsonPrimitive p && p.isNumber()) part[i] = p.getAsFloat();
		}
		return part;
	}

	private static Move.Movement movement(Rows rows, Rows.Row row) {
		return MoveParser.movement(rows.preview(row.spot()), row.from(), row.to(), "", "", new Parser(rows.file(), new ArrayList<>()));
	}

	private static int linger(Rows.Row window) {
		return window.name().equals("combo") ? 10 : 0;
	}

	private void show(String key, float value, float low, float high, float by) {
		show(key, value, low, high, by, true);
	}

	private void show(String key, float value, float low, float high, float by, boolean editable) {
		used.add(key);
		numbers.get(key).show(value, low, high, by, editable);
	}

	JsonArray numbers(List<String> keys) {
		JsonArray shown = new JsonArray();
		for (String key : keys) shown.add(Clip.number(numbers.get(key).shown(), 3));
		return shown;
	}

	private void show(List<String> keys, Vec3 value, float low, float high, float by, boolean editable) {
		for (Direction.Axis axis : Direction.Axis.values()) show(keys.get(axis.ordinal()), (float) value.get(axis), low, high, by, editable);
	}

	private void show(String key, String picked) {
		used.add(key);
		Selector<String> selector = choices.get(key);
		// Selector compares with ==
		selector.setSelected(selector.getCandidates().stream().filter(picked::equals).findFirst().orElse(picked), false);
	}

	private void show(JsonObject json, Parser parser, String... flags) {
		for (String flag : flags) {
			used.add(flag);
			toggles.get(flag).setOn(Fields.flag(json, flag, ON.contains(flag), "", parser), false);
		}
	}

	// reads through the effect files, too much for every frame of a playing preview
	void refreshGameOnly() {
		Rows.Row row = screen.rows.picked();
		if (row == null) return;
		Component unseen = PreviewEffects.unseen(screen.rows.get(), row.spot(), screen.mob() == null);
		gameOnly.setText(unseen == null ? Component.empty() : unseen).setDisplay(unseen != null);
	}

	void refresh() {
		Rows.Row row = screen.rows.picked();
		if (row == null) return;
		used.clear();
		title.setText(RowLanes.name(screen, row).copy().withStyle(ChatFormatting.BOLD));
		List<Component> wrong = screen.rows.errors(row).stream().map(OpenRows::line).toList();
		errors.setText(CommonComponents.joinLines(wrong).copy().withStyle(s -> s.withColor(EditorTheme.current().errorText())))
			.setDisplay(!wrong.isEmpty());
		Component hits = row.spot().kind() == Rows.Kind.SKIPS ? skips(row) : dummy.touched(row.spot());
		touched.setText(hits == null ? Component.empty() : hits).setDisplay(hits != null);
		float length = screen.length();
		if (row.point()) {
			show("time", row.from(), 0, length, 0.025F);
		} else {
			show("from", row.from(), 0, length, 0.025F);
			show("to", row.to(), 0, length, 0.025F);
		}
		Rows rows = screen.rows.get();
		switch (row.spot().kind()) {
			case EVENTS, TICKS -> actions(rows, row);
			case HITBOXES -> {
				actions(rows, row);
				hitbox(rows, row);
			}
			case MOVEMENT -> {
				Move.Movement movement = movement(rows, row);
				boolean pushes = rows.get(row.spot(), "impulse") != null;
				show("mode", pushes ? "impulse" : "keyframes");
				if (pushes) show(PUSH, movement.impulse(), -2, 2, 0.05F, true);
				else spot(rows, row);
				show("relative", movement.body() ? "body" : "look");
				show("input", movement.input(), 0, 1, 0.05F);
				show(rows.preview(row.spot()), new Parser(rows.file(), new ArrayList<>()), "reset", "turn");
				used.add("aim");
				toggles.get("aim").setOn(rows.get(row.spot(), "aim") != null, false);
				Move.Aim aim = movement.aim();
				if (aim != null) {
					show("aim_range", aim.range(), 0, 10, 0.5F);
					show("aim_angle", aim.angle(), 0, 180, 5);
					show("aim_gap", aim.gap(), 0, 3, 0.1F);
					show("aim_stretch", aim.stretch(), 0, 3, 0.1F);
				}
			}
			case WINDOWS -> {
				JsonObject json = rows.copy(row.spot());
				Parser parser = new Parser(rows.file(), new ArrayList<>());
				used.add("name");
				if (!name.isFocused()) name.setText(row.name(), false);
				if (row.to() >= screen.animation().length()) show("linger", Fields.whole(json, "linger", linger(row), 72000, "", parser), 0, 40, 1);
				show(json, parser, "early");
			}
			case STOPS -> {
				List<String> inputs = new ArrayList<>(INPUTS);
				inputs.addAll(ClientIds.ids(IdKind.KEY));
				if (!inputs.equals(choices.get("input_key").getCandidates())) choices.get("input_key").setCandidates(inputs);
				show("input_key", row.name());
			}
			case SKIPS -> {
				JsonElement when = rows.get(row.spot(), "when");
				boolean block = AnimationSkip.isBlock(when);
				show("when", block ? "block" : when instanceof JsonPrimitive p ? p.getAsString() : "");
				if (block) {
					used.add("condition");
					condition.setText(PlayRows.worksOut(when) ? HeldField.held(when) : Component.translatable(LANG + "condition." + when.getAsString()));
				}
				AnimationSkip skip = skip(rows, row);
				if (skip != null && skip.when() != AnimationSkip.When.LAND && skip.when() != AnimationSkip.When.HIT)
					show("try_at", screen.rowPreview.tried(rows, skip), skip.from(), skip.to(), 0.025F);
			}
			case CARRY -> {
			}
			case CAMERA -> camera(rows.preview(row.spot()));
			case EFFECTS -> effect(rows, row);
			case CONTACTS -> {
				effect(rows, row);
				show("hand", rows.get(row.spot(), "hand") instanceof JsonPrimitive p && p.getAsString().equals("off") ? "off" : "main");
				show("every", rows.get(row.spot(), "every") instanceof JsonPrimitive p && p.isNumber() ? p.getAsFloat() : 0, 0, 2, 0.01F);
			}
		}
		String hand = LANG + (row.spot().kind() == Rows.Kind.CONTACTS ? "hand.contacts.tooltip" : "hand.tooltip");
		fields.get("hand").style(s -> s.tooltips(Component.translatable(hand)));
		fields.forEach((key, field) -> field.setDisplay(used.contains(key)));
		used.stream().filter(held::containsKey).forEach(key -> held.get(key).refresh());
		arrow.style(s -> s.backgroundTexture((moreOpen ? Timeline.OPEN : Timeline.CLOSED).copy().setColor(EditorTheme.current().text)));
		more.setDisplay(moreOpen && used.contains("more"));
	}

	@Nullable
	private Component skips(Rows.Row row) {
		AnimationSkip skip = skip(screen.rows.get(), row);
		if (skip == null || skip.when() != AnimationSkip.When.HIT || !RowPreview.skips) return null;
		Float at = screen.rowPreview.hit(screen.rowPreview.step(), skip.index());
		return at == null ? Component.translatable(LANG + "skips.misses") : Component.translatable(LANG + "skips.hits", Clip.text(at));
	}

	private void effect(Rows rows, Rows.Row row) {
		used.add("effect");
		if (effect.refresh(rows, row)) used.add("passed");
	}

	private void camera(JsonObject json) {
		for (String angle : new String[] {"roll", "yaw", "pitch"})
			show("camera_" + angle, json.get(angle) instanceof JsonPrimitive p && p.isNumber() ? p.getAsFloat() : 0, -45, 45, 0.5F);
		used.add("easing");
		easing.setActive(true);
		easing.setSelected(Easing.byName(json.get("easing") instanceof JsonPrimitive p ? p.getAsString() : "linear"), false);
	}

	private void actions(Rows rows, Rows.Row row) {
		used.add("actions");
		JsonElement written = rows.actions(row.spot());
		int count = switch (written) {
			case null -> 0;
			case JsonArray list -> list.size();
			default -> 1;
		};
		String suffix = count == 0 ? ".none" : count == 1 ? ".one" : "";
		actions.setText(Component.translatable(LANG + "actions" + suffix, count));
		fields.get("actions").style(s -> s.tooltips(Component.translatable(LANG + "actions." + row.spot().kind().name().toLowerCase(Locale.ROOT) + ".tooltip",
			rows.target(row.spot()))));
	}

	private void spot(Rows rows, Rows.Row row) {
		boolean editable = showKeyframe(rows, row);
		Vec3 way = rows.keys().way(row.spot(), screen.time());
		if (way != null) show(SPOT, way, -10, 10, 0.05F, editable);
		used.add("easing");
		easing.setActive(rows.keys().place(row.spot(), screen.time()) == Place.ON);
		Float next = row.keys().stream().filter(at -> at > screen.time() - 0.0005F).findFirst().orElse(null);
		String easingName = next != null && rows.keys().get(row.spot(), next, "easing") instanceof JsonPrimitive p ? p.getAsString() : "linear";
		easing.setSelected(Easing.byName(easingName), false);
	}

	private boolean showKeyframe(Rows rows, Rows.Row row) {
		Place place = rows.keys().place(row.spot(), screen.time());
		String langKey = LANG + "keyframe." + place.name().toLowerCase(Locale.ROOT);
		boolean editable = place == Place.ON || place == Place.FREE;
		if (!rows.keys().isStill(row.spot())) used.add("keyframe");
		keyframe.setText(Component.translatable(langKey, Clip.text(screen.time())));
		keyframe.style(s -> s.tooltips(Component.translatable(langKey + ".tooltip")));
		used.add("key");
		String action = LANG + "key." + (place == Place.ON ? "delete" : "add");
		key.setText(action).setActive(editable);
		key.style(s -> s.tooltips(Component.translatable(editable ? action + ".tooltip" : langKey + ".tooltip")));
		return rows.keys().canChange(row.spot(), screen.time());
	}

	private void hitbox(Rows rows, Rows.Row row) {
		JsonObject json = rows.preview(row.spot());
		Parser parser = new Parser(rows.file(), new ArrayList<>());
		Move.Area area = rows.keys().area(row.spot(), screen.time());
		show("shape", row.name());
		used.add("more");
		show(json, parser, "allies", "through_walls");
		used.add("target");
		if (!target.isFocused()) target.setText(rows.target(row.spot()), false);
		if (area == null) return;
		if (area.shape() == Move.Shape.BLADE) {
			show("hand", MoveParser.hand(json, "", parser) == InteractionHand.OFF_HAND ? "off" : "main");
			float[] part = part(json);
			show("part_from", part[0], 0, 1, 0.05F);
			show("part_to", part[1], 0, 1, 0.05F);
			show("blade_range", area.range(), 0, 10, 0.1F);
			return;
		}
		if (area.shape() == Move.Shape.THROWN) {
			Move.Thrown thrown = MoveParser.thrown(json, area.shape(), "", parser);
			show("thrown_range", area.range(), 1, 20, 0.5F);
			show("speed", thrown.speed(), 0.1F, 4, 0.1F);
			show("width_thrown", thrown.width(), 0.1F, 4, 0.1F);
			show("pierce", thrown.pierce(), 0, 10, 1);
			show(json, parser, "returns", "recall");
			show("spin", thrown.spin(), -180, 180, 5);
			show("tilt", thrown.tilt(), -180, 180, 5);
			return;
		}
		boolean editable = showKeyframe(rows, row);
		if (area.shape() == Move.Shape.BOX) show(SIZE, area.size(), 0.1F, 10, 0.1F, editable);
		else show("range", area.range(), 0.1F, 10, 0.1F, editable);
		if (area.shape() == Move.Shape.ARC) {
			show("angle", area.angle(), 1, 360, 5, editable);
			show("arc_height", area.height(), 0, 10, 0.1F, editable);
		}
		show("yaw", area.yaw(), -180, 180, 5, editable);
		show(OFFSET, area.offset(), -5, 5, 0.1F, editable);
	}
}
