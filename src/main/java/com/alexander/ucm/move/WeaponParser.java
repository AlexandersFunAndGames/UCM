package com.alexander.ucm.move;

import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static com.alexander.ucm.move.Fields.*;

public final class WeaponParser {
	private static final Set<String> WEAPON_KEYS = Set.of("items", "offhand", "two_handed", "parent", "priority", "attacks", "sprint", "jump", "air", "sneak", "combo_reset", "keys", "reach", "branches");
	private static final Set<String> ITEM_KEYS = Set.of("item", "components");
	private static final Set<String> OPTIONAL_LISTS = Set.of("sprint", "jump", "air", "sneak", "branches");
	private static final Set<String> MOVE_KEYS = Set.of("sprint", "jump", "air", "sneak", "keys", "combo_reset", "branches");
	private static final Set<String> KEY_NAMES = Set.of("1", "2", "3", "4");

	@Nullable
	public static Weapon parse(ResourceLocation file, JsonElement json, Map<ResourceLocation, Move> moves, Map<ResourceLocation, JsonElement> files, DynamicOps<JsonElement> ops, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		if (object.has("parent")) object = inherit(file, object, moves, files, ops, parser);
		return object == null ? null : build(file, object, moves, files.keySet(), ops, parser);
	}

	@Nullable
	private static JsonObject inherit(ResourceLocation file, JsonObject object, Map<ResourceLocation, Move> moves, Map<ResourceLocation, JsonElement> files, DynamicOps<JsonElement> ops, Parser parser) {
		ResourceLocation id = id(object.get("parent"), "parent", parser);
		if (id == null) return null;
		ResourceLocation parent = id.withPrefix(Moves.WEAPONS);
		Set<ResourceLocation> seen = new HashSet<>(Set.of(file));
		for (ResourceLocation at = parent; at != null; at = parentFile(files.get(at))) {
			if (!seen.add(at)) return parser.fail("parent", at.equals(file) ? "loops back to this weapon" : id + " failed to load");
		}
		if (!files.containsKey(parent)) return parser.fail("parent", "unknown weapon '" + id + "'");

		Parser theirs = new Parser(parent, new ArrayList<>());
		JsonObject base = files.get(parent) instanceof JsonObject found ? found : null;
		if (base != null && base.has("parent")) base = inherit(parent, base, moves, files, ops, theirs);
		Weapon built = base == null ? null : build(parent, base, moves, files.keySet(), ops, theirs);
		if (built == null) return parser.fail("parent", id + " failed to load");

		JsonObject merged = base.deepCopy();
		if (!object.has("offhand")) merged.remove("items");
		merged.addProperty("priority", Math.min(built.priority(), Integer.MAX_VALUE - 1) + 1);
		object.entrySet().forEach(entry -> {
			String key = entry.getKey();
			JsonElement value = entry.getValue();
			if (OPTIONAL_LISTS.contains(key) && value instanceof JsonArray list && list.isEmpty()) {
				merged.remove(key);
			} else if (key.equals("keys") && value instanceof JsonObject own && own.size() > 0 && merged.get(key) instanceof JsonObject keys) {
				own.entrySet().forEach(each -> keys.add(each.getKey(), each.getValue()));
			} else {
				merged.add(key, value);
			}
		});
		return merged;
	}

	@Nullable
	public static ResourceLocation parentFile(@Nullable JsonElement json) {
		if (!(json instanceof JsonObject object && object.get("parent") instanceof JsonPrimitive p && p.isString())) return null;
		ResourceLocation id = Parser.id(p.getAsString());
		return id == null ? null : id.withPrefix(Moves.WEAPONS);
	}

	@Nullable
	public static String breaks(ResourceLocation weapon, Map<ResourceLocation, Move> moves, Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, JsonElement> changed, DynamicOps<JsonElement> ops) {
		for (ResourceLocation file : new TreeSet<>(files.keySet())) {
			if (!isUnder(file, weapon, changed) || parse(file, files.get(file), moves, files, ops, new ArrayList<>()) == null) continue;
			List<LoadError> errors = new ArrayList<>();
			if (parse(file, changed.get(file), moves, changed, ops, errors) == null) return file.withPath(file.getPath().substring(Moves.WEAPONS.length())) + " wouldn't load: " + errors.getFirst().message();
		}
		return null;
	}

	private static boolean isUnder(ResourceLocation file, ResourceLocation weapon, Map<ResourceLocation, JsonElement> files) {
		Set<ResourceLocation> seen = new HashSet<>();
		for (ResourceLocation at = parentFile(files.get(file)); at != null && seen.add(at); at = parentFile(files.get(at))) {
			if (at.equals(weapon)) return true;
		}
		return false;
	}

	@Nullable
	private static Weapon build(ResourceLocation file, JsonObject object, Map<ResourceLocation, Move> moves, Set<ResourceLocation> files, DynamicOps<JsonElement> ops, Parser parser) {
		unknownKeys(object, WEAPON_KEYS, "", parser);

		Weapon.Items items = items(object, "items", ops, parser);
		Weapon.Items offhand = object.has("offhand") ? items(object, "offhand", ops, parser) : null;
		boolean twoHanded = flag(object, "two_handed", false, "", parser);
		if (twoHanded && object.has("offhand")) parser.fail("two_handed", "use two_handed or offhand, not both");

		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
		else if (object.has("priority")) parser.fail("priority", "expected a whole number");

		if (!object.has("attacks") && MOVE_KEYS.stream().anyMatch(object::has)) parser.fail("attacks", "missing \"attacks\"");
		List<Move> attacks = combo(object, "attacks", moves, files, parser);
		List<Move> sprint = combo(object, "sprint", moves, files, parser);
		List<Move> jump = combo(object, "jump", moves, files, parser);
		List<Move> air = combo(object, "air", moves, files, parser);
		List<Move> sneak = combo(object, "sneak", moves, files, parser);
		Map<Integer, Move> keys = keys(object, moves, files, parser);
		int comboReset = whole(object, "combo_reset", 10, Moves.MAX_TICKS, "", parser);
		float reach = number(object, "reach", 0, MoveParser.MAX_RANGE, "", parser);
		List<Move.Branch> branches = MoveParser.branches(object, "", true, parser);
		if (!parser.failed()) MoveParser.targets(branches, "", moves, files, parser);
		return parser.failed() ? null : new Weapon(file.withPath(file.getPath().substring(Moves.WEAPONS.length())), items, offhand, twoHanded, priority, attacks, sprint, jump, air, sneak, keys,
			comboReset, reach, branches);
	}

