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
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.alexander.ucm.move.Fields.*;

public final class WeaponParser {
	private static final Set<String> WEAPON_KEYS = Set.of("items", "offhand", "two_handed", "parent", "priority", "reach", "drag", "gun");
	private static final Set<String> LOOK_KEYS = Set.of("animation", "body", "speed");
	private static final Set<String> DRAG_KEYS = Set.of("when", "effect", "touch", "every", "side");
	private static final Set<String> ITEM_KEYS = Set.of("item", "components");

	@Nullable
	public static Weapon parse(ResourceLocation file, JsonElement json, Map<ResourceLocation, JsonElement> files,
		DynamicOps<JsonElement> ops, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		if (object.has("parent")) object = inherit(file, object, files, ops, parser);
		return object == null ? null : build(file, object, ops, parser);
	}

	@Nullable
	private static JsonObject inherit(ResourceLocation file, JsonObject object, Map<ResourceLocation, JsonElement> files,
		DynamicOps<JsonElement> ops, Parser parser) {
		ResourceLocation id = id(object.get("parent"), "parent", parser);
		if (id == null) return null;
		ResourceLocation parent = id.withPrefix(Moves.WEAPONS);
		Set<ResourceLocation> seen = new HashSet<>(Set.of(file));
		for (ResourceLocation at = parent; at != null; at = parentFile(files.get(at))) {
			if (!seen.add(at)) return parser.fail("parent", at.equals(file) ? "loops back to this weapon" : id + " failed to load");
		}
		if (!files.containsKey(parent)) return parser.fail("parent", "unknown weapon '" + id + "'");

		// parent errors get reported on its own file
		Parser theirs = new Parser(parent, new ArrayList<>());
		JsonObject base = files.get(parent) instanceof JsonObject found ? found : null;
		if (base != null && base.has("parent")) base = inherit(parent, base, files, ops, theirs);
		Weapon built = base == null ? null : build(parent, base, ops, theirs);
		if (built == null) return parser.fail("parent", id + " failed to load");

		JsonObject merged = base.deepCopy();
		// items are only inherited by a child with its own offhand
		if (!object.has("offhand")) merged.remove("items");
		merged.addProperty("priority", Math.min(built.priority(), Integer.MAX_VALUE - 1) + 1);
		object.entrySet().forEach(entry -> merged.add(entry.getKey(), entry.getValue()));
		return merged;
	}

	@Nullable
	private static ResourceLocation parentFile(@Nullable JsonElement json) {
		if (!(json instanceof JsonObject object && object.get("parent") instanceof JsonPrimitive p && p.isString())) return null;
		ResourceLocation id = Parser.id(p.getAsString());
		return id == null ? null : id.withPrefix(Moves.WEAPONS);
	}

	@Nullable
	private static Weapon build(ResourceLocation file, JsonObject object, DynamicOps<JsonElement> ops, Parser parser) {
		unknownKeys(object, WEAPON_KEYS, "", parser);

		Weapon.Items items = items(object, "items", ops, parser);
		Weapon.Items offhand = object.has("offhand") ? items(object, "offhand", ops, parser) : null;
		boolean twoHanded = flag(object, "two_handed", false, "", parser);
		if (twoHanded && object.has("offhand")) parser.fail("two_handed", "use two_handed or offhand, not both");

		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
		else if (object.has("priority")) parser.fail("priority", "expected a whole number");

		float reach = number(object, "reach", 0, MoveParser.MAX_RANGE, "", parser);
		Weapon.Drag drag = object.has("drag") ? drag(object.get("drag"), parser) : null;
		GunLooks gun = object.has("gun") ? gun(object.get("gun"), parser) : null;
		return parser.failed() ? null : new Weapon(file.withPath(file.getPath().substring(Moves.WEAPONS.length())),
			items, offhand, twoHanded, priority, reach, drag, gun);
	}

