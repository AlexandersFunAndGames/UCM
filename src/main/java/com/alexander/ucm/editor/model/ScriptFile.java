package com.alexander.ucm.editor.model;

import com.alexander.ucm.data.GoalSource;
import com.alexander.ucm.editor.model.Slot.ListOf;
import com.alexander.ucm.editor.model.Slot.MapOf;
import com.alexander.ucm.editor.model.Slot.Raw;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NodeType.InputKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.alexander.ucm.store.DataKey;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ScriptFile {
	private static final int HISTORY = 100, DEEPEST = 255;
	private static final Set<String> ACTION_ROOTS = Set.of("actions", "body", "start", "tick", "stop", "statements",
		"on_start", "on_tick", "on_end");
	private static final Set<String> PHASE_ROOTS = Set.of("start", "tick", "until");
	private static final Pattern ROOT = Pattern.compile("(phases\\[\\d+]\\.)?[^.\\[]+");
	private static final Pattern INDEX = Pattern.compile("\\[(\\d+)]");

	public enum Kind {
		EVENT("actions"),
		FUNCTION("body", "result", "value"),
		OVERRIDE("replace"),
		GOAL("can_start", "can_continue", "cooldown", "start", "tick", "stop", "phases"),
		ATTACK("can_start", "start"),
		DATA,
		TABLE,
		TYPE,
		QUERY("value"),
		AI,
		PARTICLE,
		EFFECT,
		STATE("on_start", "on_tick", "on_end"),
		WEAPON,
		KEY,
		TAG,
		DAMAGE_TYPE,
		TEXTURE,
		SOUND,
		LANG,
		// rows/ isn't a real pack folder
		ROW("actions", "value"),
		// molang/ isn't one either
		FORMULA("value", "statements"),
		OTHER;

		private final Set<String> roots;

		Kind(String... roots) {
			this.roots = Set.of(roots);
		}

		public static Kind of(ResourceLocation id) {
			return switch (id.getPath().substring(0, Math.max(id.getPath().indexOf('/'), 0))) {
				case "events" -> EVENT;
				case "functions" -> FUNCTION;
				case "overrides" -> OVERRIDE;
				case "goals" -> GOAL;
				case "attacks" -> ATTACK;
				case "data" -> DATA;
				case "tables" -> TABLE;
				case "types" -> TYPE;
				case "queries" -> QUERY;
				case "ai" -> AI;
				case "particles" -> PARTICLE;
				case "effects" -> EFFECT;
				case "states" -> STATE;
				case "weapons" -> WEAPON;
				case "keys" -> KEY;
				case "tags" -> TAG;
				case "damage_type" -> DAMAGE_TYPE;
				case "textures" -> TEXTURE;
				case "sounds" -> SOUND;
				case "lang" -> LANG;
				case "rows" -> ROW;
				case "molang" -> FORMULA;
				default -> OTHER;
			};
		}
	}

	private final Kind kind;
	private final Map<String, Slot> fields = new LinkedHashMap<>();
	private final Deque<JsonElement> undo = new ArrayDeque<>();
	private final Deque<JsonElement> redo = new ArrayDeque<>();
	@Nullable
	private JsonElement notAnObject;
	private boolean typing;

	private ScriptFile(Kind kind) {
		this.kind = kind;
	}

	// decoding recurses, too deep overflows the stack
	public static JsonElement read(String text) {
		int depth = 0;
		boolean quoted = false;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '\\') i++;
			else if (c == '"') quoted = !quoted;
			else if (quoted) continue;
			else if (c == '}' || c == ']') depth--;
			else if ((c == '{' || c == '[') && ++depth > DEEPEST) throw new JsonParseException("Nested too deep");
		}
		return JsonParser.parseString(text);
	}

	public static ScriptFile decode(ResourceLocation id, JsonElement json) {
		ScriptFile file = new ScriptFile(Kind.of(id));
		file.load(json);
		return file;
	}

	public Kind kind() {
		return kind;
	}

	public boolean hasBlocks() {
		return kind != Kind.OTHER && notAnObject == null;
	}

	public Map<String, JsonElement> header() {
		Map<String, JsonElement> header = new LinkedHashMap<>();
		fields.forEach((key, slot) -> {
			if (!kind.roots.contains(key)) header.put(key, slot.encode());
		});
		return header;
	}

	// header() returns the file's live json, copy it
	public JsonObject objectCopy(String key) {
		return header().get(key) instanceof JsonObject object ? object.deepCopy() : new JsonObject();
	}

	public JsonArray listCopy(String key) {
		return header().get(key) instanceof JsonArray list ? list.deepCopy() : new JsonArray();
	}

	public Map<String, Slot> roots() {
		Map<String, Slot> roots = new LinkedHashMap<>();
		fields.forEach((key, slot) -> {
			if (kind.roots.contains(key)) roots.put(key, slot);
		});
		return roots;
	}

	// roots plus the ones a file can't do without, a value taken out still needs its spot
	public Map<String, Slot> spots() {
		Map<String, Slot> spots = roots();
		switch (kind) {
			case EVENT -> spots.putIfAbsent("actions", null);
			case FUNCTION -> {
				if (!spots.containsKey("value")) {
					Slot result = spots.remove("result");
					spots.putIfAbsent("body", null);
					spots.put("result", result);
				}
			}
			case OVERRIDE -> spots.putIfAbsent("replace", null);
			case QUERY -> spots.putIfAbsent("value", null);
		}
		return spots;
	}

	public JsonElement encode() {
		if (notAnObject != null) return notAnObject;
		JsonObject object = new JsonObject();
		fields.forEach((key, slot) -> object.add(key, slot.encode()));
		return object;
	}

	// the loader calls a single block "start.animation", here it is "start[0].animation"
	public String path(String loaded) {
		Matcher root = ROOT.matcher(loaded);
		if (!root.lookingAt() || loaded.startsWith("[", root.end())) return loaded;
		return find(root.group()) instanceof ListOf list && list.one() != null ? root.group() + "[0]" + loaded.substring(root.end()) : loaded;
	}

	public String loaded(String path) {
		Matcher root = ROOT.matcher(path);
		if (!root.lookingAt() || !path.startsWith("[0]", root.end())) return path;
		return find(root.group()) instanceof ListOf list && list.one() != null ? root.group() + path.substring(root.end() + 3) : path;
	}

	@Nullable
	public Slot get(String path) {
		for (String at = path; at != null; at = parent(at)) {
			Slot slot = find(at);
			if (slot != null) return slot;
		}
		return null;
	}

	@Nullable
	public Slot find(String path) {
		Slot slot = null;
		for (String part : path.split("\\.")) {
			int bracket = part.indexOf('[');
			String name = bracket < 0 ? part : part.substring(0, bracket);
			slot = slot == null ? fields.get(name) : child(slot, name);
			Matcher indexes = INDEX.matcher(part);
			while (slot != null && indexes.find()) {
				int i = Integer.parseInt(indexes.group(1));
				slot = slot instanceof ListOf list && i < list.items().size() ? list.items().get(i) : null;
			}
			if (slot == null) return null;
		}
		return slot;
	}

	public void clear(String path) {
		set(path, null);
	}

	public void setHeader(String key, JsonElement value) {
		edit(() -> fields.put(key, new Raw(value)));
	}

	public void clearHeader(String key) {
		edit(() -> fields.remove(key));
	}

	public void renameHeader(String from, String to) {
		edit(() -> {
			Map<String, Slot> before = new LinkedHashMap<>(fields);
			fields.clear();
			before.forEach((key, slot) -> fields.put(key.equals(from) ? to : key, slot));
		});
	}

	public void setTrigger(String picked) {
		ResourceLocation id = Parser.id(picked);
		Trigger trigger = id == null ? null : Triggers.REGISTRY.get(id);
		ResourceLocation old = header().get("trigger") instanceof JsonPrimitive p ? Parser.id(p.getAsString()) : null;
		Trigger before = old == null ? null : Triggers.REGISTRY.get(old);
		edit(() -> {
			fields.put("trigger", new Raw(new JsonPrimitive(picked)));
			if (trigger == null) return;
			if (trigger.key() == null || before != null && before.key() != trigger.key()) fields.remove("key");
			if (trigger.self() == ValueType.WORLD) fields.remove("entities");
		});
	}

	public void setType(String type, @Nullable ValueType parsed) {
		edit(() -> {
			fields.put("type", new Raw(new JsonPrimitive(type)));
			fields.remove("default");
			Slot slot = fields.get("entries");
			if (parsed == null || slot == null || !(slot.encode() instanceof JsonObject old)) return;
			JsonObject entries = new JsonObject();
			old.entrySet().forEach(entry -> entries.add(entry.getKey(), convert(entry.getValue(), parsed)));
			fields.put("entries", new Raw(entries));
		});
	}

	private static JsonElement convert(JsonElement value, ValueType type) {
		if (DataKey.accepts(type, value)) return value;
		String text = value.isJsonPrimitive() ? value.getAsString() : value.toString();
		if (type == ValueType.STRING || type == ValueType.TEXT) return new JsonPrimitive(text);
		try {
			JsonElement parsed = JsonParser.parseString(text);
			return DataKey.accepts(type, parsed) ? parsed : startValue(type);
		} catch (JsonParseException e) {
			return startValue(type);
		}
	}

	public static JsonElement startValue(ValueType type) {
		return type == ValueType.STRING || type == ValueType.TEXT || type == ValueType.ENTITY_ID ? new JsonPrimitive("") : JsonParser.parseString(emptyText(type));
	}

	// how a value with nothing in it is typed
	public static String emptyText(@Nullable ValueType type) {
		if (type == null) return "";
		if (type.isList()) return "[]";
		if (type.isMap() || type.isObject()) return "{}";
		if (type == ValueType.NUMBER) return "0";
		if (type == ValueType.BOOLEAN) return "false";
		if (type == ValueType.VEC3) return "[0, 0, 0]";
		return type == ValueType.NBT ? "{}" : "";
	}

	public static boolean takenByGoal(String name) {
		return GoalSource.GOAL_CONTEXT.contains(name);
	}

	public void insert(String listPath, int index, Slot slot) {
		ListOf list = list(listPath);
		edit(() -> list.items().add(index, slot));
	}

	public boolean paste(String picked, Block block) {
		if (!takes(picked, block)) return false;
		Slot at = find(picked);
		boolean kept = at instanceof ListOf || at instanceof Block && picked.endsWith("]");
		freeIds(block, kept ? null : at);
		if (at == null) set(picked, new ListOf(new ArrayList<>(List.of(block))));
		else if (at instanceof ListOf) insert(picked, 0, block);
		else if (picked.endsWith("]") && at instanceof Block) {
			int open = picked.lastIndexOf('[');
			insert(picked.substring(0, open), Integer.parseInt(picked.substring(open + 1, picked.length() - 1)) + 1, block);
		} else set(picked, block);
		return true;
	}

	// a copy keeps its ids, the loader refuses the same one twice
	public Block freeIds(Block copy, @Nullable Slot replaced) {
		Set<String> used = new HashSet<>();
		fields.values().forEach(slot -> each(slot, replaced, block -> {
			if (block.id() != null) used.add(block.id());
		}));
		each(copy, null, block -> {
			String id = block.id();
			if (id == null) return;
			String free = id;
			for (int i = 2; !used.add(free); i++) free = id + "_" + i;
			block.setId(free);
		});
		return copy;
	}

	private static void each(Slot slot, @Nullable Slot skip, Consumer<Block> action) {
		if (slot == skip) return;
		Collection<Slot> inside = switch (slot) {
			case Block block -> {
				action.accept(block);
				yield block.inputs().values();
			}
			case ListOf list -> list.items();
			case MapOf map -> map.entries().values();
			default -> List.of();
		};
		inside.forEach(child -> each(child, skip, action));
	}

	// paths split on . and [ so some argument names can't have one
	@Nullable
	public static String argPath(String args, String key) {
		boolean split = key.isEmpty() || key.contains(".") || key.contains("[") || key.contains("]");
		return split ? null : args + "." + key;
	}

	public boolean takes(String spot, Slot slot) {
		if (slot instanceof Block block && Nodes.formulas().containsKey(block.typeId()) != (kind == Kind.FORMULA)) return false;
		while (spot.endsWith("]")) spot = spot.substring(0, spot.lastIndexOf('['));
		if (spot.equals("replace") && !(find(spot) instanceof ListOf list && !list.items().isEmpty())) return true;

		int dot = spot.lastIndexOf('.');
		String name = spot.substring(dot + 1);
		boolean actions = false;
		if (ROOT.matcher(spot).matches()) {
			if (spot.equals("phases") || !(dot < 0 ? kind.roots : PHASE_ROOTS).contains(name)) return false;
			actions = listsActions(name);
		} else {
			Slot parent = find(spot.substring(0, dot));
			if (parent instanceof Block outer) {
				NodeType.Input input = outer.nodeType().input(name);
				if (input == null || input.kind() != InputKind.VALUE && input.kind() != InputKind.ACTIONS) return false;
				actions = input.kind() == InputKind.ACTIONS;
			} else if (!(parent instanceof MapOf)) return false;
		}
		if (actions) return slot instanceof Block block && block.nodeType().acts();
		return !(slot instanceof Block block && block.nodeType().isAction());
	}

	public boolean listsActions(String root) {
		if (ACTION_ROOTS.contains(root)) return true;
		return kind == Kind.OVERRIDE && fields.get(root) instanceof ListOf list && !list.items().isEmpty()
			&& list.items().getFirst() instanceof Block block && block.nodeType().acts();
	}

	// one undo step
	public void swapRoot(String from, String to, @Nullable Slot slot) {
		edit(() -> {
			fields.remove(from);
			if (slot != null) fields.put(to, slot);
		});
	}

	// to is the index after the item is taken out
	public void move(String listPath, int from, int to) {
		ListOf list = list(listPath);
		edit(() -> list.items().add(to, list.items().remove(from)));
	}

	// the loader won't allow phases next to start/tick, the first phase takes them
	public void addPhase(String name) {
		MapOf phase = new MapOf(new LinkedHashMap<>(Map.of("name", new Raw(new JsonPrimitive(name)))));
		edit(() -> {
			if (fields.get("phases") instanceof ListOf phases) {
				// only the last phase may run open ended
				if (!phases.items().isEmpty() && phases.items().getLast() instanceof MapOf last && !last.entries().containsKey("duration") && !last.entries().containsKey("until"))
					last.entries().put("duration", new Raw(new JsonPrimitive(1)));
				phases.items().add(phase);
				return;
			}
			for (String key : List.of("start", "tick")) {
				Slot moved = fields.remove(key);
				if (moved != null) phase.entries().put(key, moved);
			}
			fields.put("phases", new ListOf(new ArrayList<>(List.of(phase))));
		});
	}

	// changes to a block's id or meta go through here to get into undo
	public void edit(Runnable change) {
		JsonElement before = encode().deepCopy();
		change.run();
		if (encode().toString().equals(before.toString())) return;
		typing = false;
		record(before);
	}

	public void retype(JsonElement json) {
		JsonElement before = encode().deepCopy();
		load(json);
		if (encode().toString().equals(before.toString())) return;
		if (!typing) record(before);
		typing = true;
		if (encode().toString().equals(undo.peek().toString())) {
			undo.pop();
			typing = false;
		}
	}

	public void endTyping() {
		typing = false;
	}

	private void record(JsonElement before) {
		undo.push(before);
		if (undo.size() > HISTORY) undo.removeLast();
		redo.clear();
	}

	public boolean holds(JsonElement json) {
		return encode().equals(json);
	}

	public boolean canUndo() {
		return !undo.isEmpty();
	}

	public boolean canRedo() {
		return !redo.isEmpty();
	}

	public void undo() {
		typing = false;
		redo.push(encode().deepCopy());
		load(undo.pop());
	}

	public void redo() {
		typing = false;
		undo.push(encode().deepCopy());
		load(redo.pop());
	}

	private void load(JsonElement json) {
		fields.clear();
		notAnObject = null;
		if (!(json instanceof JsonObject object)) {
			notAnObject = json;
			return;
		}
		object.entrySet().forEach(entry -> {
			String key = entry.getKey();
			fields.put(key, kind.roots.contains(key) ? root(key, entry.getValue()) : new Raw(entry.getValue()));
		});
	}

	private Slot root(String key, JsonElement json) {
		if (kind != Kind.GOAL || !key.equals("phases") || !(json instanceof JsonArray array)) return blocks(key, json);
		List<Slot> phases = new ArrayList<>(array.size());
		array.forEach(phase -> phases.add(phase instanceof JsonObject object ? phase(object) : new Raw(phase)));
		return new ListOf(phases);
	}

	private static Slot phase(JsonObject object) {
		Map<String, Slot> entries = new LinkedHashMap<>();
		object.entrySet().forEach(entry -> {
			String key = entry.getKey();
			entries.put(key, PHASE_ROOTS.contains(key) ? blocks(key, entry.getValue()) : new Raw(entry.getValue()));
		});
		return new MapOf(entries);
	}

	private static Slot blocks(String key, JsonElement json) {
		Slot slot = Slot.decode(json, InputKind.VALUE);
		return slot instanceof ListOf || !ACTION_ROOTS.contains(key) ? slot : new ListOf(new ArrayList<>(List.of(slot)), json);
	}

	@Nullable
	private static String parent(String path) {
		int cut = path.endsWith("]") ? path.lastIndexOf('[') : path.lastIndexOf('.');
		return cut < 0 ? null : path.substring(0, cut);
	}

	@Nullable
	private static Slot child(Slot parent, String name) {
		if (parent instanceof Block block) return block.inputs().get(name);
		return parent instanceof MapOf map ? map.entries().get(name) : null;
	}

	private ListOf list(String path) {
		if (find(path) instanceof ListOf list) return list;
		throw new IllegalArgumentException("No list at " + path);
	}

	public void set(String path, @Nullable Slot slot) {
		int dot = path.lastIndexOf('.');
		int open = path.lastIndexOf('[');
		if (open > dot && path.endsWith("]")) {
			ListOf list = list(path.substring(0, open));
			int i = Integer.parseInt(path.substring(open + 1, path.length() - 1));
			edit(() -> {
				if (slot == null) list.items().remove(i);
				else list.items().set(i, slot);
			});
			return;
		}

		String name = path.substring(dot + 1);
		Map<String, Slot> in = entries(path);
		edit(() -> {
			if (slot == null) in.remove(name);
			else in.put(name, slot);
		});
	}

	public Map<String, Slot> entries(String path) {
		int dot = path.lastIndexOf('.');
		Slot parent = dot < 0 ? null : find(path.substring(0, dot));
		Map<String, Slot> in = switch (parent) {
			case null -> dot < 0 ? fields : null;
			case Block block -> block.inputs();
			case MapOf map -> map.entries();
			default -> null;
		};
		if (in == null) throw new IllegalArgumentException("No slot parent at " + path);
		return in;
	}
}
