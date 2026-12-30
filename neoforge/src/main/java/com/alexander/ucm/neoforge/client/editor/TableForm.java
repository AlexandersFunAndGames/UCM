package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.store.DataKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class TableForm {
	private static final List<String> KEYS = List.of("entity", "item", "text");

	private final BlockView view;
	private final DataForm data;
	private final Map<String, JsonElement> values;
	private final Map<String, String> merged;
	private final boolean shared;
	private final JsonObject others;
	private final String keys;
	@Nullable
	private final ValueType type;

	TableForm(BlockView view) {
		this.view = view;
		data = new DataForm(view);
		values = view.file.header();
		String id = view.schema.file().toString();
		EditorFiles.File listed = listed(id);
		merged = listed == null ? Map.of() : listed.params();
		shared = listed != null && listed.packs().keySet().stream().anyMatch(pack -> !pack.equals(EditorClient.pack));
		others = EditorClient.source != null && EditorClient.source.id().equals(id)
			? JsonParser.parseString(EditorClient.source.others()).getAsJsonObject()
			: new JsonObject();
		keys = used("keys");
		type = view.schema.type(used("type"));
	}

	@Nullable
	static EditorFiles.File listed(String id) {
		return EditorClient.files.stream().filter(file -> file.id().equals(id)).findFirst().orElse(null);
	}

	// a copy under a new id cannot inherit keys and type
	static String whole(String id, String text) {
		if (!(ScriptFile.read(text) instanceof JsonObject adding)) return text;
		JsonObject whole = new JsonObject();
		Map<String, String> params = listed(id).params();
		for (String key : List.of("keys", "type")) {
			if (!adding.has(key) && params.containsKey(key)) whole.addProperty(key, params.get(key));
		}
		if (whole.isEmpty()) return text;
		adding.entrySet().forEach(entry -> whole.add(entry.getKey(), entry.getValue()));
		return EditorFiles.pretty(whole);
	}

	private String own(String key) {
		return values.get(key) instanceof JsonPrimitive p ? p.getAsString() : "";
	}

	private String used(String key) {
		return values.containsKey(key) ? own(key) : merged.getOrDefault(key, "");
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(2).paddingVertical(2));
		if (!view.editable()) {
			form.addChild(BlockView.row().addChild(new Button().setText("ucm.editor.tables.add").setOnClick(e -> view.host.addEntries())
				.style(s -> s.tooltips(Component.translatable("ucm.editor.tables.add.tooltip")))));
		}
		form.addChild(Header.row("tables", "keys", keys()));
		UIElement picker = data.type(given("type") ? used("type") : own("type"));
		if (given("type")) {
			picker.setActive(false);
			// grays out the dropdown too
			view.fields.get("type").setActive(false);
		}
		form.addChild(Header.row("tables", "type", picker));
		Component unset = others.has("default")
			? Component.translatable("ucm.editor.tables.default.others", shown(others.get("default")))
			: Component.translatable("ucm.editor.choice.default.unset");
		form.addChild(Header.row("tables", "default", data.fallback(type, values.get("default"), unset)));
		if (values.containsKey("replace")) form.addChild(Header.row("tables", "replace", data.flag("replace", false)));
		if (others.get("entries") instanceof JsonObject entries && !entries.isEmpty()) form.addChild(Header.row("tables", "others", others(entries)));
		else if (others.get("entries") instanceof JsonPrimitive count) {
			form.addChild(Header.row("tables", "others", BlockView.plain(Component.translatable("ucm.editor.tables.others.many", count.getAsInt()))));
		}
		form.addChild(Header.row("tables", "entries", entries(values.get("entries"))));
		return form;
	}

	private boolean given(String key) {
		return shared && !values.containsKey(key) && merged.containsKey(key);
	}

	private static UIElement others(JsonObject entries) {
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		entries.entrySet().forEach(entry -> {
			Label key = new Label();
			key.setText(Component.literal(entry.getKey()));
			key.textStyle(s -> s.textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false).layout(l -> l.flex(1).minWidth(100).maxWidth(150));
			column.addChild(BlockView.row().addChildren(key, BlockView.plain(shown(entry.getValue()))));
		});
		return column;
	}

	private static Component shown(JsonElement value) {
		if (!(value instanceof JsonPrimitive p)) return Component.literal(value.toString());
		return p.isBoolean() ? Component.translatable("ucm.editor.choice.default." + (p.getAsBoolean() ? "on" : "off")) : Component.literal(p.getAsString());
	}

	private UIElement keys() {
		List<String> options = new ArrayList<>(KEYS);
		String current = values.containsKey("keys") ? own("keys") : given("keys") ? keys : "unset";
		if (!options.contains(current)) options.addFirst(current);
		UIElement picker = Header.picker(view, options, current, "ucm.editor.tables.keys.", picked -> {
			if (picked.equals(current)) return;
			view.file.setHeader("keys", new JsonPrimitive(picked));
			BlockView.later(view::rebuild);
		});
		if (given("keys")) picker.setActive(false);
		view.fields.put("keys", picker);
		return picker;
	}

	private UIElement entries(@Nullable JsonElement value) {
		if (value != null && !value.isJsonObject()) return view.raw("entries", value);
		JsonObject entries = value == null ? new JsonObject() : value.getAsJsonObject();
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		int index = 0;
		for (Map.Entry<String, JsonElement> entry : entries.entrySet()) column.addChild(row(index++, entry.getKey(), entry.getValue()));

		if (!view.editable()) {
			if (entries.isEmpty()) column.addChild(BlockView.plain(Component.translatable("ucm.editor.tables.entries.none")));
			return column;
		}
		if (type == null || !KEYS.contains(keys)) return column.addChild(BlockView.plain(Component.translatable("ucm.editor.tables.entries.pick")));
		if (keys.equals("text")) {
			Button add = view.button(Themes.ADD, "ucm.editor.tables.entries.add.text", () -> {
				String name = "text";
				for (int i = 2; entries().has(name); i++) name = "text_" + i;
				add(name);
			});
			view.fields.put("entries", add);
			return column.addChild(add);
		}
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(idKind()));
		entries.keySet().forEach(known::remove);
		IdSearch search = new IdSearch(known, Component.translatable("ucm.editor.tables.entries.add." + keys));
		search.setOnValueChanged(picked -> {
			view.flush();
			if (isId(picked) && !entries().has(picked)) add(picked);
			else BlockView.later(view::rebuild);
		});
		view.fields.put("entries", search);
		return column.addChild(search);
	}

	private IdKind idKind() {
		return keys.equals("item") ? IdKind.ITEM : IdKind.ENTITIES;
	}

	static boolean isId(String picked) {
		ResourceLocation id = ResourceLocation.tryParse(picked.startsWith("#") ? picked.substring(1) : picked);
		return id != null && picked.contains(":") && !id.getPath().isEmpty();
	}

	private void add(String key) {
		JsonObject entries = entries();
		entries.add(key, ScriptFile.startValue(type));
		view.file.setHeader("entries", entries);
		view.edited(true);
		BlockView.later(() -> {
			if (!(view.fields.get((keys.equals("text") ? "key " : "entries.") + key) instanceof TextField field)) return;
			field.focus();
			field.setSelection(0, field.getRawText().length());
		});
	}

	// header() returns the file's live json, copy it
	private JsonObject entries() {
		return view.file.header().get("entries") instanceof JsonObject object ? object.deepCopy() : new JsonObject();
	}

	private UIElement row(int index, String key, JsonElement value) {
		Label mark = BlockView.plain(Component.translatable("ucm.editor.tables.entries.unknown"));
		mark.style(s -> s.tooltips(Component.translatable("ucm.editor.tables.entries.unknown.tooltip")));
		mark.setId("unknown " + key);
		mark.setDisplay((keys.equals("entity") || keys.equals("item")) && unknown(key));
		UIElement row = BlockView.row().addChildren(key(index, key, mark), value(index, "entries." + key, value));
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.tables.entries.remove", () -> remove(index)));
		return row.addChild(mark);
	}

	private String keyAt(int index) {
		return List.copyOf(entries().keySet()).get(index);
	}

	private UIElement key(int index, String key, Label mark) {
		if (!keys.equals("entity") && !keys.equals("item")) {
			TextField field = new TextField();
			field.layout(l -> l.flex(1).minWidth(100).maxWidth(150));
			view.commitOn(field, key, typed -> {
				if (!rename(index, typed)) field.setText(keyAt(index), false);
			});
			view.fields.put("key " + key, field);
			return field;
		}
		IdSearch search = new IdSearch(IdSearch.known(idKind()), Component.translatable("ucm.editor.id.pick"));
		search.setSelected(key, false);
		search.setActive(view.editable());
		search.layout(l -> l.flex(1).minWidth(100).maxWidth(150));
		search.setOnValueChanged(picked -> {
			view.flush();
			if (isId(picked) && rename(index, picked)) {
				mark.setDisplay(unknown(picked));
				view.edited(false);
			} else BlockView.later(view::rebuild);
		});
		return search;
	}

	// ids can be written without the minecraft part
	private boolean unknown(String key) {
		String hash = key.startsWith("#") ? "#" : "";
		ResourceLocation id = ResourceLocation.tryParse(key.substring(hash.length()));
		return id == null || !IdSearch.known(idKind()).containsKey(hash + id);
	}

	private boolean rename(int index, String to) {
		String from = keyAt(index);
		if (to.equals(from)) return true;
		JsonObject before = entries(), after = new JsonObject();
		if (to.isEmpty()) return false;
		if (before.has(to)) {
			view.say(Component.translatable("ucm.editor.tables.entries.taken", to));
			return false;
		}
		before.entrySet().forEach(entry -> after.add(entry.getKey().equals(from) ? to : entry.getKey(), entry.getValue()));
		view.file.setHeader("entries", after);
		view.renamed("entries." + from, "entries." + to);
		return true;
	}

	private UIElement value(int index, String path, JsonElement value) {
		boolean fits = type == ValueType.BOOLEAN
			? value instanceof JsonPrimitive p && p.isBoolean()
			: type != null && DataForm.typable(type, value);
		if (!fits) {
			view.removers.put(path, () -> take(index));
			UIElement raw = view.raw(path, value);
			view.fields.put(path, raw);
			return raw;
		}
		if (type == ValueType.BOOLEAN) {
			Switch toggle = new Switch().setOn(value.getAsBoolean(), false);
			toggle.setOnSwitchChanged(on -> {
				view.flush();
				write(index, new JsonPrimitive(on));
				view.edited(false);
			});
			toggle.setActive(view.editable());
			view.fields.put(path, toggle);
			return toggle;
		}
		TextField field = data.field(type, value, Component.literal(ScriptFile.emptyText(type)), typed -> {
			if (typed == null) write(index, ScriptFile.startValue(type));
			else if (DataKey.accepts(type, typed)) write(index, typed);
		});
		field.layout(l -> l.width(type == ValueType.NUMBER ? 60 : 120));
		view.fields.put(path, field);
		return field;
	}

	private void write(int index, JsonElement value) {
		JsonObject entries = entries();
		entries.add(keyAt(index), value);
		view.file.setHeader("entries", entries);
	}

	private void take(int index) {
		JsonObject entries = entries();
		entries.remove(keyAt(index));
		view.file.setHeader("entries", entries);
	}

	private void remove(int index) {
		take(index);
		view.edited(true);
	}
}
