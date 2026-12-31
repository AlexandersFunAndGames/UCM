package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.ListOf;
import com.alexander.ucm.editor.model.Slot.MapOf;
import com.alexander.ucm.editor.model.Slot.Raw;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.ValueType;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

class RootRows {
	static void goal(BlockView view, Map<String, Slot> roots) {
		for (String name : List.of("can_start", "can_continue")) {
			view.addScrollViewChild(view.section(name));
			view.addScrollViewChild(view.value(name, roots.get(name), BlockView.condition(name)));
		}
		Label cooldown = view.section("cooldown");
		view.overrides.spot(cooldown, "cooldown", new JsonPrimitive(0));
		view.addScrollViewChild(cooldown);
		var number = new NodeType.Input("cooldown", InputKind.VALUE, ValueType.NUMBER, false, new JsonPrimitive(0), null);
		view.addScrollViewChild(view.value("cooldown", roots.get("cooldown"), number));
		Slot phases = roots.get("phases");
		for (String name : List.of("start", "tick", "stop")) {
			if (phases != null && !name.equals("stop") && !roots.containsKey(name)) continue;
			view.addScrollViewChild(view.section(name));
			view.addScrollViewChild(view.actions(name, roots.get(name) instanceof ListOf list ? list : null));
		}

		view.addScrollViewChild(view.section("phases"));
		if (phases instanceof ListOf list) {
			for (int i = 0; i < list.items().size(); i++) view.addScrollViewChild(phase(view, i, list.items().size(), list.items().get(i)));
		} else if (phases != null) {
			view.addScrollViewChild(view.raw("phases", phases.encode()));
			return;
		}
		if (view.editable()) view.addScrollViewChild(view.button(Themes.ADD, "ucm.editor.phase.add", () -> view.host.prompt("ucm.editor.phase.name", "", ".*", name -> {
			if (name.isBlank()) return;
			view.file.addPhase(name.trim());
			view.edited(true);
		})));
	}

	static void state(BlockView view, Map<String, Slot> roots) {
		for (String name : List.of("on_start", "on_tick", "on_end")) {
			view.addScrollViewChild(view.section(name));
			view.addScrollViewChild(view.actions(name, roots.get(name) instanceof ListOf list ? list : null));
		}
	}

	static void formula(BlockView view, Map<String, Slot> roots) {
		if (roots.get("statements") instanceof ListOf list) view.addScrollViewChild(view.actions("statements", list));
		else view.addScrollViewChild(view.value("value", roots.get("value"), new NodeType.Input("value", InputKind.VALUE, ValueType.NUMBER, false, null, null)));
	}

	static void attack(BlockView view, Map<String, Slot> roots) {
		view.addScrollViewChild(view.section("can_start"));
		view.addScrollViewChild(view.value("can_start", roots.get("can_start"), BlockView.condition("can_start")));
		Map<String, JsonElement> header = view.file.header();
		// only a click has a vanilla attack to fall back to
		if (roots.containsKey("can_start") && header.get("input") instanceof JsonPrimitive p && p.getAsString().equals("click")) {
			view.addScrollViewChild(Header.row("attacks", "vanilla_attack", new Header(view).option(header, "vanilla_attack", false)));
		}
		view.addScrollViewChild(view.section("start"));
		UIElement start = view.actions("start", roots.get("start") instanceof ListOf list ? list : null);
		view.fields.put("start", start);
		view.addScrollViewChild(start);
	}

	private static UIElement phase(BlockView view, int index, int count, Slot slot) {
		String path = "phases[" + index + "]";
		if (!(slot instanceof MapOf phase)) return view.raw(path, slot.encode());
		UIElement frame = new UIElement().layout(l -> l.gapAll(2).paddingAll(3).marginBottom(3));
		frame.style(s -> s.background(BlockView.sprite(0, 2, 0x5A5A5A)));
		view.elements.put(path, frame);

		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		row.addChildren(stepName(view, path, "name"), phaseField(view, path, "name", phase.entries().get("name")));
		row.addChildren(stepName(view, path, "duration"), phaseField(view, path, "duration", phase.entries().get("duration")));
		Switch windup = new Switch().setOn(phase.entries().get("windup") instanceof Raw raw && raw.encode().equals(new JsonPrimitive(true)), false);
		windup.setOnSwitchChanged(on -> {
			view.flush();
			view.file.set(path + ".windup", on ? new Raw(new JsonPrimitive(true)) : null);
			view.edited(false);
		});
		windup.setActive(view.editable());
		view.overrides.spot(windup, path + ".windup", new JsonPrimitive(false));
		row.addChildren(stepName(view, path, "windup"), windup);
		if (view.editable()) {
			if (index > 0) row.addChild(view.button(Themes.UP, "ucm.editor.phase.up", () -> movePhase(view, index, index - 1)));
			if (index < count - 1) row.addChild(view.button(Themes.DOWN, "ucm.editor.phase.down", () -> movePhase(view, index, index + 1)));
			row.addChild(view.button(Themes.REMOVE, "ucm.editor.phase.remove", () -> view.remove(path)));
		}
		frame.addChild(row);

		frame.addChildren(stepName(view, path, "until"), view.value(path + ".until", phase.entries().get("until"), BlockView.condition("until")));
		for (String name : List.of("start", "tick")) {
			frame.addChildren(stepName(view, path, name), view.actions(path + "." + name, phase.entries().get(name) instanceof ListOf list ? list : null));
		}
		return frame;
	}

	private static Label stepName(BlockView view, String phasePath, String key) {
		Label label = BlockView.named(BlockView.inputName(Component.empty()), "phases", key);
		view.overrides.spot(label, phasePath + "." + key, key.equals("windup") ? new JsonPrimitive(false) : null);
		return label;
	}

	private static UIElement phaseField(BlockView view, String phasePath, String key, @Nullable Slot slot) {
		String path = phasePath + "." + key;
		JsonElement value = slot == null ? null : slot.encode();
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw(path, value);
		boolean numeric = key.equals("duration");
		TextField field = new TextField();
		field.layout(l -> l.width(56));
		Predicate<String> fits = text -> !numeric || text.isEmpty() || BlockView.number(text).isNumber();
		view.commitOn(field, value == null ? "" : value.getAsString(), fits,
			text -> view.file.set(path, text.isEmpty() ? null : new Raw(numeric ? BlockView.number(text) : new JsonPrimitive(text))));
		view.overrides.spot(field, path, null);
		return field;
	}

	private static void movePhase(BlockView view, int from, int to) {
		view.file.move("phases", from, to);
		view.selected = null;
		view.edited(true);
	}
}