	public static Weapon.Items items(JsonObject object, String key, DynamicOps<JsonElement> ops, Parser parser) {
		if (!(object.get(key) instanceof JsonArray list) || list.isEmpty()) return parser.fail(key, object.has(key) ? "expected a list of item ids or tags" : "missing \"" + key + "\"");
		Set<Item> items = new LinkedHashSet<>();
		List<TagKey<Item>> tags = new ArrayList<>();
		List<Weapon.Special> special = new ArrayList<>();
		List<ResourceLocation> missing = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			String path = key + "[" + i + "]";
			Weapon.Items item = list.get(i) instanceof JsonObject exact ? special(exact, path, ops, parser) : item(list.get(i), path, parser);
			if (item == null) continue;
			items.addAll(item.ids());
			tags.addAll(item.tags());
			special.addAll(item.special());
			missing.addAll(item.missing());
		}
		return new Weapon.Items(Collections.unmodifiableSet(items), List.copyOf(tags), List.copyOf(special), List.copyOf(missing));
	}

	@Nullable
	private static Weapon.Items item(@Nullable JsonElement json, String path, Parser parser) {
		String name = json instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		boolean tag = name.startsWith("#");
		ResourceLocation id = ResourceLocation.tryParse(tag ? name.substring(1) : name);
		if (id == null || id.getPath().isEmpty()) return parser.fail(path, "expected an item id or tag, like \"minecraft:iron_sword\" or \"#minecraft:swords\"");
		if (tag) return new Weapon.Items(Set.of(), List.of(TagKey.create(Registries.ITEM, id)), List.of(), List.of());
		if (!BuiltInRegistries.ITEM.containsKey(id)) return new Weapon.Items(Set.of(), List.of(), List.of(), List.of(id));
		return new Weapon.Items(Set.of(BuiltInRegistries.ITEM.get(id)), List.of(), List.of(), List.of());
	}

	@Nullable
	private static Weapon.Items special(JsonObject object, String path, DynamicOps<JsonElement> ops, Parser parser) {
		unknownKeys(object, ITEM_KEYS, path + ".", parser);
		Weapon.Items of = item(object.get("item"), path + ".item", parser);
		if (of == null || !of.missing().isEmpty()) return of;
		if (!(object.get("components") instanceof JsonObject wanted) || wanted.isEmpty()) return parser.fail(path + ".components", "expected components, like {\"minecraft:custom_model_data\": 7}");
		DataResult<DataComponentPatch> components = DataComponentPatch.CODEC.parse(ops, wanted);
		if (components.isError()) return parser.fail(path + ".components", components.error().get().message());
		return new Weapon.Items(Set.of(), List.of(), List.of(new Weapon.Special(of, components.getOrThrow())), List.of());
	}

	private static List<Move> combo(JsonObject object, String key, Map<ResourceLocation, Move> moves, Set<ResourceLocation> files, Parser parser) {
		if (!object.has(key)) return List.of();
		if (!(object.get(key) instanceof JsonArray list) || list.isEmpty()) return parser.fail(key, "expected a list of move ids, like [\"mypack:slash_1\", \"mypack:slash_2\"]");
		List<Move> combo = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			Move move = ref(list.get(i), key + "[" + i + "]", moves, files, parser);
			if (move != null) combo.add(move);
		}
		return List.copyOf(combo);
	}

	private static Map<Integer, Move> keys(JsonObject object, Map<ResourceLocation, Move> moves, Set<ResourceLocation> files, Parser parser) {
		if (!object.has("keys")) return Map.of();
		if (!(object.get("keys") instanceof JsonObject list) || list.size() == 0) return parser.fail("keys", "expected moves by key, like {\"1\": \"mypack:dash\"}");
		Map<Integer, Move> keys = new HashMap<>();
		for (Map.Entry<String, JsonElement> entry : list.entrySet()) {
			String path = "keys." + entry.getKey();
			if (!KEY_NAMES.contains(entry.getKey())) {
				parser.fail(path, "unknown key '" + entry.getKey() + "', use 1 to 4");
				continue;
			}
			Move move = ref(entry.getValue(), path, moves, files, parser);
			if (move != null) keys.put(Integer.parseInt(entry.getKey()), move);
		}
		return Map.copyOf(keys);
	}

	@Nullable
	private static Move ref(JsonElement json, String path, Map<ResourceLocation, Move> moves, Set<ResourceLocation> files, Parser parser) {
		ResourceLocation id = id(json, path, parser);
		if (id == null) return null;
		Move move = moves.get(id);
		if (move != null) return move;
		return parser.fail(path, files.contains(id.withPrefix(Moves.MOVES)) ? "uses move " + id + ", which failed to load" : "unknown move '" + id + "'");
	}

	private WeaponParser() {
	}
}
