package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

class AttackForm {
	static final Set<String> FOLDED = Set.of("priority", "cooldown");
	private static final String SCRIPT = "script";
	private static final List<String> INPUTS = List.of("click", "hold", "release", "use", "key_1", "key_2", "key_3", "key_4", "hit", "land", SCRIPT);
	private static final Set<String> KEYS = Set.of("name", "description", "input", "holding", "offhand", "after", "vanilla_attack", "priority", "cooldown");
	private static final Set<String> CHARGES = Set.of("hold", "release");
	private static final String COMBO = "combo";

	private final BlockView view;
	private final Header header;
	private final Map<String, JsonElement> values;

	AttackForm(BlockView view) {
		this.view = view;
		header = new Header(view);
		values = view.file.header();
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(4).paddingVertical(2));
		form.addChild(Header.row("attacks", "name", header.field("name", values.get("name"))));
		form.addChild(Header.row("attacks", "description", header.field("description", values.get("description"))));
		form.addChild(Header.row("attacks", "input", input(values.get("input"))));
		form.addChild(Header.row("attacks", "holding", items("holding", "ucm.editor.attacks.holding.any")));
		form.addChild(Header.row("attacks", "offhand", items("offhand", "ucm.editor.attacks.offhand.any")));
		form.addChild(Header.row("attacks", "after", after(values.get("after"))));
		boolean charges = values.get("input") instanceof JsonPrimitive p && CHARGES.contains(p.getAsString());
		if (charges) charging(form, values.get("charging"));
		values.forEach((key, value) -> {
			if (!KEYS.contains(key) && !(charges && key.equals("charging"))) form.addChild(unknown(key, value));
		});
		form.addChild(header.fold());
		if (!view.advanced) return form;
		form.addChild(Header.row("attacks", "priority", number("priority", Integer.MIN_VALUE, Integer.MAX_VALUE)));
		form.addChild(Header.row("attacks", "cooldown", number("cooldown", 0, Moves.MAX_TICKS)));
		return form;
	}

	UIElement unknown(String key, JsonElement value) {
		// clearHeader would read a dot in the key as a path
		view.removers.put(key, () -> view.file.clearHeader(key));
		Label label = BlockView.plain(Component.literal(key));
		label.layout(l -> l.minWidth(84));
		return BlockView.row().layout(l -> l.gapAll(4)).addChildren(label, raw(key, value));
	}

	private UIElement input(@Nullable JsonElement value) {
		String current = value == null ? SCRIPT : value instanceof JsonPrimitive p ? p.getAsString() : "";
		List<String> inputs = new ArrayList<>(INPUTS);
		Collection<String> keys = ClientIds.ids(IdKind.KEY);
		inputs.addAll(inputs.indexOf(SCRIPT), keys);
		if (value != null && (current.equals(SCRIPT) || !inputs.contains(current))) return view.raw("input", value);
		Selector<String> selector = Header.picker(view, inputs, current, "ucm.editor.attacks.input.", picked -> {
			if (picked.equals(SCRIPT)) view.file.clear("input");
			else view.file.setHeader("input", new JsonPrimitive(picked));
			// charging on any other input fails the load
			if (!CHARGES.contains(picked) && values.containsKey("charging")) view.file.clear("charging");
			BlockView.later(view::rebuild);
		});
		selector.setCandidateUIProvider(id -> {
			Label label = Header.described(new Label(), "ucm.editor.attacks.input." + id, PackKeys.name(id));
			if (keys.contains(id)) label.style(s -> s.tooltips(Component.literal(id)));
			return label;
		});
		selector.selectorStyle(s -> s.maxItemCount(Math.min(inputs.size(), 14)));
		view.fields.put("input", selector);
		return selector;
	}

	UIElement items(String key, String empty) {
		JsonElement value = values.get(key);
		if (value != null && !(value instanceof JsonArray)) return view.raw(key, value);
		List<JsonElement> entries = value == null ? List.of() : value.getAsJsonArray().asList();
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		UIElement chips = BlockView.row();
		for (int i = 0; i < entries.size(); i++) {
			int index = i;
			String path = key + "[" + i + "]";
			view.removers.put(path, () -> change(key, list -> list.remove(index)));
			chips.addChild(item(path, entries.get(i)));
		}
		column.addChild(entries.isEmpty() ? BlockView.plain(Component.translatable(empty)) : chips);
		if (!view.editable()) return column;

		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(IdKind.ITEM));
		known.keySet().removeIf(id -> entries.contains(new JsonPrimitive(id)));
		Function<String, ResourceLocation> parse = id -> ResourceLocation.tryParse(id.startsWith("#") ? id.substring(1) : id);
		IdSearch search = search(known, "ucm.editor.attacks.items.add", parse, picked -> change(key, list -> {
			if (!entries.contains(new JsonPrimitive(picked))) list.add(picked);
		}));
		view.fields.put(key, search);
		return column.addChild(search);
	}

	private UIElement item(String path, JsonElement entry) {
		boolean exact = entry instanceof JsonObject;
		if (!((exact ? entry.getAsJsonObject().get("item") : entry) instanceof JsonPrimitive id) || !id.isString()) return raw(path, entry);
		Component name = IdSearch.itemName(id.getAsString());
		UIElement chip = Header.chip(view, exact ? Component.translatable("ucm.editor.attacks.exact", name) : name, () -> view.remove(path));
		if (exact) chip.style(s -> s.tooltips(Component.translatable("ucm.editor.attacks.exact.desc")));
		view.elements.put(path, chip);
		return chip;
	}

	private UIElement after(@Nullable JsonElement value) {
		List<JsonElement> entries = value == null ? List.of() : value instanceof JsonArray list ? list.asList() : List.of(value);
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		for (int i = 0; i < entries.size(); i++) {
			int index = i;
			// a single after entry without [] has no index in error paths
			String path = value instanceof JsonArray ? "after[" + i + "]" : "after";
			view.removers.put(path, () -> change("after", list -> list.remove(index)));
			column.addChild(follow(path, i, entries.get(i)));
		}
		if (!view.editable()) return column;
		IdSearch search = search(IdSearch.known(IdKind.ATTACK), "ucm.editor.attacks.after.add", Parser::id, picked -> change("after", list -> {
			list.add(picked);
			fitWindow(list, list.size() - 1, picked);
		}));
		view.fields.putIfAbsent("after", search);
		return column.addChild(search);
	}

	private UIElement follow(String path, int index, JsonElement entry) {
		JsonObject object = entry instanceof JsonObject o ? o : new JsonObject();
		if (!((entry instanceof JsonObject ? object.get("attack") : entry) instanceof JsonPrimitive attack) || !attack.isString()) return raw(path, entry);
		IdSearch search = search(IdSearch.known(IdKind.ATTACK), "ucm.editor.id.pick", Parser::id, picked -> change("after", list -> {
			if (list.get(index) instanceof JsonObject o) o.addProperty("attack", picked);
			else list.set(index, new JsonPrimitive(picked));
			fitWindow(list, index, picked);
		}));
		search.setSelected(attack.getAsString(), false);
		search.setActive(view.editable());
		search.layout(l -> l.width(150));
		view.fields.put(path, search);

		UIElement window = window(path + ".window", index, attack.getAsString(), object.get("window"));
		Label label = BlockView.plain(Component.translatable("ucm.editor.attacks.window"));
		label.style(s -> s.tooltips(Header.help("attacks", "window")));
		UIElement row = BlockView.row().addChildren(search, label, window);
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.header.entities.remove", () -> view.remove(path)));
		return row;
	}

	private UIElement window(String path, int index, String attack, @Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonPrimitive p && p.isString())) {
			view.removers.put(path, () -> setWindow(index, COMBO));
			return view.raw(path, value);
		}
		String current = value == null ? COMBO : value.getAsString();
		List<String> windows = windows(attack);
		if (!windows.isEmpty()) {
			if (!windows.contains(current)) windows.add(current);
			Selector<String> selector = Header.picker(view, windows, current, "ucm.editor.attacks.window.", picked -> setWindow(index, picked));
			selector.layout(l -> l.width(90));
			view.fields.put(path, selector);
			return selector;
		}
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.literal(COMBO)));
		field.layout(l -> l.width(90));
		view.commitOn(field, value == null ? "" : current, typed -> typed.isEmpty() || Parser.isName(typed),
			typed -> setWindow(index, typed.isEmpty() ? COMBO : typed));
		view.fields.put(path, field);
		return field;
	}

	private void charging(UIElement form, @Nullable JsonElement value) {
		JsonObject charging = value instanceof JsonObject o ? o : new JsonObject();
		JsonElement animation = charging.get("animation"), delay = charging.get("after");
		if (value != null && !(animation instanceof JsonPrimitive)) {
			form.addChild(Header.row("attacks", "charging", raw("charging", value)));
			return;
		}
		IdSearch search = search(IdSearch.known(IdKind.ANIMATION), "ucm.editor.id.pick", Parser::id,
			picked -> changeCharging("animation", new JsonPrimitive(picked)));
		if (animation != null) search.setSelected(animation.getAsString(), false);
		search.setActive(view.editable());
		search.layout(l -> l.flexGrow(1).flexShrink(1).minWidth(100));
		view.fields.put("charging.animation", search);
		UIElement row = BlockView.row().addChild(search);
		if (value != null && view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.header.entities.remove", () -> view.remove("charging")));
		form.addChild(Header.row("attacks", "charging", row));
		UIElement firstPerson = chargingView(charging.get("first_person"));
		firstPerson.setActive(view.editable() && animation != null);
		form.addChild(Header.row("attacks", "charging.first_person", firstPerson));

		UIElement after = number("charging.after", delay, "4", 0, Moves.MAX_TICKS, number -> changeCharging("after", number));
		after.setActive(view.editable() && animation != null);
		form.addChild(Header.row("attacks", "charging.after", after));
	}

	private UIElement chargingView(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw("charging.first_person", value);
		Map<String, Component> known = new LinkedHashMap<>();
		known.put("vanilla", Component.translatable("ucm.editor.attacks.charging.first_person.vanilla"));
		known.put("model", Component.translatable("ucm.editor.attacks.charging.first_person.model"));
		known.putAll(IdSearch.known(IdKind.ANIMATION));
		IdSearch search = IdSearch.named(known, Component.translatable("ucm.editor.id.pick"));
		search.setSelected(value == null ? "vanilla" : value.getAsString(), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			if (!picked.isEmpty() && !known.containsKey(picked) && Parser.id(picked) == null) {
				BlockView.later(view::rebuild);
				return;
			}
			// an empty field goes back to the normal hands, like no key
			changeCharging("first_person", picked.isEmpty() || picked.equals("vanilla") ? null : new JsonPrimitive(picked));
			view.edited(true);
		});
		view.fields.put("charging.first_person", search);
		return search;
	}

	private void changeCharging(String key, @Nullable JsonPrimitive value) {
		JsonElement current = view.file.header().get("charging");
		JsonObject charging = current instanceof JsonObject o ? o.deepCopy() : new JsonObject();
		if (value == null) charging.remove(key);
		else charging.add(key, value);
		view.file.setHeader("charging", charging);
	}

	private static List<String> windows(String attack) {
		ResourceLocation id = Parser.id(attack);
		Attack known = id == null ? null : ClientAttacks.attacks().attacks().get(id);
		List<String> windows = new ArrayList<>();
		if (known != null && known.animation() != null) {
			ClientAnimations.windows(known.animation().animation()).stream().map(AnimationWindow::name).forEach(windows::add);
		}
		return windows;
	}

	private static void fitWindow(JsonArray list, int index, String attack) {
		List<String> windows = windows(attack);
		JsonElement current = list.get(index) instanceof JsonObject o && o.has("window") ? o.get("window") : new JsonPrimitive(COMBO);
		if (windows.isEmpty() || current instanceof JsonPrimitive p && windows.contains(p.getAsString())) return;
		setWindow(list, index, windows.contains(COMBO) ? COMBO : windows.getFirst());
	}

	private void setWindow(int index, String window) {
		change("after", list -> setWindow(list, index, window));
	}

	private static void setWindow(JsonArray list, int index, String window) {
		JsonObject entry = list.get(index) instanceof JsonObject o ? o : new JsonObject();
		if (entry.isEmpty()) entry.add("attack", list.get(index));
		if (window.equals(COMBO)) entry.remove("window");
		else entry.addProperty("window", window);
		list.set(index, entry.size() == 1 ? entry.get("attack") : entry);
	}

	// header() returns the file's own json, edit a copy
	private void change(String key, Consumer<JsonArray> edit) {
		JsonElement current = view.file.header().get(key);
		JsonArray list = new JsonArray();
		if (current instanceof JsonArray old) list.addAll(old.deepCopy());
		else if (current != null) list.add(current.deepCopy());
		JsonArray before = list.deepCopy();
		edit.accept(list);
		if (list.equals(before)) return;
		if (list.isEmpty()) view.file.clear(key);
		else view.file.setHeader(key, list);
	}

	private IdSearch search(Map<String, Component> known, String hint, Function<String, ResourceLocation> parse, Consumer<String> write) {
		IdSearch search = new IdSearch(known, Component.translatable(hint));
		search.setOnValueChanged(picked -> {
			view.flush();
			ResourceLocation id = parse.apply(picked);
			if (id == null || id.getPath().isEmpty()) {
				BlockView.later(view::rebuild);
				return;
			}
			write.accept(picked);
			view.edited(true);
		});
		return search;
	}

	private UIElement raw(String path, JsonElement json) {
		UIElement row = BlockView.row().addChild(view.raw(path, json));
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.header.entities.remove", () -> view.remove(path)));
		return row;
	}

	UIElement number(String key, int min, int max) {
		return number(key, values.get(key), "0", min, max, number -> {
			if (number == null) view.file.clear(key);
			else view.file.setHeader(key, number);
		});
	}

	UIElement number(String path, @Nullable JsonElement value, String placeholder, int min, int max, Consumer<JsonPrimitive> write) {
		if (value != null && !(value instanceof JsonPrimitive p && !p.isBoolean())) return view.raw(path, value);
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.literal(placeholder)));
		Consumer<String> commit = typed -> {
			if (typed.isEmpty()) {
				write.accept(null);
				return;
			}
			JsonPrimitive number = BlockView.number(typed);
			if (Parser.whole(number)) number = new JsonPrimitive(Math.clamp(number.getAsInt(), min, max));
			write.accept(number);
			if (!typed.equals(number.getAsString())) BlockView.later(view::rebuild);
		};
		view.commitOn(field, value == null ? "" : value.getAsString(), typed -> typed.isEmpty() || Parser.whole(BlockView.number(typed)), commit);
		if (value instanceof JsonPrimitive p && p.isString()) view.commitUntouched(field, commit);
		view.fields.put(path, field);
		return field;
	}
}
