package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.particle.ParticleFile;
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
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

class ParticleForm {
	private static final List<String> COLLIDE = List.of("none", "stop", "bounce", "vanish"), FACE = List.of("camera", "motion", "ground");

	private final BlockView view;
	private final Header header;
	private final Map<String, JsonElement> values;
	private final UIElement form = new UIElement().layout(l -> l.gapAll(3).paddingVertical(2));

	ParticleForm(BlockView view) {
		this.view = view;
		header = new Header(view);
		values = view.file.header();
	}

	UIElement form() {
		heading("look");
		row("texture", texture());
		row("size", number("size", "0.2"));
		row("size_end", number("size_end", "same"));
		three("color", List.of("red", "green", "blue"), "1", false);
		three("color_end", List.of("red", "green", "blue"), "1", true);
		row("opacity", number("opacity", "1"));
		row("opacity_end", number("opacity_end", "same"));
		row("frame_time", number("frame_time", "0.1"));
		row("glow", new DataForm(view).flag("glow", false));
		row("face", word("face", FACE));

		heading("movement");
		three("motion", List.of("x", "y", "z"), "0", false);
		row("speed_spread", number("speed_spread", "0"));
		row("gravity", number("gravity", "0"));
		row("drag", number("drag", "0"));
		three("acceleration", List.of("x", "y", "z"), "0", true);
		three("path", List.of("x", "y", "z"), "0", true);
		row("spin", number("spin", "0"));

		heading("life");
		row("lifetime", number("lifetime", "1"));
		row("lifetime_spread", number("lifetime_spread", "0"));

		heading("collision");
		row("collide", word("collide", COLLIDE));
		if (values.containsKey("bounciness") || values.get("collide") instanceof JsonPrimitive p && p.getAsString().equals("bounce")) {
			row("bounciness", number("bounciness", "0.5"));
		}

		heading("more");
		child("trail", "every", "0.1");
		child("on_end", "count", "1");

		heading("values");
		form.addChild(TagForm.note(Component.translatable("ucm.editor.particles.reads")));
		form.addChild(declared(values.get("values")));
		return form;
	}

	private void heading(String key) {
		Label label = BlockView.plain(Component.translatable("ucm.editor.particles." + key));
		label.layout(l -> l.marginTop(6));
		form.addChild(label);
	}

	private void row(String key, UIElement input) {
		form.addChild(Header.row("particles", key, input));
	}

