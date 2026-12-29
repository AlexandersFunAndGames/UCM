package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.store.DataKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

class TypeForm {
	private final BlockView view;
	private final Header header;
	private final DataForm data;

	TypeForm(BlockView view) {
		this.view = view;
		header = new Header(view);
		data = new DataForm(view);
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(2).paddingVertical(2));
		return form.addChild(Header.row("types", "fields", fields(view.file.header().get("fields"))));
	}

	private UIElement fields(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonObject object
			&& object.entrySet().stream().allMatch(e -> e.getValue() instanceof JsonObject field && field.get("type") instanceof JsonPrimitive))) {
			return view.raw("fields", value);
		}
		UIElement column = new UIElement().layout(l -> l.gapAll(4));
		List<String> names = value == null ? List.of() : List.copyOf(value.getAsJsonObject().keySet());
		for (int i = 0; i < names.size(); i++) column.addChild(row(i, names.get(i)));
		if (view.editable()) column.addChild(view.button(Themes.ADD, "ucm.editor.types.add", this::add).setId("fields_add"));
		else if (names.isEmpty()) column.addChild(BlockView.plain(Component.translatable("ucm.editor.types.none")));
		view.fields.put("fields", column);
		return column;
	}

	// header() returns the file's live json, copy it
	private JsonObject copy() {
		return view.file.header().get("fields") instanceof JsonObject object ? object.deepCopy() : new JsonObject();
	}

	private String nameAt(int index) {
		return List.copyOf(copy().keySet()).get(index);
	}

	private JsonObject at(int index) {
		return view.file.header().get("fields").getAsJsonObject().getAsJsonObject(nameAt(index));
	}

	private void write(int index, Consumer<JsonObject> change) {
		JsonObject fields = copy();
		change.accept(fields.getAsJsonObject(nameAt(index)));
		view.file.setHeader("fields", fields);
	}

	private UIElement row(int index, String name) {
		UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3))
			.setId("fields_row");
		TextField field = new TextField();
		field.layout(l -> l.width(70));
		view.commitOn(field, name, typed -> Parser.isName(typed.trim()), typed -> rename(index, field, typed.trim()));
		view.fields.put("fields." + name, field);
		row.addChild(field);

		List<String> types = new ArrayList<>(DataKey.TYPES);
		types.removeIf(type -> type.startsWith("list<") || type.startsWith("map<"));
		types.addAll(header.customTypes());
		// a type can't hold itself
		types.remove(view.schema.file().withPath(path -> path.substring(path.indexOf('/') + 1)).toString());
		view.fields.put("fields." + name + ".type", header.typeControls(row, types, () -> at(index).get("type").getAsString(), picked -> {
			write(index, changed -> {
				changed.addProperty("type", picked);
				ValueType type = view.schema.type(picked);
				if (changed.has("default") && (type == null || !DataKey.accepts(type, changed.get("default")))) changed.remove("default");
			});
			BlockView.later(view::rebuild);
		}));
		// set apart or it reads as "Map of default"
		row.addChild(new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3).marginLeft(6))
			.addChildren(BlockView.plain(Component.translatable("ucm.editor.types.default")), fallback(index, name)));
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.types.remove", () -> remove(index)));
		return row;
	}

	private UIElement fallback(int index, String name) {
		String path = "fields." + name + ".default";
		ValueType type = view.schema.type(at(index).get("type").getAsString());
		JsonElement value = at(index).get("default");
		view.removers.put(path, () -> write(index, changed -> changed.remove("default")));
		if (type == ValueType.BOOLEAN) {
			return header.choice(path, value, "ucm.editor.choice.default.", Component.translatable("ucm.editor.choice.default.unset"),
				picked -> write(index, changed -> {
					if (picked == null) changed.remove("default");
					else changed.addProperty("default", picked);
				})).layout(l -> l.width(80));
		}
		if (value != null && !DataForm.typable(type, value)) return view.raw(path, value);
		TextField[] box = new TextField[1];
		box[0] = data.field(type, value, Component.literal(DataForm.empty(type)), typed -> {
			if (typed != null && type != null && !DataKey.accepts(type, typed)) {
				view.say(Component.translatable("ucm.editor.types.bad_default", box[0].getValue()));
				JsonElement kept = at(index).get("default");
				// notifies so the red goes away too
				box[0].setText(kept == null ? "" : kept.isJsonPrimitive() ? kept.getAsString() : kept.toString(), true);
				return;
			}
			write(index, changed -> {
				if (typed == null) changed.remove("default");
				else changed.add("default", typed);
			});
		});
		box[0].layout(l -> l.width(type == ValueType.NUMBER ? 60 : 100));
		view.fields.put(path, box[0]);
		return box[0];
	}

	private void rename(int index, TextField field, String next) {
		String old = nameAt(index);
		if (next.equals(old)) return;
		JsonObject before = copy(), after = new JsonObject();
		if (!Parser.isName(next) || before.has(next)) {
			view.say(Component.translatable(before.has(next) ? "ucm.editor.types.taken" : "ucm.editor.types.bad_name", next));
			field.setText(old, true);
			return;
		}
		before.entrySet().forEach(entry -> after.add(entry.getKey().equals(old) ? next : entry.getKey(), entry.getValue()));
		view.file.setHeader("fields", after);
		// no rebuild, it would eat the click that blurred the field
		for (String part : List.of("", ".type", ".default")) {
			if (view.fields.containsKey("fields." + old + part)) view.renamed("fields." + old + part, "fields." + next + part);
		}
	}

	private void add() {
		JsonObject fields = copy();
		String name = "value";
		for (int i = 2; fields.has(name); i++) name = "value_" + i;
		JsonObject field = new JsonObject();
		field.addProperty("type", "number");
		fields.add(name, field);
		view.file.setHeader("fields", fields);
		view.edited(true);
		String path = "fields." + name;
		BlockView.later(() -> {
			TextField added = (TextField) view.fields.get(path);
			added.focus();
			added.setSelection(0, added.getRawText().length());
		});
	}

	private void remove(int index) {
		JsonObject fields = copy();
		fields.remove(nameAt(index));
		view.file.setHeader("fields", fields);
		view.edited(true);
	}
}
