package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.ai.AiNames;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.neoforge.EditorAskAiNamesPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Switch;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.pathfinder.PathType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

class AiForm {
	private static final List<String> STATUSES = List.of("present", "absent", "registered");

	private final BlockView view;
	private final Header header;
	private final Map<String, JsonElement> values;

	AiForm(BlockView view) {
		this.view = view;
		header = new Header(view);
		values = view.file.header();
	}

	UIElement form() {
		EditorClient.askAiNames(mobs());
		UIElement form = new UIElement().layout(l -> l.gapAll(4).paddingVertical(2));
		form.addChild(Header.row("ai", "entities", header.entities(values.get("entities"))));
		UIElement remove = names("remove", values.get("remove"), "ucm.editor.ai.remove.add", AiNames::goals, list -> setList("remove", list));
		form.addChild(Header.row("ai", "remove", remove));
		form.addChild(Header.row("ai", "set_priority", priorities(values.get("set_priority"))));
		form.addChild(Header.row("ai", "path_malus", maluses(values.get("path_malus"))));
		for (String key : List.of("can_open_doors", "can_pass_doors", "can_float")) {
			Component unset = Component.translatable("ucm.editor.choice.flag.unset");
			form.addChild(Header.row("ai", key, header.choice(key, values.get(key), "ucm.editor.choice.flag.", unset, v -> {
				if (v == null) view.file.clear(key);
				else view.file.setHeader(key, new JsonPrimitive(v));
			})));
		}
		form.addChild(Header.row("ai", "brain", brain(values.get("brain"))));
		return form;
	}

	private List<String> mobs() {
		JsonElement value = values.get("entities");
		Stream<JsonElement> all = value instanceof JsonArray array ? array.asList().stream() : Stream.ofNullable(value);
		// hand typed JSON, the packet caps id length
		return all.filter(JsonPrimitive.class::isInstance).map(JsonElement::getAsString).filter(id -> id.length() <= EditorFiles.MAX_ID)
			.limit(EditorAskAiNamesPayload.MAX_ENTITIES).toList();
	}

	private void setList(String key, List<String> list) {
		if (list.isEmpty()) view.file.clear(key);
		else view.file.setHeader(key, array(list));
	}

	private static JsonArray array(List<String> list) {
		JsonArray array = new JsonArray();
		list.forEach(array::add);
		return array;
	}

	// header() returns the file's own json, edit a copy
	private void change(String key, Consumer<JsonObject> edit) {
		JsonObject object = view.file.header().get(key) instanceof JsonObject o ? o.deepCopy() : new JsonObject();
		edit.accept(object);
		if (object.isEmpty()) view.file.clear(key);
		else view.file.setHeader(key, object);
	}

