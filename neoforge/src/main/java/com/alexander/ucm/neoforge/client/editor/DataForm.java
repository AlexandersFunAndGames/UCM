package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.store.DataKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

class DataForm {
	private static final List<String> SYNC = List.of("none", "self", "all");

	private final BlockView view;
	private final Header header;
	private final Map<String, JsonElement> values;

	DataForm(BlockView view) {
		this.view = view;
		header = new Header(view);
		values = view.file.header();
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(2).paddingVertical(2));
		String type = values.get("type") instanceof JsonPrimitive p ? p.getAsString() : "";
		ValueType parsed = ValueType.parse(type);
		form.addChild(Header.row("data", "type", type(type)));
		Component none = parsed == ValueType.BOOLEAN ? Component.translatable("ucm.editor.choice.default.unset") : Component.literal(empty(parsed));
		form.addChild(Header.row("data", "default", fallback(parsed, values.get("default"), none)));
		form.addChild(Header.row("data", "save", flag("save", true)));
		form.addChild(Header.row("data", "sync", sync(values.get("sync"))));
		form.addChild(Header.row("data", "keep_on_death", flag("keep_on_death", false)));
		return form;
	}

	UIElement type(String type) {
		List<String> types = new ArrayList<>(DataKey.TYPES);
		if (!types.contains(type)) types.add(type);
		Selector<String> selector = new Selector<String>().setCandidates(types).setSelected(type, false);
		selector.setCandidateUIProvider(id -> new Label().setText(id.isEmpty() ? Component.translatable("ucm.editor.not_set") : Component.translatableWithFallback("ucm.editor.data.type." + id, id)));
		selector.setOnValueChanged(picked -> {
			if (picked.equals(type)) return;
			view.flush();
			view.file.setType(picked);
			view.edited(true);
		});
		selector.setActive(view.editable());
		view.fields.put("type", selector);
		return selector;
	}

	UIElement fallback(@Nullable ValueType type, @Nullable JsonElement value, Component empty) {
		if (type == ValueType.BOOLEAN) return header.choice("default", value, "ucm.editor.choice.default.", empty, v -> {
			if (v == null) view.file.clear("default");
			else view.file.setHeader("default", new JsonPrimitive(v));
		});
		if (value != null && !typable(type, value)) return view.raw("default", value);
		TextField field = field(type, value, empty, typed -> {
			if (typed == null) view.file.clear("default");
			else view.file.setHeader("default", typed);
		});
		view.fields.put("default", field);
		return field;
	}

	static boolean typable(@Nullable ValueType type, JsonElement value) {
		return value.isJsonPrimitive() || type != ValueType.NUMBER && type != ValueType.STRING && type != ValueType.TEXT;
	}

	TextField field(@Nullable ValueType type, @Nullable JsonElement value, Component empty, Consumer<JsonElement> write) {
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(empty));
		field.setTextValidator(typed -> typed.isEmpty() || parse(type, typed) != null);
		Consumer<String> commit = typed -> {
			if (field.getRawText().isEmpty()) write.accept(null);
			else if (parse(type, field.getRawText()) instanceof JsonElement fits) write.accept(fits);
			else {
				int caret = field.getCursorPos();
				field.setText(field.getRawText(), false);
				field.setCursor(caret);
				field.insertText("");
			}
		};
		view.commitOn(field, value == null ? "" : value.isJsonPrimitive() ? value.getAsString() : value.toString(), commit);
		if (value != null && (type == null || !DataKey.accepts(type, value))) {
			view.commitUntouched(field, commit);
			field.insertText("");
		}
		return field;
	}

	static String empty(@Nullable ValueType type) {
		if (type == null) return "";
		if (type.isList()) return "[]";
		if (type == ValueType.NUMBER) return "0";
		if (type == ValueType.BOOLEAN) return "false";
		if (type == ValueType.VEC3) return "[0, 0, 0]";
		return type == ValueType.NBT ? "{}" : "";
	}

	@Nullable
	static JsonElement parse(@Nullable ValueType type, String typed) {
		if (type == null) return null;
		JsonElement value;
		if (type == ValueType.STRING || type == ValueType.TEXT) value = new JsonPrimitive(typed);
		else if (type == ValueType.NUMBER) value = BlockView.number(typed);
		else {
			try {
				value = JsonParser.parseString(typed);
			} catch (JsonParseException e) {
				return null;
			}
		}
		return DataKey.accepts(type, value) ? value : null;
	}

	UIElement flag(String key, boolean fallback) {
		JsonElement value = values.get(key);
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) return view.raw(key, value);
		Switch toggle = new Switch().setOn(value == null ? fallback : value.getAsBoolean(), false);
		toggle.setOnSwitchChanged(on -> {
			view.flush();
			if (on == fallback) view.file.clear(key);
			else view.file.setHeader(key, new JsonPrimitive(on));
			view.edited(false);
		});
		toggle.setActive(view.editable());
		view.fields.put(key, toggle);
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).height(14)).addChild(toggle);
	}

	private UIElement sync(@Nullable JsonElement value) {
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "none";
		if (value != null && !SYNC.contains(current)) return view.raw("sync", value);
		Selector<String> selector = header.picker(SYNC, current, "ucm.editor.data.sync.", picked -> {
			if (picked.equals("none")) view.file.clear("sync");
			else view.file.setHeader("sync", new JsonPrimitive(picked));
		});
		view.fields.put("sync", selector);
		return selector;
	}
}