	private UIElement texture() {
		JsonElement value = values.get("texture");
		if (value != null && !(value instanceof JsonPrimitive)) return view.raw("texture", value);
		IdSearch search = IdSearch.of(IdKind.PARTICLE_SPRITE, IdSearch.known(IdKind.PARTICLE_SPRITE), Component.translatable("ucm.editor.id.pick"));
		if (value != null) search.setSelected(value.getAsString(), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			if (picked.isEmpty()) view.file.clear("texture");
			else view.file.setHeader("texture", new JsonPrimitive(picked));
			view.edited(false);
		});
		search.setActive(view.editable());
		view.fields.put("texture", search);
		return search;
	}

	private UIElement number(String key, String empty) {
		JsonElement value = values.get(key);
		if (value != null && !value.isJsonPrimitive()) return view.raw(key, value);
		TextField field = box(key, value, empty);
		view.commitOn(field, text(value), typed -> {
			if (typed.isBlank()) view.file.clear(key);
			else view.file.setHeader(key, BlockView.number(typed.trim()));
		});
		return withBlocks(field, key, Header.label("particles", key), empty);
	}

	private UIElement withBlocks(TextField field, String path, Component title, String empty) {
		field.layout(l -> l.flexGrow(1).flexShrink(1).minWidth(24));
		return Header.together(2, field, blocks(field, path, title, empty));
	}

	private UIElement blocks(TextField field, String path, Component title, String empty) {
		return FormulaWindow.beside(view, field, empty, title, ParticleFile::readable, ParticleFile::refusal).setId(path + ".blocks");
	}

	private TextField box(String path, @Nullable JsonElement value, String empty) {
		TextField field = new TextField();
		Component placeholder = empty.equals("same") ? Component.translatable("ucm.editor.particles.same") : Component.literal(empty);
		field.textFieldStyle(s -> s.placeholder(placeholder));
		view.fields.put(path, field);
		return field;
	}

	private static String text(@Nullable JsonElement value) {
		return value == null ? "" : value.getAsString();
	}

	// x, y and z share one list, it goes away once all three boxes are empty
	private void three(String key, List<String> parts, String fill, boolean optional) {
		JsonElement value = values.get(key);
		if (value != null && !(value instanceof JsonArray list && list.size() == 3 && list.asList().stream().allMatch(JsonElement::isJsonPrimitive))) {
			row(key, view.raw(key, value));
			return;
		}
		// the boxes sit in the label's own row, a wrapping box nested inside gets the wrong height
		UIElement row = new UIElement().layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(4));
		row.addChild(Header.name("particles", key));
		int width = parts.getFirst().equals("x") ? 90 : 50;
		TextField[] boxes = new TextField[3];
		UIElement[] pairs = new UIElement[3];
		for (int i = 0; i < 3; i++) {
			JsonElement part = value == null ? null : value.getAsJsonArray().get(i);
			String empty = key.equals("color_end") ? "same" : optional ? "none" : fill;
			TextField field = boxes[i] = box(key + "[" + i + "]", part, empty.equals("none") ? "0" : empty);
			field.layout(l -> l.width(width).flexShrink(1).minWidth(24));
			view.commitOn(field, text(part), typed -> {
				if (Stream.of(boxes).allMatch(box -> box.getValue().isBlank())) {
					view.file.clear(key);
					return;
				}
				JsonArray written = new JsonArray();
				for (int j = 0; j < 3; j++) {
					String text = boxes[j].getValue().trim();
					written.add(text.isEmpty() ? unset(key, j, fill) : BlockView.number(text));
				}
				view.file.setHeader(key, written);
			});
			Component word = Component.translatable("ucm.editor.particles.part." + parts.get(i));
			Label name = BlockView.plain(word);
			Component title = Component.translatable("ucm.editor.formula.part", Header.label("particles", key), word);
			pairs[i] = Header.together(2, name, field, blocks(field, key + "[" + i + "]", title, empty));
		}
		row.addChild(Header.together(4, pairs));
		form.addChild(row);
	}

	// an empty end color part keeps the start color
	private JsonElement unset(String key, int part, String fill) {
		if (key.equals("color_end") && view.file.header().get("color") instanceof JsonArray color && color.size() == 3) return color.get(part).deepCopy();
		return BlockView.number(fill);
	}

	private UIElement word(String key, List<String> words) {
		JsonElement value = values.get(key);
		String current = value instanceof JsonPrimitive p ? p.getAsString() : words.getFirst();
		if (value != null && !(value instanceof JsonPrimitive && words.contains(current))) return view.raw(key, value);
		Selector<String> selector = header.picker(words, current, "ucm.editor.particles." + key + ".", picked -> {
			if (picked.equals(words.getFirst())) view.file.clear(key);
			else view.file.setHeader(key, new JsonPrimitive(picked));
			BlockView.later(view::rebuild);
		});
		view.fields.put(key, selector);
		return selector;
	}

	// trail and on_end, the number only shows once a particle is picked
	private void child(String key, String amount, String fallback) {
		JsonElement value = values.get(key);
		if (value != null && !(value instanceof JsonObject object && Stream.of("particle", amount).allMatch(name -> !object.has(name) || object.get(name).isJsonPrimitive()))) {
			row(key, view.raw(key, value));
			return;
		}
		JsonObject child = value == null ? new JsonObject() : value.getAsJsonObject();
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(IdKind.CUSTOM_PARTICLE));
		known.remove(view.schema.file().withPath(path -> path.substring(ParticleFile.PARTICLES.length())).toString());
		IdSearch search = IdSearch.of(IdKind.CUSTOM_PARTICLE, known, Component.translatable("ucm.editor.particles.none"));
		if (child.has("particle")) search.setSelected(text(child.get("particle")), false);
		search.setOnValueChanged(picked -> {
			view.flush();
			if (picked.isEmpty()) view.file.clear(key);
			else set(key, "particle", new JsonPrimitive(picked));
			view.edited(true);
		});
		search.setActive(view.editable());
		view.fields.put(key + ".particle", search);
		row(key, search);
		if (value == null) return;

		TextField field = box(key + "." + amount, child.get(amount), fallback);
		view.commitOn(field, text(child.get(amount)),
			typed -> set(key, amount, typed.isBlank() ? null : BlockView.number(typed.trim())));
		row(key + "." + amount, withBlocks(field, key + "." + amount, Header.label("particles", key + "." + amount), fallback));
	}

	// header() returns the file's live json, copy it
	private JsonObject copy(String key) {
		return view.file.header().get(key) instanceof JsonObject object ? object.deepCopy() : new JsonObject();
	}

	private void set(String key, String name, @Nullable JsonElement value) {
		JsonObject object = copy(key);
		if (value == null) object.remove(name);
		else object.add(name, value);
		view.file.setHeader(key, object);
	}

	UIElement declared(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonObject object && object.asMap().values().stream().allMatch(JsonElement::isJsonPrimitive))) {
			return view.raw("values", value);
		}
		UIElement column = new UIElement().layout(l -> l.gapAll(3));
		List<String> names = value == null ? List.of() : new ArrayList<>(value.getAsJsonObject().keySet());
		for (int i = 0; i < names.size(); i++) column.addChild(declaredRow(i, names.get(i)));
		if (view.editable()) column.addChild(view.button(Themes.ADD, "ucm.editor.particles.add_value", this::add).setId("values_add"));
		view.fields.put("values", column);
		return column;
	}

	private UIElement declaredRow(int index, String name) {
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
		TextField field = new TextField();
		field.layout(l -> l.width(90));
		view.commitOn(field, name, typed -> Parser.isName(typed.trim()), typed -> rename(index, field, typed.trim()));
		view.fields.put("values." + name + ".name", field);

		TextField fallback = new TextField();
		fallback.layout(l -> l.width(60));
		view.commitOn(fallback, text(copy("values").get(name)),
			typed -> set("values", nameAt(index), fallback(typed.trim())));
		view.fields.put("values." + name, fallback);

		row.addChildren(field, BlockView.plain(Component.translatable("ucm.editor.types.default")), fallback);
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.particles.remove_value", () -> remove(index)));
		return row;
	}

	private static JsonElement fallback(String typed) {
		if (typed.isEmpty()) return new JsonPrimitive(0);
		return DataForm.parse(null, typed) instanceof JsonPrimitive value ? value : new JsonPrimitive(typed);
	}

	private String nameAt(int index) {
		return List.copyOf(copy("values").keySet()).get(index);
	}

	private void rename(int index, TextField field, String next) {
		String old = nameAt(index);
		if (next.equals(old)) return;
		JsonObject before = copy("values"), after = new JsonObject();
		if (!Parser.isName(next) || before.has(next)) {
			view.say(Component.translatable(before.has(next) ? "ucm.editor.types.taken" : "ucm.editor.types.bad_name", next));
			field.setText(old, true);
			return;
		}
		before.entrySet().forEach(entry -> after.add(entry.getKey().equals(old) ? next : entry.getKey(), entry.getValue()));
		view.file.setHeader("values", after);
		// no rebuild, it would eat the click that blurred the field
		view.renamed("values." + old, "values." + next);
		view.renamed("values." + old + ".name", "values." + next + ".name");
	}

	private void add() {
		JsonObject declared = copy("values");
		String name = "value";
		for (int i = 2; declared.has(name); i++) name = "value_" + i;
		set("values", name, new JsonPrimitive(1));
		view.edited(true);
		String path = "values." + name + ".name";
		BlockView.later(() -> {
			TextField added = (TextField) view.fields.get(path);
			added.focus();
			added.setSelection(0, added.getRawText().length());
		});
	}

	private void remove(int index) {
		JsonObject declared = copy("values");
		declared.remove(nameAt(index));
		if (declared.isEmpty()) view.file.clear("values");
		else view.file.setHeader("values", declared);
		view.edited(true);
	}
}
