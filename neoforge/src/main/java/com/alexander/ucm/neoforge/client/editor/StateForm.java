package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.IdKind;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

class StateForm {
	private static final int MOST_EFFECTS = 8, MOST_MODIFIERS = 16;

	private final BlockView view;
	private final Map<String, JsonElement> values;

	StateForm(BlockView view) {
		this.view = view;
		values = view.file.header();
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(4).paddingVertical(2));
		form.addChild(Header.row("states", "length", length()));
		form.addChild(Header.row("states", "keep_on_death", keep()));
		form.addChild(Header.row("states", "prevents_attack", prevents("attack")));
		form.addChild(Header.row("states", "prevents_use_item", prevents("use_item")));
		form.addChild(Header.row("states", "effects", list("effects", MOST_EFFECTS, this::effect, this::addEffect)));
		form.addChild(Header.row("states", "modifiers", list("modifiers", MOST_MODIFIERS, this::modifier, this::addModifier)));
		return form;
	}

	private UIElement length() {
		JsonElement value = values.get("length");
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw("length", value);
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.translatable("ucm.editor.states.length.empty")));
		Predicate<String> fits = typed -> typed.isBlank() || number(typed) >= 0.05 && number(typed) <= Scripts.MAX_SECONDS;
		Consumer<String> commit = typed -> {
			if (!fits.test(typed)) return;
			if (typed.isBlank()) view.file.clear("length");
			else view.file.setHeader("length", BlockView.number(typed.trim()));
		};
		view.commitOn(field, value == null ? "" : value.getAsString(), fits, commit);
		if (value != null && value.getAsJsonPrimitive().isString()) view.commitUntouched(field, commit);
		view.fields.put("length", field);
		return field;
	}

	// NaN for text, it fails every check
	private static double number(String typed) {
		JsonPrimitive number = BlockView.number(typed.trim());
		return number.isNumber() ? number.getAsDouble() : Double.NaN;
	}

	private UIElement keep() {
		JsonElement value = values.get("keep_on_death");
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) return view.raw("keep_on_death", value);
		return toggle("keep_on_death", value != null && value.getAsBoolean(), on -> {
			if (on) view.file.setHeader("keep_on_death", new JsonPrimitive(true));
			else view.file.clear("keep_on_death");
		});
	}

	private UIElement prevents(String what) {
		JsonElement value = values.get("prevents");
		if (value != null && !(value instanceof JsonArray)) return view.raw("prevents", value);
		JsonPrimitive word = new JsonPrimitive(what);
		return toggle("prevents", value != null && value.getAsJsonArray().contains(word), on -> change("prevents", list -> {
			if (on) list.add(word);
			else while (list.remove(word));
		}));
	}

	private UIElement toggle(String key, boolean now, BooleanConsumer change) {
		Switch toggle = new Switch().setOn(now, false);
		toggle.setOnSwitchChanged(on -> {
			view.flush();
			change.accept(on);
			view.edited(false);
		});
		toggle.setActive(view.editable());
		view.fields.put(key, toggle);
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).height(14)).addChild(toggle);
	}

	private interface Entry {
		void fill(UIElement row, String path, int i, JsonElement entry);
	}

	private UIElement list(String key, int most, Entry entry, Runnable add) {
		JsonElement value = values.get(key);
		if (value != null && !(value instanceof JsonArray)) return view.raw(key, value);
		JsonArray list = value == null ? new JsonArray() : value.getAsJsonArray();
		UIElement column = new UIElement().layout(l -> l.gapAll(3));
		for (int i = 0; i < list.size(); i++) {
			int index = i;
			String path = key + "[" + i + "]";
			UIElement row = EffectForm.line();
			entry.fill(row, path, i, list.get(i));
			if (view.editable()) {
				if (i > 0) row.addChild(view.button(Themes.UP, "ucm.editor.states.up", () -> move(key, index, index - 1)).setId(path + ".up"));
				if (i < list.size() - 1) row.addChild(view.button(Themes.DOWN, "ucm.editor.states.down", () -> move(key, index, index + 1)).setId(path + ".down"));
				row.addChild(view.button(Themes.REMOVE, "ucm.editor.states.remove", () -> change(key, edited -> edited.remove(index))).setId(path + ".remove"));
			}
			column.addChild(row);
		}
		if (view.editable() && list.size() < most) {
			Button button = new Button().setText("ucm.editor.states.add_" + key).addPreIcon(Themes.ADD);
			button.setOnClick(e -> {
				view.flush();
				BlockView.later(add);
			});
			button.setId("add_" + key);
			column.addChild(button);
		}
		view.fields.put(key, column);
		return column;
	}

	private void effect(UIElement row, String path, int i, JsonElement entry) {
		if (!(entry instanceof JsonPrimitive)) {
			row.addChild(raw(path, entry));
			return;
		}
		row.addChild(picker(path, IdKind.CUSTOM_EFFECT, entry, picked -> change("effects", list -> list.set(i, picked))));
	}

	private void modifier(UIElement row, String path, int i, JsonElement entry) {
		if (!(entry instanceof JsonObject modifier)) {
			row.addChild(raw(path, entry));
			return;
		}
		row.addChild(picker(path + ".attribute", IdKind.ATTRIBUTE, modifier.get("attribute"), picked -> set(i, "attribute", picked)));

		JsonElement amount = modifier.get("amount");
		if (amount != null && !amount.isJsonPrimitive()) row.addChild(raw(path + ".amount", amount));
		else {
			TextField field = new TextField();
			field.layout(l -> l.width(48));
			Predicate<String> fits = typed -> Double.isFinite(number(typed));
			Consumer<String> commit = typed -> {
				if (fits.test(typed)) set(i, "amount", BlockView.number(typed.trim()));
				else if (typed.isBlank()) BlockView.later(view::rebuild);
			};
			view.commitOn(field, amount == null ? "" : amount.getAsString(), fits, commit);
			if (amount != null && amount.getAsJsonPrimitive().isString()) view.commitUntouched(field, commit);
			view.fields.put(path + ".amount", field);
			row.addChild(field);
		}

		JsonElement operation = modifier.get("operation");
		Map<String, Component> operations = IdSearch.known(IdKind.OPERATION);
		String current = operation instanceof JsonPrimitive p ? p.getAsString() : "";
		if (!operations.containsKey(current)) row.addChild(raw(path + ".operation", operation == null ? new JsonPrimitive("") : operation));
		else {
			Selector<String> selector = Header.picker(view, List.copyOf(operations.keySet()), current, "ucm.editor.operation.",
				picked -> set(i, "operation", new JsonPrimitive(picked)));
			selector.setCandidateUIProvider(id -> new Label().setText(operations.get(id)));
			selector.layout(l -> l.width(130));
			view.fields.put(path + ".operation", selector);
			row.addChild(selector);
		}
	}

	private IdSearch picker(String path, IdKind kind, @Nullable JsonElement value, Consumer<JsonPrimitive> write) {
		IdSearch search = IdSearch.of(kind, IdSearch.known(kind), Component.translatable("ucm.editor.id.pick"));
		if (value instanceof JsonPrimitive p) search.setSelected(p.getAsString(), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			// an entry needs one, the old one comes back
			if (picked.isEmpty()) {
				BlockView.later(view::rebuild);
				return;
			}
			write.accept(new JsonPrimitive(picked));
			view.edited(false);
		});
		search.setActive(view.editable());
		search.layout(l -> l.flexGrow(1).flexShrink(1).minWidth(100));
		view.fields.put(path, search);
		return search;
	}

	// not view.raw, deleting a picked one inside a list crashes
	private UIElement raw(String path, JsonElement value) {
		Label label = BlockView.rawBox(value);
		view.fields.put(path, label);
		return label;
	}

	private void addEffect() {
		IdSearch.known(IdKind.CUSTOM_EFFECT).keySet().stream().findFirst()
			.ifPresentOrElse(first -> change("effects", list -> list.add(first)), () -> view.host.status().setText(Component.translatable("ucm.editor.states.no_effects")));
	}

	private void addModifier() {
		JsonObject modifier = new JsonObject();
		modifier.addProperty("attribute", "minecraft:generic.attack_damage");
		modifier.addProperty("amount", 1);
		modifier.addProperty("operation", "add_value");
		change("modifiers", list -> list.add(modifier));
	}

	private void set(int i, String key, JsonElement value) {
		JsonArray list = view.file.header().get("modifiers").getAsJsonArray().deepCopy();
		JsonObject modifier = list.get(i).getAsJsonObject();
		modifier.add(key, value);
		view.file.setHeader("modifiers", list);
	}

	private void move(String key, int from, int to) {
		change(key, list -> {
			JsonElement moved = list.get(from);
			list.set(from, list.get(to));
			list.set(to, moved);
		});
		// same size, change() won't rebuild
		view.edited(true);
	}

	// header() returns the file's own json, edit a copy
	private void change(String key, Consumer<JsonArray> edit) {
		JsonArray list = view.file.header().get(key) instanceof JsonArray old ? old.deepCopy() : new JsonArray();
		int before = list.size();
		edit.accept(list);
		if (list.isEmpty()) view.file.clear(key);
		else view.file.setHeader(key, list);
		if (list.size() != before) view.edited(true);
	}
}
