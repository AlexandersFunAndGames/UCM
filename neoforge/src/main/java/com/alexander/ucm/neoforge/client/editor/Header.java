package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.anim.CustomQuery;
import com.alexander.ucm.editor.model.Completion;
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
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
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
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

class Header {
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
				form.addChild(setting("events", "trigger", trigger(trigger)));
				ResourceLocation triggerId = Parser.id(trigger);
				Trigger picked = triggerId == null ? null : Triggers.REGISTRY.get(triggerId);
				if (picked == null || picked.self() != ValueType.WORLD || header.containsKey("entities"))
					form.addChild(setting("events", "entities", entities(header.get("entities"))));
				form.addChild(setting("events", "priority", field("priority", header.get("priority")), new JsonPrimitive(0)));
				if (picked != null && picked.key() != null || header.containsKey("key")) {
					IdKind kind = picked == null ? null : picked.key();
					Component any = Component.translatable("ucm.editor.header.key.any");
					form.addChild(setting("events", "key", kind != null ? listed("key", kind, header.get("key"), any) : field("key", header.get("key"))));
				}
			}
			case GOAL -> {
				form.addChild(setting("goals", "entities", entities(header.get("entities"))));
				form.addChild(setting("goals", "priority", field("priority", header.get("priority"))));
				form.addChild(setting("goals", "state", types("state", header.get("state"))));
				form.addChild(fold());
				if (view.advanced) advanced(form, header);
			}
			case FUNCTION -> {
				form.addChild(setting("functions", "params", types("params", header.get("params"))));
				form.addChild(setting("functions", "returns", returns(header.get("returns"))));
			}
			case QUERY -> form.addChild(queryHint());
			case OVERRIDE -> {
				form.addChild(row("overrides", "target", field("target", header.get("target"))));
				form.addChild(row("overrides", "path", field("path", header.get("path"))));
				form.addChild(row("overrides", "priority", field("priority", header.get("priority"))));
			}
		}
		return form;
	}

	private Label queryHint() {
		ResourceLocation id = view.schema.file();
		String namespace = id.getNamespace(), name = id.getPath().substring(CustomQuery.QUERIES.length());
		Label hint = BlockView.plain(Component.translatable(namespace.contains("-") ? "ucm.editor.queries.reads.own" : "ucm.editor.queries.reads",
			"q." + name, namespace.contains("-") ? namespace : "q." + namespace + "." + name));
		hint.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.WRAP));
		return hint;
	}

	UIElement fold() {
		Button fold = new Button().setText("ucm.editor.advanced").addPreIcon(view.advanced ? Themes.UP : Themes.DOWN);
		fold.layout(l -> l.width(84));
		fold.setOnClick(e -> {
			view.flush();
			view.advanced = !view.advanced;
			BlockView.later(view::rebuild);
		});
		fold.setId(BlockView.FOLD);
		view.fields.put(BlockView.FOLD, fold);
		return fold;
	}

	private void advanced(UIElement form, Map<String, JsonElement> header) {
		UIElement selector = selector(header.get("selector"));
		selector.setId("goal_selector");
		form.addChild(setting("goals", "selector", selector, new JsonPrimitive("goal")));
		boolean brain = header.get("selector") instanceof JsonPrimitive p && p.getAsString().equals("brain");
		if (brain || header.containsKey("activity")) {
			UIElement activity = listed("activity", IdKind.ACTIVITY, header.get("activity"), Component.translatable("ucm.editor.id.pick"));
			activity.setId("activity");
			form.addChild(setting("goals", "activity", activity));
		}
		if (!brain || header.containsKey("flags")) form.addChild(setting("goals", "flags", flags(header.get("flags"))));
		boolean moves = header.get("flags") instanceof JsonArray flags
			&& Stream.of("move", "look", "jump").anyMatch(flag -> flags.contains(new JsonPrimitive(flag)));
		if (!brain || header.containsKey("replaceable")) {
			form.addChild(setting("goals", "replaceable", option(header, "replaceable", true), new JsonPrimitive(true)));
		}
		if (!brain || header.containsKey("pause_brain")) {
			form.addChild(setting("goals", "pause_brain", option(header, "pause_brain", moves), new JsonPrimitive(moves)));
		}
	}

	static Selector<String> triggers(String trigger) {
		List<String> triggers = new ArrayList<>();
		for (Trigger t : Triggers.REGISTRY) triggers.add(Parser.shortId(Triggers.REGISTRY.getKey(t)));
		if (!triggers.contains(trigger)) triggers.add(trigger);
		Selector<String> selector = new Dropdown<String>().setCandidates(triggers).setSelected(trigger, false);
		selector.setCandidateUIProvider(id -> {
			ResourceLocation key = Parser.id(id);
			String lang = key == null ? "" : "ucm.trigger." + key.getNamespace() + "." + key.getPath();
			Label label = described(new Label(), lang, id);
			Component from = key == null ? null : Completion.from(key);
			if (from != null) label.style(s -> s.tooltips(Component.translatableWithFallback(lang + ".desc", id), from));
			return label;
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

	static Label described(Label label, String lang, String fallback) {
		label.setText(Component.translatableWithFallback(lang, fallback));
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER));
		if (Language.getInstance().has(lang + ".desc")) label.style(s -> s.tooltips(Component.translatable(lang + ".desc")));
		return label;
	}

	private UIElement listed(String key, IdKind kind, @Nullable JsonElement value, Component empty) {
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw(key, value);
		IdSearch search = new IdSearch(IdSearch.known(kind), empty) {
			// a new data key or activity can be made here, without a namespace too
			@Override
			String left() {
				String known = super.left();
				return known == null && (kind == IdKind.DATA_KEY || kind == IdKind.ACTIVITY) ? textField.getValue().trim() : known;
			}

			@Override
			String onlyMatch() {
				String typed = left();
				return typed == null ? super.onlyMatch() : typed;
			}
		};
		if (value != null) search.setSelected(value.getAsString(), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			if (picked.isEmpty()) file.clear(key);
			else file.setHeader(key, new JsonPrimitive(picked));
			view.edited(false);
		});
		search.setActive(view.editable());
		view.fields.put(key, search);
		return search;
	}

	UIElement field(String key, @Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw(key, value);
		boolean numeric = key.equals("priority");
		TextField field = new TextField();
		// goals have no default priority, the loader requires one
		boolean required = key.equals("target") || key.equals("name") && file.kind() == ScriptFile.Kind.KEY
			|| numeric && file.kind() == ScriptFile.Kind.GOAL;
		if (required) field.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.header.required")));
		else if (numeric) field.textFieldStyle(s -> s.placeholder(Component.literal("0")));
		Predicate<String> fits = text -> !numeric || text.isBlank() || Parser.whole(BlockView.number(text));
		view.commitOn(field, value == null ? "" : value.getAsString(), fits, text -> {
			if (text.isBlank()) file.clear(key);
			else file.setHeader(key, numeric ? BlockView.number(text) : new JsonPrimitive(text));
		});
		view.fields.put(key, field);
		return field;
	}

	private UIElement selector(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonPrimitive p && SELECTORS.contains(p.getAsString()))) return view.raw("selector", value);
		return picker(view, SELECTORS, value == null ? "goal" : value.getAsString(), "ucm.editor.goals.selector.", picked -> {
			// keys the new selector does not allow would fail the load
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
			chips.addChild(chip(view, IdSearch.entityName(id), () -> {
				List<String> remaining = new ArrayList<>(ids);
				remaining.remove(id);
				setEntities(remaining);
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
		search.setId("entities");
		view.fields.put("entities", search);
		return column.addChild(search);
	}

	static UIElement chip(BlockView view, Component name, Runnable remove) {
		UIElement chip = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2).height(14).paddingHorizontal(3));
		chip.style(s -> s.background(BlockView.sprite(16, 1, 0x404040)));
		chip.addChild(BlockView.white(name));
		if (view.editable()) chip.addChild(view.button(Themes.REMOVE, "ucm.editor.header.entities.remove", remove));
		return chip;
	}

	private UIElement setting(String folder, String key, UIElement input) {
		return setting(folder, key, input, null);
	}

	private UIElement setting(String folder, String key, UIElement input, @Nullable JsonElement fallback) {
		UIElement row = row(folder, key, input);
		view.overrides.spot(row, key, fallback);
		return row;
	}

	static UIElement row(String folder, String key, UIElement input) {
		// taffy gets the height wrong with flex(1) once the input has to wrap
		input.layout(l -> l.flexGrow(1).flexShrink(1).minWidth(100));
		return new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.FLEX_START).gapAll(4))
			.addChildren(name(folder, key), input);
	}

	// never splits, the row around it wraps it as a whole
	static UIElement together(float gap, UIElement... parts) {
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(gap).flexShrink(1).minWidth(0))
			.addChildren(parts);
	}

	static Component label(String folder, String key) {
		return Component.translatable("ucm.editor." + folder + "." + key);
	}

	static Label name(String folder, String key) {
		Label label = new Label();
		label.setText(label(folder, key));
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER));
		label.layout(l -> l.width(84).height(14));
		label.style(s -> s.tooltips(help(folder, key)));
		return label;
	}

	static Component[] help(String folder, String key) {
		String lang = "ucm.editor.field." + folder + "." + key;
		List<Component> lines = new ArrayList<>(List.of(Component.translatable(lang)));
		if (Language.getInstance().has(lang + ".example")) lines.add(Component.translatable(lang + ".example").withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("ucm.editor.field.key", key).withStyle(ChatFormatting.GRAY));
		return lines.toArray(Component[]::new);
	}

	UIElement choice(String key, @Nullable JsonElement value, String lang, Component unset, Consumer<Boolean> write) {
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) return view.raw(key, value);
		String current = value == null ? "unset" : value.getAsBoolean() ? "on" : "off";
		Selector<String> selector = picker(view, List.of("unset", "on", "off"), current, lang,
			picked -> write.accept(picked.equals("unset") ? null : picked.equals("on")));
		selector.setCandidateUIProvider(id -> {
			Label label = described(new Label(), lang + id, id);
			if (id.equals("unset")) label.setText(unset);
			return label;
		});
		view.fields.put(key, selector);
		return selector;
	}

	static Selector<String> picker(BlockView view, List<String> options, String current, String lang, Consumer<String> write) {
		Selector<String> selector = new Dropdown<String>().setCandidates(options).setSelected(current, false);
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
		if (value != null && !(value instanceof JsonObject object
			&& object.entrySet().stream().allMatch(e -> e.getValue() instanceof JsonPrimitive p && p.isString()))) return view.raw(key, value);
		JsonObject types = value == null ? new JsonObject() : value.getAsJsonObject();

		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		List<String> names = new ArrayList<>(types.keySet());
		for (int i = 0; i < names.size(); i++) column.addChild(typed(key, i, names.get(i)));
		if (view.editable()) column.addChild(view.button(Themes.ADD, "ucm.editor.header." + key + ".add", () -> addTyped(key)).setId(key + "_add"));
		view.fields.put(key, column);
		return column;
	}

	private UIElement typed(String key, int index, String name) {
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3))
			.setId(key + "_row");
		TextField field = new TextField();
		field.layout(l -> l.width(70));
		Predicate<String> builtIn = typed -> key.equals("state") && ScriptFile.takenByGoal(typed);
		view.commitOn(field, name, typed -> typed.isBlank() || Parser.isName(typed.trim()) && !builtIn.test(typed.trim()), text -> {
			JsonObject types = file.header().get(key).getAsJsonObject();
			String old = new ArrayList<>(types.keySet()).get(index);
			String next = text.trim();
			if (next.equals(old)) return;
			if (next.isEmpty() || types.has(next) || builtIn.test(next)) {
				if (builtIn.test(next)) view.say(Component.translatable("ucm.editor.header.state.built_in", next));
				else if (!next.isEmpty()) view.say(Component.translatable("ucm.editor.header." + key + ".taken", next));
				// notifies so the red goes away too
				field.setText(old, true);
				return;
			}
			setTyped(key, index, next, types.get(old).getAsString());
			// no rebuild, it would eat the click that blurred the field
			view.renamed(key + "." + old, key + "." + next);
		});
		view.fields.put(key + "." + name, field);
		row.addChild(field);

		Supplier<String> type = () -> new ArrayList<>(file.header().get(key).getAsJsonObject().entrySet()).get(index).getValue().getAsString();
		Consumer<String> write = picked -> {
			JsonObject types = file.header().get(key).getAsJsonObject();
			setTyped(key, index, new ArrayList<>(types.keySet()).get(index), picked);
		};
		typeControls(row, baseTypes(ValueType.names()), type, write);

		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.header." + key + ".remove", () -> {
			JsonObject types = file.header().get(key).getAsJsonObject().deepCopy();
			types.remove(new ArrayList<>(types.keySet()).get(index));
			if (types.isEmpty()) file.clear(key);
			else file.setHeader(key, types);
			view.edited(true);
		}));
		return row;
	}

	private void addTyped(String key) {
		JsonObject types = file.header().get(key) instanceof JsonObject object ? object.deepCopy() : new JsonObject();
		String base = key.equals("params") ? "input" : "value", name = base;
		for (int i = 2; types.has(name); i++) name = base + "_" + i;
		types.addProperty(name, "any");
		file.setHeader(key, types);
		view.edited(true);
		String path = key + "." + name;
		BlockView.later(() -> {
			TextField field = (TextField) view.fields.get(path);
			field.focus();
			field.setSelection(0, field.getRawText().length());
		});
	}

	private void setTyped(String key, int index, String name, String type) {
		JsonObject types = new JsonObject();
		int i = 0;
		for (Map.Entry<String, JsonElement> entry : file.header().get(key).getAsJsonObject().entrySet()) {
			if (i++ == index) types.addProperty(name, type);
			else types.add(entry.getKey(), entry.getValue());
		}
		file.setHeader(key, types);
	}

	private UIElement returns(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonPrimitive p && p.isString())) return view.raw("returns", value);
		Supplier<String> type = () -> file.header().get("returns") instanceof JsonPrimitive p ? p.getAsString() : "nothing";
		List<String> options = baseTypes(ValueType.names());
		options.addFirst("nothing");
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		view.fields.put("returns", typeControls(row, options, type, picked -> {
			if (picked.equals("nothing")) file.clear("returns");
			else file.setHeader("returns", new JsonPrimitive(picked));
			BlockView.later(view::rebuild);
		}));
		return row;
	}

	// lists and maps are left out, typeControls has switches for them
	List<String> baseTypes(List<String> names) {
		// own types go first, the built in ones push them below the fold
		List<String> types = new ArrayList<>(view.schema.ids().types().keySet().stream().map(ResourceLocation::toString).sorted().toList());
		names.stream().filter(name -> !name.startsWith("list<") && !name.startsWith("map<")).forEach(types::add);
		return types;
	}

	Selector<String> typeControls(UIElement row, List<String> options, Supplier<String> type, Consumer<String> write) {
		String current = type.get();
		ValueType known = view.schema.type(element(current));
		String element = known == null ? element(current) : known.toString();
		if (!options.contains(element)) options.add(element);
		Selector<String> selector = picker(view, options, element, "ucm.editor.type.", picked -> {
			String old = type.get();
			boolean single = picked.equals("nothing") || element(old).equals(old);
			write.accept(single ? picked : old.substring(0, old.indexOf('<') + 1) + picked + ">");
		});
		selector.setCandidateUIProvider(id -> {
			if (id.isEmpty()) return new Label().setText("ucm.editor.not_set");
			ValueType custom = view.schema.type(id);
			if (custom == null || !custom.isObject()) return described(new Label(), "ucm.editor.type." + id, id);
			Label label = new Label();
			label.setText(BlockView.typeName(custom));
			label.textStyle(s -> s.textAlignVertical(Vertical.CENTER));
			return label;
		});
		selector.layout(l -> l.width(96));
		// ldlib2 only shows 5 rows once the list has to scroll
		selector.selectorStyle(s -> s.maxItemCount(11).scrollerViewHeight(103));
		row.addChild(selector);
		if (current.equals("nothing") || current.isEmpty()) return selector;

		for (String kind : List.of("list", "map")) {
			Switch toggle = new Switch().setOn(!element.equals(current) && current.startsWith(kind), false);
			toggle.setOnSwitchChanged(on -> {
				view.flush();
				String picked = element(type.get());
				write.accept(on ? kind + "<" + picked + ">" : picked);
				view.edited(true);
			});
			toggle.setActive(view.editable());
			row.addChild(new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3))
				.addChildren(toggle, BlockView.plain(Component.translatable("ucm.editor.header.types." + kind))));
		}
		return selector;
	}

	// one level only, the switches make no more
	private static String element(String type) {
		boolean holds = type.endsWith(">") && (type.startsWith("list<") || type.startsWith("map<"));
		return holds ? type.substring(type.indexOf('<') + 1, type.length() - 1) : type;
	}
}
