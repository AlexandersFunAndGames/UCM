package com.alexander.ucm.data;

import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

record EventSource(Trigger trigger, int priority, @Nullable EntityFilter filter, @Nullable ResourceLocation key, Map<String, Expr> roots) {
	private static final Set<String> EVENT_KEYS = Set.of("trigger", "entities", "key", "priority", "actions");

	@Nullable
	static EventSource parse(ResourceLocation file, JsonElement json, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!EVENT_KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
		}

		ResourceLocation triggerId = object.get("trigger") instanceof JsonPrimitive p && p.isString() ? Parser.id(p.getAsString()) : null;
		Trigger trigger = triggerId == null ? null : Triggers.REGISTRY.get(triggerId);
		if (trigger == null) parser.fail("trigger", object.has("trigger") ? "unknown trigger " + object.get("trigger") : "missing \"trigger\"");

		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
		else if (object.has("priority")) parser.fail("priority", "expected a whole number");

		EntityFilter filter = object.has("entities") ? filter(object.get("entities"), parser) : null;
		if (filter != null && trigger != null && trigger.self() == ValueType.WORLD) {
			parser.fail("entities", "this trigger runs on the world, not on entities");
		}

		ResourceLocation key = null;
		if (object.has("key")) {
			String name = object.get("key") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			key = name.indexOf(':') < 0 ? ResourceLocation.tryBuild(file.getNamespace(), name) : ResourceLocation.tryParse(name);
			if (key == null || key.getPath().isEmpty()) parser.fail("key", "expected an id like \"mana\"");
			else if (trigger != null && trigger.key() == null) parser.fail("key", "only data, key and state triggers take a key");
		}
		Map<String, Expr> roots = new LinkedHashMap<>();
		if (object.has("actions")) roots.put("actions", parser.expr(object.get("actions"), "actions"));
		else parser.fail("", "missing \"actions\"");
		return parser.failed() ? null : new EventSource(trigger, priority, filter, key, roots);
	}

	static EntityFilter filter(JsonElement json, Parser parser) {
		Set<EntityType<?>> types = new HashSet<>();
		List<TagKey<EntityType<?>>> tags = new ArrayList<>();
		JsonArray list = json instanceof JsonArray array ? array : null;
		int count = list == null ? 1 : list.size();
		for (int i = 0; i < count; i++) {
			JsonElement entry = list == null ? json : list.get(i);
			String path = list == null ? "entities" : "entities[" + i + "]";
			String name = entry instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			boolean tag = name.startsWith("#");
			ResourceLocation id = ResourceLocation.tryParse(tag ? name.substring(1) : name);
			if (id == null || id.getPath().isEmpty()) {
				parser.fail(path, "expected an entity id or tag, like \"minecraft:zombie\" or \"#minecraft:undead\"");
			} else if (tag) tags.add(TagKey.create(Registries.ENTITY_TYPE, id));
			else if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) types.add(BuiltInRegistries.ENTITY_TYPE.get(id));
			else parser.fail(path, "unknown entity '" + id + "'");
		}
		return new EntityFilter(Set.copyOf(types), List.copyOf(tags));
	}
}