	@Nullable
	private static Weapon.Drag drag(JsonElement json, Parser parser) {
		if (!(json instanceof JsonObject drag)) return parser.fail("drag", "expected an object");
		unknownKeys(drag, DRAG_KEYS, "drag.", parser);
		Weapon.Drag.When when = Weapon.Drag.When.MOVING;
		if (drag.has("when")) {
			when = drag.get("when") instanceof JsonPrimitive p ? enumOf(Weapon.Drag.When.class, p.getAsString()) : null;
			if (when == null) parser.fail("drag.when", "expected always, moving or sprinting");
		}
		ResourceLocation effect = drag.has("effect") ? id(drag.get("effect"), "drag.effect", parser) : null;
		ResourceLocation touch = drag.has("touch") ? id(drag.get("touch"), "drag.touch", parser) : null;
		return new Weapon.Drag(when, effect, touch, number(drag, "every", 0.1F, 0.05F, 10, "drag.", parser), number(drag, "side", 0.4F, 2, "drag.", parser));
	}

	@Nullable
	private static GunLooks gun(JsonElement json, Parser parser) {
		if (!(json instanceof JsonObject gun)) return parser.fail("gun", "expected an object");
		Map<GunLooks.Moment, GunLooks.Look> looks = new EnumMap<>(GunLooks.Moment.class);
		gun.entrySet().forEach(entry -> {
			String path = "gun." + entry.getKey();
			GunLooks.Moment moment = enumOf(GunLooks.Moment.class, entry.getKey());
			if (moment == null) parser.fail(path, "unknown moment, use one of " + Arrays.stream(GunLooks.Moment.values()).map(GunLooks.Moment::key).collect(Collectors.joining(", ")));
			else looks.put(moment, look(moment, entry.getValue(), path, parser));
		});
		return new GunLooks(looks);
	}

	@Nullable
	private static GunLooks.Look look(GunLooks.Moment moment, JsonElement json, String path, Parser parser) {
		if (!(json instanceof JsonObject look)) return new GunLooks.Look(id(json, path, parser), null, 0);
		unknownKeys(look, LOOK_KEYS, path + ".", parser);
		if (!look.has("animation") && !look.has("body")) return parser.fail(path, "needs an \"animation\" or a \"body\"");
		if (look.has("body") && !moment.body) return parser.fail(path + ".body", "only draw, fire and reload moments have a body animation");
		if (look.has("speed") && moment.reload()) return parser.fail(path + ".speed", "a reload always takes as long as the gun needs");
		return new GunLooks.Look(look.has("animation") ? id(look.get("animation"), path + ".animation", parser) : null,
			look.has("body") ? id(look.get("body"), path + ".body", parser) : null, number(look, "speed", 0, 0.01F, 100, path + ".", parser));
	}

	public static Weapon.Items items(JsonObject object, String key, DynamicOps<JsonElement> ops, Parser parser) {
		if (!(object.get(key) instanceof JsonArray list) || list.isEmpty()) {
			return parser.fail(key, object.has(key) ? "expected a list of item ids or tags" : "missing \"" + key + "\"");
		}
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
		if (id == null || id.getPath().isEmpty()) {
			return parser.fail(path, "expected an item id or tag, like \"minecraft:iron_sword\" or \"#minecraft:swords\"");
		}
		if (tag) return new Weapon.Items(Set.of(), List.of(TagKey.create(Registries.ITEM, id)), List.of(), List.of());
		if (!BuiltInRegistries.ITEM.containsKey(id)) return new Weapon.Items(Set.of(), List.of(), List.of(), List.of(id));
		return new Weapon.Items(Set.of(BuiltInRegistries.ITEM.get(id)), List.of(), List.of(), List.of());
	}

	@Nullable
	private static Weapon.Items special(JsonObject object, String path, DynamicOps<JsonElement> ops, Parser parser) {
		unknownKeys(object, ITEM_KEYS, path + ".", parser);
		Weapon.Items of = item(object.get("item"), path + ".item", parser);
		// components of a missing mod don't parse
		if (of == null || !of.missing().isEmpty()) return of;
		if (!(object.get("components") instanceof JsonObject wanted) || wanted.isEmpty()) {
			return parser.fail(path + ".components", "expected components, like {\"minecraft:custom_model_data\": 7}");
		}
		DataResult<DataComponentPatch> components = DataComponentPatch.CODEC.parse(ops, wanted);
		if (components.isError()) return parser.fail(path + ".components", components.error().get().message());
		return new Weapon.Items(Set.of(), List.of(), List.of(new Weapon.Special(of, components.getOrThrow())), List.of());
	}

	private WeaponParser() {
	}
}
