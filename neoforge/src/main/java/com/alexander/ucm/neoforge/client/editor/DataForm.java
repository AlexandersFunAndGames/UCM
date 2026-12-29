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
import java.util.function.Predicate;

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
		ValueType parsed = view.schema.type(type);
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
		for (String custom : header.customTypes()) types.addAll(List.of(custom, "list<" + custom + ">", "map<" + custom + ">"));
		ValueType known = view.schema.type(type);
		String current = known == null ? type : known.toString();
		if (!types.contains(current)) types.add(current);
		Selector<String> selector = new Dropdown<String>().setCandidates(types).setSelected(current, false);
		selector.setCandidateUIProvider(id -> new Label().setText(typeLabel(id)));
		selector.setOnValueChanged(picked -> {
			if (picked.equals(current)) return;
			view.flush();
			view.file.setType(picked);
			view.edited(true);
		});
		selector.setActive(view.editable());
		view.fields.put("type", selector);
		return selector;
	}

	private Component typeLabel(String id) {
		if (id.isEmpty()) return Component.translatable("ucm.editor.not_set");
		ValueType type = view.schema.type(id);
		if (type != null && type.isObject()) return BlockView.typeName(type);
		if (type != null && (type.isList() || type.isMap()) && type.element().isObject()) {
			return Component.translatable("ucm.editor.data.type." + (type.isList() ? "list" : "map"), BlockView.typeName(type.element()));
		}
		return Component.translatableWithFallback("ucm.editor.data.type." + id, id);
	}

	UIElement fallback(@Nullable ValueType type, @Nullable JsonElement value, Component placeholder) {
		if (type == ValueType.BOOLEAN) return header.choice("default", value, "ucm.editor.choice.default.", placeholder, v -> {
			if (v == null) view.file.clear("default");
			else view.file.setHeader("default", new JsonPrimitive(v));
		});
		if (value != null && !typable(type, value)) return view.raw("default", value);
		TextField field = field(type, value, placeholder, typed -> {
			if (typed == null) view.file.clear("default");
			else view.file.setHeader("default", typed);
		});
		view.fields.put("default", field);
		return field;
	}

	// a text component stays raw, a box would save a plain string
	static boolean typable(@Nullable ValueType type, JsonElement value) {
		return value.isJsonPrimitive() || type != ValueType.NUMBER && type != ValueType.STRING && type != ValueType.TEXT;
	}

	TextField field(@Nullable ValueType type, @Nullable JsonElement value, Component placeholder, Consumer<JsonElement> write) {
		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(placeholder));
		Consumer<String> commit = typed -> write.accept(typed.isEmpty() ? null : parse(type, typed));
		Predicate<String> fits = typed -> typed.isEmpty() || type == null || DataKey.accepts(type, parse(type, typed));
		view.commitOn(field, value == null ? "" : value.isJsonPrimitive() ? value.getAsString() : value.toString(), fits, commit);
		if (value != null && type != null && !DataKey.accepts(type, value)) view.commitUntouched(field, commit);
		return field;
	}

	static String empty(@Nullable ValueType type) {
		if (type == null) return "";
		if (type.isList()) return "[]";
		if (type.isMap() || type.isObject()) return "{}";
		if (type == ValueType.NUMBER) return "0";
		if (type == ValueType.BOOLEAN) return "false";
		if (type == ValueType.VEC3) return "[0, 0, 0]";
		return type == ValueType.NBT ? "{}" : "";
	}

	static JsonElement parse(@Nullable ValueType type, String typed) {
		if (type == ValueType.STRING || type == ValueType.TEXT) return new JsonPrimitive(typed);
		if (type == ValueType.NUMBER) return BlockView.number(typed);
		try {
			return JsonParser.parseString(typed);
		} catch (JsonParseException e) {
			return new JsonPrimitive(typed);
		}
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
