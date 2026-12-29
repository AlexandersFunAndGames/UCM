package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.script.IdKind;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class TagForm {
	private final BlockView view;
	private final DataForm data;
	private final ResourceLocation file;
	private final IdKind kind;
	private final String tag;

	TagForm(BlockView view) {
		this.view = view;
		data = new DataForm(view);
		file = view.schema.file();
		String path = file.getPath();
		kind = path.startsWith(TagFiles.ITEMS) ? IdKind.ITEM : path.startsWith(TagFiles.DAMAGE_TYPES) ? IdKind.DAMAGE_TYPE : IdKind.ENTITIES;
		String folder = switch (kind) {
			case ITEM -> TagFiles.ITEMS;
			case DAMAGE_TYPE -> TagFiles.DAMAGE_TYPES;
			default -> TagFiles.ENTITIES;
		};
		tag = "#" + file.withPath(path.substring(folder.length()));
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(2).paddingVertical(2));
		if (kind == IdKind.DAMAGE_TYPE) form.addChild(note(Component.translatable("ucm.editor.tags.damage")));
		if (view.editable()) {
			form.addChild(note(Component.translatable("ucm.editor.tags.reload")));
			if (exists()) form.addChild(note(Component.translatable("ucm.editor.tags.adds", tag)));
		}
		form.addChild(Header.row("tags", "replace", data.flag("replace", false)));
		form.addChild(Header.row("tags", "values", entries(view.file.header().get("values"))));
		return form;
	}

	static Label note(Component text) {
		Label note = BlockView.plain(text);
		note.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.WRAP));
		return note;
	}

	private boolean exists() {
		EditorFiles.File listed = TableForm.listed(file.toString());
		if (listed == null) return (kind == IdKind.DAMAGE_TYPE ? ClientIds.damageTags() : ClientIds.ids(kind)).contains(tag);
		return listed.packs().keySet().stream().anyMatch(pack -> !pack.equals(EditorClient.pack));
	}

	private UIElement entries(@Nullable JsonElement value) {
		if (value != null && !value.isJsonArray()) return view.raw("values", value);
		JsonArray entries = entries();
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		List<String> ids = new ArrayList<>();
		// copying the whole registry per row hitches on long tags
		Map<String, Component> known = known();
		for (int i = 0; i < entries.size(); i++) {
			column.addChild(row(i, entries.get(i), known));
			ids.add(id(entries.get(i)));
		}
		if (!view.editable()) {
			if (entries.isEmpty()) column.addChild(BlockView.plain(Component.translatable("ucm.editor.tags.values.none")));
			return column;
		}
		Map<String, Component> addable = new LinkedHashMap<>(known);
		ids.forEach(addable::remove);
		String add = switch (kind) {
			case ITEM -> "item";
			case DAMAGE_TYPE -> "damage_type";
			default -> "entity";
		};
		IdSearch search = new IdSearch(addable, Component.translatable("ucm.editor.tags.values.add." + add));
		search.setOnValueChanged(picked -> {
			view.flush();
			if (!isNew(picked)) {
				BlockView.later(view::rebuild);
				return;
			}
			JsonArray added = entries();
			added.add(kind == IdKind.DAMAGE_TYPE ? optionalEntry(picked) : new JsonPrimitive(picked));
			write(added);
			view.edited(true);
		});
		view.fields.put("values", search);
		return column.addChild(search);
	}

	// a self containing tag makes the game drop the whole tag
	private Map<String, Component> known() {
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(kind));
		if (kind == IdKind.DAMAGE_TYPE) ClientIds.damageTags().forEach(id -> known.put(id, Component.literal(id)));
		known.remove(tag);
		return known;
	}

	// header() returns the file's live json, copy it
	private JsonArray entries() {
		return view.file.header().get("values") instanceof JsonArray array ? array.deepCopy() : new JsonArray();
	}

	private void write(JsonArray entries) {
		view.file.setHeader("values", entries);
	}

	@Nullable
	private static String id(JsonElement entry) {
		JsonElement id = entry instanceof JsonObject object ? object.get("id") : entry;
		return id instanceof JsonPrimitive p && p.isString() ? p.getAsString() : null;
	}

	private boolean isNew(String picked) {
		return TableForm.isId(picked) && !picked.equals(tag) && entries().asList().stream().noneMatch(entry -> picked.equals(id(entry)));
	}

	private UIElement row(int index, JsonElement entry, Map<String, Component> known) {
		String path = "values[" + index + "]", id = id(entry);
		JsonElement required = entry instanceof JsonObject object ? object.get("required") : null;
		view.removers.put(path, () -> take(index));
		UIElement row = BlockView.row();
		if (id == null || required != null && !(required instanceof JsonPrimitive p && p.isBoolean())) row.addChild(view.raw(path, entry));
		else {
			IdSearch search = search(index, id, known);
			view.fields.put(path, search);
			row.addChild(search);
			// damage type entries are always optional
			if (kind != IdKind.DAMAGE_TYPE) row.addChild(optional(index, id, required != null && !required.getAsBoolean()));
		}
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, "ucm.editor.tags.values.remove", () -> {
			take(index);
			view.edited(true);
		}));
		return row;
	}

	private void take(int index) {
		JsonArray entries = entries();
		entries.remove(index);
		write(entries);
	}

	private void put(int index, JsonElement entry) {
		JsonArray entries = entries();
		entries.set(index, entry);
		write(entries);
	}

	private IdSearch search(int index, String id, Map<String, Component> known) {
		IdSearch search = new IdSearch(known, Component.translatable("ucm.editor.id.pick"));
		search.setSelected(id, false);
		search.setActive(view.editable());
		search.layout(l -> l.flex(1).minWidth(100).maxWidth(200));
		search.setOnValueChanged(picked -> {
			view.flush();
			if (isNew(picked)) {
				JsonElement entry = entries().get(index);
				if (entry instanceof JsonObject object) object.addProperty("id", picked);
				else entry = kind == IdKind.DAMAGE_TYPE ? optionalEntry(picked) : new JsonPrimitive(picked);
				put(index, entry);
				view.edited(true);
			} else BlockView.later(view::rebuild);
		});
		return search;
	}

	private static JsonObject optionalEntry(String id) {
		JsonObject entry = new JsonObject();
		entry.addProperty("id", id);
		entry.addProperty("required", false);
		return entry;
	}

	private UIElement optional(int index, String id, boolean on) {
		Label label = BlockView.plain(Component.translatable("ucm.editor.tags.optional"));
		Switch toggle = new Switch().setOn(on, false);
		toggle.setOnSwitchChanged(picked -> {
			view.flush();
			put(index, picked ? optionalEntry(id) : new JsonPrimitive(id));
			view.edited(false);
		});
		toggle.setActive(view.editable());
		UIElement field = BlockView.row().addChildren(toggle, label);
		field.style(s -> s.tooltips(Component.translatable("ucm.editor.tags.optional.tooltip")));
		return field;
	}
}