	private UIElement names(String path, @Nullable JsonElement value, String hint, Function<AiNames, List<String>> known,
			Consumer<List<String>> write) {
		List<String> names = new ArrayList<>();
		if (value instanceof JsonArray array) {
			for (JsonElement item : array) {
				if (!(item instanceof JsonPrimitive p) || !p.isString()) return bad(path, value, () -> write.accept(List.of()));
				names.add(p.getAsString());
			}
		} else if (value != null) return bad(path, value, () -> write.accept(List.of()));

		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		UIElement chips = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).gapAll(2));
		for (int i = 0; i < names.size(); i++) {
			int index = i;
			chips.addChild(Header.chip(view, Component.literal(names.get(i)), () -> {
				List<String> left = new ArrayList<>(names);
				left.remove(index);
				write.accept(left);
				view.edited(true);
			}));
		}
		if (!names.isEmpty()) column.addChild(chips);
		if (!view.editable()) return column;
		column.addChild(adder(suggesting(known, names), path, hint, typed -> {
			List<String> added = new ArrayList<>(names);
			added.add(typed);
			write.accept(added);
		}));
		return column;
	}

	private SuggestField suggesting(Function<AiNames, List<String>> known, Collection<String> taken) {
		return new SuggestField(typed -> SuggestField.matching(known.apply(EditorClient.aiNames.names()).stream()
			.filter(name -> !taken.contains(name))
			.map(name -> new Completion(name, name, Component.literal(name), "", false, null, null))
			.toList(), typed), view::flush);
	}

	private UIElement bad(String path, JsonElement value, Runnable remove) {
		UIElement row = row();
		row.addChild(view.raw(path, value));
		removable(row, path, "ucm.editor.list.remove", remove);
		return row;
	}

	private void removable(UIElement row, String path, String tooltip, Runnable remove) {
		view.removers.put(path, remove);
		if (view.editable()) row.addChild(view.button(Themes.REMOVE, tooltip, () -> view.remove(path)));
	}

	private UIElement adder(TextField field, String path, String hint, Consumer<String> add) {
		field.textFieldStyle(s -> s.placeholder(Component.translatable(hint)));
		view.commitOn(field, "", typed -> {
			if (typed.isBlank()) return;
			add.accept(typed.trim());
			BlockView.later(view::rebuild);
		});
		field.setId(path);
		view.fields.put(path, field);
		return field;
	}

	private UIElement priorities(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonObject)) return view.raw("set_priority", value);
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		if (value != null) value.getAsJsonObject().entrySet().forEach(entry ->
			column.addChild(normally(number("set_priority", entry.getKey(), Component.literal(entry.getKey()), entry.getValue()), entry.getKey())));
		Set<String> taken = value == null ? Set.of() : value.getAsJsonObject().keySet();
		if (view.editable()) {
			SuggestField field = suggesting(AiNames::goals, taken);
			column.addChild(adder(field, "set_priority", "ucm.editor.ai.set_priority.add", name -> change("set_priority", map -> {
				List<Integer> normal = EditorClient.aiNames.names().priorities().get(name);
					if (!map.has(name)) map.addProperty(name, normal == null ? 0 : normal.getFirst());
			})));
		}
		return column;
	}

	// the server's answer can come after the form is built
	private static UIElement normally(UIElement row, String goal) {
		Label label = BlockView.plain(Component.empty());
		label.addEventListener(UIEvents.TICK, e -> {
			List<Integer> normal = EditorClient.aiNames.names().priorities().get(goal);
			Component text = normal == null ? Component.empty() : Component.translatable("ucm.editor.ai.set_priority.normally",
				normal.stream().sorted().map(String::valueOf).collect(Collectors.joining(", ")));
			if (!text.equals(label.getText())) label.setText(text);
		});
		return row.addChild(label);
	}

	private UIElement maluses(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonObject)) return view.raw("path_malus", value);
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		Map<String, Component> types = new LinkedHashMap<>();
		Arrays.stream(PathType.values()).map(t -> t.name().toLowerCase(Locale.ROOT))
			.forEach(name -> types.put(name, Component.translatable("ucm.editor.path_type." + name)));
		if (value != null) value.getAsJsonObject().entrySet().forEach(entry -> {
			Component type = types.remove(entry.getKey());
			column.addChild(number("path_malus", entry.getKey(), type == null ? Component.literal(entry.getKey()) : type, entry.getValue()));
		});
		if (view.editable()) column.addChild(search("path_malus", types, "ucm.editor.ai.path_malus.add", types::containsKey,
			type -> change("path_malus", map -> map.addProperty(type, 0))));
		return column;
	}

	private UIElement number(String key, String name, Component shown, JsonElement value) {
		String path = key + "." + name;
		UIElement row = row();
		Label label = BlockView.plain(shown);
		label.layout(l -> l.minWidth(110));
		row.addChild(label);
		if (value instanceof JsonPrimitive p && !p.isBoolean()) {
			TextField field = new TextField();
			field.layout(l -> l.width(40));
			Consumer<String> commit = typed -> {
				if (typed.isEmpty()) BlockView.later(view::rebuild);
				else change(key, map -> map.add(name, BlockView.number(typed)));
			};
			Predicate<String> fits = typed -> {
				JsonPrimitive number = BlockView.number(typed);
				return typed.isEmpty() || (key.equals("set_priority") ? Parser.whole(number) : number.isNumber());
			};
			view.commitOn(field, p.getAsString(), fits, commit);
			if (p.isString()) view.commitUntouched(field, commit);
			view.fields.put(path, field);
			row.addChild(field);
		} else row.addChild(view.raw(path, value));
		removable(row, path, "ucm.editor.list.remove", () -> change(key, map -> map.remove(name)));
		return row;
	}

	private static UIElement row() {
		return new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER).gapAll(3));
	}

	private IdSearch search(String path, Map<String, Component> known, String hint, Predicate<String> accepts, Consumer<String> add) {
		IdSearch search = new IdSearch(known, Component.translatable(hint));
		search.setOnValueChanged(picked -> {
			view.flush();
			if (!accepts.test(picked)) {
				BlockView.later(view::rebuild);
				return;
			}
			add.accept(picked);
			view.edited(true);
		});
		search.layout(l -> l.width(160));
		view.fields.put(path, search);
		return search;
	}

	private static boolean isId(String id) {
		return id.indexOf(':') > 0 && ResourceLocation.tryParse(id) != null;
	}

	private UIElement brain(@Nullable JsonElement value) {
		if (value != null && !(value instanceof JsonObject)) return view.raw("brain", value);
		JsonObject brain = value == null ? new JsonObject() : value.getAsJsonObject();
		UIElement column = new UIElement().layout(l -> l.gapAll(3));
		column.addChild(BlockView.plain(Component.translatable("ucm.editor.ai.brain.remove")));
		Consumer<List<String>> setRemove = list -> change("brain", map -> {
			if (list.isEmpty()) map.remove("remove");
			else map.add("remove", array(list));
		});
		column.addChild(names("brain.remove", brain.get("remove"), "ucm.editor.ai.brain.remove.add", AiNames::behaviors, setRemove));

		column.addChild(BlockView.plain(Component.translatable("ucm.editor.ai.brain.activities")));
		JsonElement activities = brain.get("activities");
		if (activities != null && !activities.isJsonObject()) {
			return column.addChild(bad("brain.activities", activities, () -> change("brain", map -> map.remove("activities"))));
		}
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(IdKind.ACTIVITY));
		if (activities != null) activities.getAsJsonObject().entrySet().forEach(entry -> {
			known.remove(entry.getKey());
			column.addChild(activity(entry.getKey(), entry.getValue()));
		});
		if (view.editable()) column.addChild(search("brain.activities", known, "ucm.editor.ai.activity.add",
			id -> isId(id) && (activities == null || !activities.getAsJsonObject().has(id)),
			id -> changeActivities(map -> map.add(id, new JsonObject()))));
		return column;
	}

	private void changeActivities(Consumer<JsonObject> edit) {
		change("brain", brain -> {
			JsonObject activities = brain.get("activities") instanceof JsonObject o ? o : new JsonObject();
			edit.accept(activities);
			if (activities.isEmpty()) brain.remove("activities");
			else brain.add("activities", activities);
		});
	}

	private void changeActivity(String id, Consumer<JsonObject> edit) {
		changeActivities(map -> edit.accept(map.getAsJsonObject(id)));
	}

	private UIElement activity(String id, JsonElement value) {
		String path = "brain.activities." + id;
		UIElement frame = new UIElement().layout(l -> l.gapAll(2).paddingAll(3));
		frame.style(s -> s.background(BlockView.sprite(0, 2, 0x5A5A5A)));

		UIElement title = row();
		title.addChild(BlockView.white(IdSearch.known(IdKind.ACTIVITY).getOrDefault(id, Component.literal(id))));
		removable(title, path, "ucm.editor.ai.activity.drop", () -> changeActivities(map -> map.remove(id)));
		frame.addChild(title);
		if (!(value instanceof JsonObject activity)) return frame.addChild(view.raw(path, value));
		view.elements.put(path, frame);

		JsonElement remove = activity.get("remove");
		frame.addChild(removing(id, remove));
		if (remove instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean()) return frame;

		frame.addChild(anchor(id, activity, "before", "after"));
		frame.addChild(anchor(id, activity, "after", "before"));
		frame.addChild(requires(id, activity.get("requires")));
		return frame;
	}

	private UIElement removing(String id, @Nullable JsonElement value) {
		String path = "brain.activities." + id + ".remove";
		UIElement row = row();
		Label label = BlockView.white(Component.translatable("ucm.editor.ai.activity.remove"));
		if (value != null && !(value instanceof JsonPrimitive p && p.isBoolean())) {
			row.addChildren(label, view.raw(path, value));
			removable(row, path, "ucm.editor.list.remove", () -> changeActivity(id, map -> map.remove("remove")));
			return row;
		}
		Switch toggle = new Switch().setOn(value != null && value.getAsBoolean(), false);
		toggle.setOnSwitchChanged(on -> {
			view.flush();
			changeActivity(id, map -> {
				// the loader rejects remove next to before, after or requires
				if (on) List.of("before", "after", "requires").forEach(map::remove);
				if (on) map.addProperty("remove", true);
				else map.remove("remove");
			});
			view.edited(true);
		});
		toggle.setActive(view.editable());
		view.fields.put(path, toggle);
		return row.addChildren(toggle, label);
	}

	private UIElement anchor(String id, JsonObject activity, String side, String other) {
		String path = "brain.activities." + id + "." + side;
		JsonElement value = activity.get(side);
		UIElement row = row();
		Label label = BlockView.white(Component.translatable("ucm.editor.ai.activity." + side));
		label.textStyle(s -> s.adaptiveWidth(false));
		label.layout(l -> l.width(44));
		row.addChild(label);
		if (value != null && !value.isJsonPrimitive()) {
			row.addChild(view.raw(path, value));
			removable(row, path, "ucm.editor.list.remove", () -> changeActivity(id, map -> map.remove(side)));
			return row;
		}

		ResourceLocation self = ResourceLocation.tryParse(id);
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(IdKind.ACTIVITY));
		known.remove(String.valueOf(self));
		Predicate<String> accepts = picked -> picked.isEmpty() || isId(picked) && !ResourceLocation.parse(picked).equals(self);
		IdSearch search = search(path, known, "ucm.editor.id.pick", accepts, picked -> changeActivity(id, map -> {
			if (picked.isEmpty()) {
				map.remove(side);
				return;
			}
			// even "remove": false clashes with before and after
			map.remove("remove");
			map.remove(other);
			map.addProperty(side, picked);
		}));
		if (value != null) search.setSelected(value.getAsString(), false);
		search.setActive(view.editable());
		search.layout(l -> l.width(130));
		return row.addChild(search);
	}

	private UIElement requires(String id, @Nullable JsonElement value) {
		String path = "brain.activities." + id + ".requires";
		UIElement column = new UIElement().layout(l -> l.gapAll(2));
		column.addChild(BlockView.white(Component.translatable("ucm.editor.ai.activity.requires")));
		if (value != null && !value.isJsonObject()) {
			return column.addChild(bad(path, value, () -> changeActivity(id, map -> map.remove("requires"))));
		}
		Map<String, Component> known = new LinkedHashMap<>(IdSearch.known(IdKind.MEMORY));
		if (value != null) value.getAsJsonObject().entrySet().forEach(entry -> {
			known.remove(entry.getKey());
			column.addChild(memory(id, entry.getKey(), entry.getValue()));
		});
		if (view.editable()) column.addChild(search(path, known, "ucm.editor.ai.activity.requires.add",
			memory -> {
				if (!isId(memory)) return false;
				if (IdSearch.known(IdKind.MEMORY).containsKey(memory)) return value == null || !value.getAsJsonObject().has(memory);
				view.say(Component.translatable("ucm.editor.ai.activity.requires.unknown", memory));
				return false;
			},
			memory -> changeRequires(id, map -> map.addProperty(memory, "present"))));
		return column;
	}

	private void changeRequires(String id, Consumer<JsonObject> edit) {
		changeActivity(id, activity -> {
			JsonObject requires = activity.get("requires") instanceof JsonObject o ? o : new JsonObject();
			edit.accept(requires);
			if (requires.isEmpty()) {
				activity.remove("requires");
				return;
			}
			activity.remove("remove");
			activity.add("requires", requires);
		});
	}

	private UIElement memory(String id, String memory, JsonElement value) {
		String path = "brain.activities." + id + ".requires." + memory;
		String current = value instanceof JsonPrimitive p ? p.getAsString() : "";
		UIElement row = row();
		Label label = BlockView.white(IdSearch.known(IdKind.MEMORY).getOrDefault(memory, Component.literal(memory)));
		label.layout(l -> l.minWidth(110));
		row.addChild(label);
		if (STATUSES.contains(current)) {
			Selector<String> status = Header.picker(view, STATUSES, current, "ucm.editor.ai.memory.",
				picked -> changeRequires(id, map -> map.addProperty(memory, picked)));
			status.layout(l -> l.width(72));
			view.fields.put(path, status);
			row.addChild(status);
		} else row.addChild(view.raw(path, value));
		removable(row, path, "ucm.editor.list.remove", () -> changeRequires(id, map -> map.remove(memory)));
		return row;
	}
}
