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
		form.addChild(Header.row("data", "type", type(type)));
		form.addChild(Header.row("data", "default", fallback(ValueType.parse(type), values.get("default"))));
		form.addChild(Header.row("data", "save", flag("save", true)));
		form.addChild(Header.row("data", "sync", sync(values.get("sync"))));
		form.addChild(Header.row("data", "keep_on_death", flag("keep_on_death", false)));
		return form;
	}

	private UIElement type(String type) {
		List<String> types = new ArrayList<>(DataKey.TYPES);
		if (!types.contains(type)) types.add(type);
		Selector<String> selector = new Selector<String>().setCandidates(types).setSelected(type, false);
		selector.setCandidateUIProvider(id -> new Label().setText(Component.translatableWithFallback("ucm.editor.data.type." + id, id)));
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

	private UIElement fallback(@Nullable ValueType type, @Nullable JsonElement value) {
		if (type == ValueType.BOOLEAN) return header.choice("default", value, "ucm.editor.choice.default.", v -> {
			if (v == null) view.file.clear("default");
			else view.file.setHeader("default", new JsonPrimitive(v));
		});
		boolean plain = type == ValueType.NUMBER || type == ValueType.STRING || type == ValueType.TEXT;
		if (plain && value != null && !value.isJsonPrimitive()) return view.raw("default", value);

		TextField field = new TextField();
		field.textFieldStyle(s -> s.placeholder(Component.literal(empty(type))));
		field.setTextValidator(typed -> typed.isEmpty() || parse(type, typed) != null);
		Consumer<String> commit = typed -> {
			if (field.getRawText().isEmpty()) view.file.clear("default");
			else if (parse(type, field.getRawText()) instanceof JsonElement fits) view.file.setHeader("default", fits);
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
		view.fields.put("default", field);
		return field;
	}

	private static String empty(@Nullable ValueType type) {
		if (type == null) return "";
		if (type.isList()) return "[]";
		if (type == ValueType.NUMBER) return "0";
		if (type == ValueType.VEC3) return "[0, 0, 0]";
		return type == ValueType.NBT ? "{}" : "";
	}

	@Nullable
	private static JsonElement parse(@Nullable ValueType type, String typed) {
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

	private UIElement flag(String key, boolean fallback) {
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
