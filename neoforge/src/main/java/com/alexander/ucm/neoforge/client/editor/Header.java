package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

class Header {
	private static final Set<String> NUMBERS = Set.of("priority", "cooldown");
	private static final List<String> SELECTORS = List.of("goal", "target", "brain");
	private static final List<String> FLAGS = List.of("move", "look", "jump", "target");

	private final BlockView view;
	private final ScriptFile file;

	Header(BlockView view) {
		this.view = view;
		file = view.file;
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(2).paddingVertical(2));
		Map<String, JsonElement> header = file.header();
		switch (file.kind()) {
			case EVENT -> {
				String trigger = header.get("trigger") instanceof JsonPrimitive p ? p.getAsString() : "";
				form.addChild(row("events", "trigger", trigger(trigger)));
				ResourceLocation triggerId = Parser.id(trigger);
				Trigger picked = triggerId == null ? null : Triggers.REGISTRY.get(triggerId);
				if (picked == null || picked.self() != ValueType.LEVEL || header.containsKey("entities")) form.addChild(row("events", "entities", entities(header.get("entities"))));
				form.addChild(row("events", "priority", field("priority", header.get("priority"), "-?[0-9]*")));
				if (picked != null && picked.flag() != null || header.containsKey("key")) form.addChild(row("events", "key", field("key", header.get("key"), ".*")));
			}
			case GOAL -> {
				form.addChild(row("goals", "entities", entities(header.get("entities"))));
				form.addChild(row("goals", "priority", field("priority", header.get("priority"), "-?[0-9]*")));
				form.addChild(row("goals", "cooldown", field("cooldown", header.get("cooldown"), "[0-9.]*")));
				form.addChild(row("goals", "state", types("state", header.get("state"))));
				form.addChild(fold());
				if (view.advanced) advanced(form, header);
			}
			case FUNCTION -> {
				form.addChild(row("functions", "params", types("params", header.get("params"))));
				form.addChild(row("functions", "returns", field("returns", header.get("returns"), "[a-z0-9_<>]*")));
			}
			case OVERRIDE -> {
				form.addChild(row("overrides", "target", field("target", header.get("target"), ".*")));
				form.addChild(row("overrides", "priority", field("priority", header.get("priority"), "-?[0-9]*")));
			}
		}
		return form;
	}

	UIElement fold() {
		Button fold = new Button().setText("ucm.editor.advanced").addPreIcon(view.advanced ? Themes.UP : Themes.DOWN);
		fold.layout(l -> l.width(84));
		fold.setOnClick(e -> {
			view.flush();
			view.advanced = !view.advanced;
			BlockView.later(view::rebuild);
		});
		view.fields.put(BlockView.FOLD, fold);
		return fold;
	}

	private void advanced(UIElement form, Map<String, JsonElement> header) {
		form.addChild(row("goals", "selector", selector(header.get("selector"))));
		boolean brain = header.get("selector") instanceof JsonPrimitive p && p.getAsString().equals("brain");
		if (brain || header.containsKey("activity")) form.addChild(row("goals", "activity", field("activity", header.get("activity"), "[a-z0-9_.:/-]*")));
		if (!brain || header.containsKey("flags")) form.addChild(row("goals", "flags", flags(header.get("flags"))));
		boolean moves = header.get("flags") instanceof JsonArray flags && Stream.of("move", "look", "jump").anyMatch(flag -> flags.contains(new JsonPrimitive(flag)));
		if (!brain || header.containsKey("replaceable")) form.addChild(row("goals", "replaceable", option(header, "replaceable", true)));
		if (!brain || header.containsKey("pause_brain")) form.addChild(row("goals", "pause_brain", option(header, "pause_brain", moves)));
	}

	static Selector<String> triggers(String trigger) {
		List<String> triggers = new ArrayList<>();
		for (Trigger t : Triggers.REGISTRY) triggers.add(Parser.shortId(Triggers.REGISTRY.getKey(t)));
		if (!triggers.contains(trigger)) triggers.add(trigger);
		Selector<String> selector = new Selector<String>().setCandidates(triggers).setSelected(trigger, false);
		selector.setCandidateUIProvider(id -> {
			ResourceLocation key = Parser.id(id);
			String lang = key == null ? "" : "ucm.trigger." + key.getNamespace() + "." + key.getPath();
			return described(new Label(), lang, id);
		});
		selector.selectorStyle(s -> s.maxItemCount(11));
		return selector;
	}

	private UIElement trigger(String trigger) {
		Selector<String> selector = triggers(trigger);
		selector.setOnValueChanged(picked -> {
			view.flush();
			file.setTrigger(picked);
			view.edited(true);
		});
		selector.setActive(view.editable());
		view.fields.put("trigger", selector);
		return selector;
	}

	private static Label described(Label label, String lang, String fallback) {
		label.setText(Component.translatableWithFallback(lang, fallback));
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER));
		if (Language.getInstance().has(lang + ".desc")) label.style(s -> s.tooltips(Component.translatable(lang + ".desc")));
		return label;
	}

	UIElement field(String key, @Nullable JsonElement value, String regex) {
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw(key, value);
		boolean numeric = NUMBERS.contains(key);
		TextField field = new TextField().setTextRegexValidator(regex);
		if (numeric && !(file.kind() == ScriptFile.Kind.GOAL && key.equals("priority"))) field.textFieldStyle(s -> s.placeholder(Component.literal("0")));
		view.commitOn(field, value == null ? "" : value.getAsString(), text -> {
			if (text.isBlank()) file.clear(key);
			else file.setHeader(key, numeric ? BlockView.number(text) : new JsonPrimitive(text));
		});
		view.fields.put(key, field);
		return field;
	}

	private UIElement selector(@Nullable JsonElement value) {
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "goal";
		if (value != null && !SELECTORS.contains(current)) return view.raw("selector", value);
		return picker(SELECTORS, current, "ucm.editor.goals.selector.", picked -> {
			Map<String, JsonElement> header = file.header();
			for (String key : picked.equals("brain") ? List.of("flags", "replaceable", "pause_brain") : List.of("activity")) {
				if (header.containsKey(key)) file.clear(key);
			}
			if (picked.equals("goal")) file.clear("selector");
			else file.setHeader("selector", new JsonPrimitive(picked));
			BlockView.later(view::rebuild);
		});
	}

	private UIElement flags(@Nullable JsonElement value) {
		List<String> on = new ArrayList<>();
		if (value instanceof JsonArray array) {
			for (JsonElement item : array) {
				if (!(item instanceof JsonPrimitive p) || !p.isString() || !FLAGS.contains(p.getAsString())) return view.raw("flags", value);
				on.add(p.getAsString());
			}
		} else if (value != null) return view.raw("flags", value);

		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		for (String flag : FLAGS) {
			Switch toggle = new Switch().setOn(on.contains(flag), false);
			toggle.setOnSwitchChanged(enabled -> {
				view.flush();
				List<String> next = new ArrayList<>(on);
				if (enabled) next.add(flag);
				else next.remove(flag);
				if (next.isEmpty()) file.clear("flags");
				else {
					JsonArray array = new JsonArray();
					next.forEach(array::add);
					file.setHeader("flags", array);
				}
				view.edited(true);
			});
			toggle.setActive(view.editable());
			row.addChildren(toggle, described(BlockView.plain(Component.empty()), "ucm.editor.goals.flags." + flag, flag));
		}
		view.fields.put("flags", row);
		return row;
	}

	private UIElement option(Map<String, JsonElement> header, String key, boolean fallback) {
		JsonElement value = header.get(key);
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) return view.raw(key, value);
		Switch toggle = new Switch().setOn(value == null ? fallback : value.getAsBoolean(), false);
		toggle.setOnSwitchChanged(on -> {
			view.flush();
			if (on == fallback) file.clear(key);
			else file.setHeader(key, new JsonPrimitive(on));
			view.edited(true);
		});
		toggle.setActive(view.editable());
		view.fields.put(key, toggle);
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW)).addChild(toggle);
	}

	UIElement entities(@Nullable JsonElement value) {
		List<String> ids = new ArrayList<>();
		if (value instanceof JsonPrimitive p && p.isString()) ids.add(p.getAsString());
		else if (value instanceof JsonArray array) {
			for (JsonElement item : array) {
				if (!(item instanceof JsonPrimitive p) || !p.isString()) return view.raw("entities", value);
				ids.add(p.getAsString());
			}
		} else if (value != null) return view.raw("entities", value);

		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		UIElement chips = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).gapAll(2));
		for (String id : ids) {
			chips.addChild(chip(IdSearch.entityName(id), () -> {
				List<String> left = new ArrayList<>(ids);
				left.remove(id);
				setEntities(left);
			}));
		}
		if (!ids.isEmpty()) column.addChild(chips);
		else if (file.kind() != ScriptFile.Kind.EVENT) column.addChild(BlockView.plain(Component.translatable("ucm.editor.header.entities.required")));
		else if (!view.editable()) column.addChild(BlockView.plain(Component.translatable("ucm.editor.header.entities.hint")));
		if (!view.editable()) return column;

		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(IdKind.ENTITIES));
		ids.forEach(known::remove);
		IdSearch search = new IdSearch(known, Component.translatable("ucm.editor.header.entities.add"));
		search.setOnValueChanged(picked -> {
			ResourceLocation id = ResourceLocation.tryParse(picked.startsWith("#") ? picked.substring(1) : picked);
			if (picked.indexOf(':') < 0 || id == null || id.getPath().isEmpty() || ids.contains(picked)) {
				BlockView.later(view::rebuild);
				return;
			}
			List<String> added = new ArrayList<>(ids);
			added.add(picked);
			setEntities(added);
		});
		view.fields.put("entities", search);
		return column.addChild(search);
	}

	UIElement chip(Component name, Runnable remove) {
		UIElement chip = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2).height(14).paddingHorizontal(3));
		chip.style(s -> s.background(BlockView.sprite(16, 1, 0x404040)));
		chip.addChild(BlockView.white(name));
		if (view.editable()) chip.addChild(view.button(Themes.REMOVE, "ucm.editor.header.entities.remove", remove));
		return chip;
	}

	static UIElement row(String folder, String key, UIElement input) {
		input.layout(l -> l.flex(1).minWidth(100));
		Label label = new Label();
		label.setText(Component.translatable("ucm.editor." + folder + "." + key));
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER));
		label.layout(l -> l.width(84).height(14));
		label.style(s -> s.tooltips(help(folder, key)));
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.FLEX_START).gapAll(4))
			.addChildren(label, input);
	}

	static Component[] help(String folder, String key) {
		String lang = "ucm.editor.field." + folder + "." + key;
		List<Component> lines = new ArrayList<>(List.of(Component.translatable(lang)));
		if (Language.getInstance().has(lang + ".example")) lines.add(Component.translatable(lang + ".example").withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("ucm.editor.field.key", key).withStyle(ChatFormatting.GRAY));
		return lines.toArray(Component[]::new);
	}

	UIElement choice(String key, @Nullable JsonElement value, String lang, Consumer<Boolean> write) {
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) return view.raw(key, value);
		String current = value == null ? "unset" : value.getAsBoolean() ? "on" : "off";
		Selector<String> selector = picker(List.of("unset", "on", "off"), current, lang,
			picked -> write.accept(picked.equals("unset") ? null : picked.equals("on")));
		view.fields.put(key, selector);
		return selector;
	}

	Selector<String> picker(List<String> options, String current, String lang, Consumer<String> write) {
		Selector<String> selector = new Selector<String>().setCandidates(options).setSelected(current, false);
		selector.setCandidateUIProvider(id -> described(new Label(), lang + id, id));
		selector.setOnValueChanged(picked -> {
			view.flush();
			view.pend(picked, write);
			view.flush();
		});
		selector.setActive(view.editable());
		return selector;
	}

	private void setEntities(List<String> ids) {
		view.flush();
		if (ids.isEmpty()) file.clear("entities");
		else if (ids.size() == 1) file.setHeader("entities", new JsonPrimitive(ids.getFirst()));
		else {
			JsonArray array = new JsonArray();
			ids.forEach(array::add);
			file.setHeader("entities", array);
		}
		view.edited(true);
	}

	private UIElement types(String key, @Nullable JsonElement value) {
		List<String> parts = new ArrayList<>();
		if (value instanceof JsonObject object) {
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (!(entry.getValue() instanceof JsonPrimitive p) || !p.isString()) return view.raw(key, value);
				parts.add(entry.getKey() + ": " + p.getAsString());
			}
		} else if (value != null) return view.raw(key, value);

		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.header." + key + ".hint")));
		view.commitOn(field, String.join(", ", parts), text -> {
			JsonObject types = new JsonObject();
			for (String part : text.split(",")) {
				if (part.isBlank()) continue;
				int colon = part.indexOf(':');
				if (colon < 0) types.addProperty(part.trim(), "any");
				else types.addProperty(part.substring(0, colon).trim(), part.substring(colon + 1).trim());
			}
			if (types.isEmpty()) file.clear(key);
			else file.setHeader(key, types);
		});
		field.setId(key);
		view.fields.put(key, field);
		return field;
	}
}
