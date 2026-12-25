package com.alexander.ucm.editor;

import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagKey;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class TagFiles {
	public static final String ENTITIES = Registries.tagsDirPath(Registries.ENTITY_TYPE) + "/", ITEMS = Registries.tagsDirPath(Registries.ITEM) + "/";
	private static final String SELF = "a tag can't be in itself, the game drops the whole tag";

	public static boolean isTag(String path) {
		return path.startsWith(ENTITIES) || path.startsWith(ITEMS);
	}

	static List<LoadError> check(ResourceLocation file, JsonElement json) {
		JsonObject tag = json instanceof JsonObject object ? object : new JsonObject();
		List<LoadError> errors = new ArrayList<>();
		if (tag.has("replace") && !isBoolean(tag.get("replace"))) errors.add(new LoadError(file, "replace", "expected true or false"));
		if (!(tag.get("values") instanceof JsonArray values)) {
			errors.add(new LoadError(file, "values", "expected a list of ids and #tags"));
			return errors;
		}
		for (int i = 0; i < values.size(); i++) {
			String path = "values[" + i + "]";
			if (values.get(i) instanceof JsonObject entry) {
				boolean optional = entry.get("required") instanceof JsonPrimitive required && required.isBoolean() && !required.getAsBoolean();
				if (!isEntry(entry.get("id"))) errors.add(new LoadError(file, path + ".id", "expected an id or a #tag"));
				else if (!optional && isSelf(file, entry.get("id"))) errors.add(new LoadError(file, path, SELF));
				if (entry.has("required") && !isBoolean(entry.get("required"))) errors.add(new LoadError(file, path + ".required", "expected true or false"));
			} else if (!isEntry(values.get(i))) {
				errors.add(new LoadError(file, path, "expected an id, a #tag or an object with \"id\" and \"required\", not " + values.get(i)));
			} else if (isSelf(file, values.get(i))) {
				errors.add(new LoadError(file, path, SELF));
			}
		}
		// neoforge's remove list is only checked by the codec, a bad one skips the whole file
		if (errors.isEmpty()) TagFile.CODEC.parse(JsonOps.INSTANCE, json).ifError(e -> errors.add(new LoadError(file, "", "the game can't read this tag: " + e.message())));
		return errors;
	}

	// one missing required entry makes the game drop the whole tag
	static List<LoadError> missing(ResourceManager resources, ResourceLocation file, JsonElement json) {
		boolean items = file.getPath().startsWith(ITEMS);
		Registry<?> registry = items ? BuiltInRegistries.ITEM : BuiltInRegistries.ENTITY_TYPE;
		List<LoadError> errors = new ArrayList<>();
		JsonArray values = json.getAsJsonObject().getAsJsonArray("values");
		for (int i = 0; i < values.size(); i++) {
			JsonElement value = values.get(i);
			if (value instanceof JsonObject entry) {
				if (entry.has("required") && !entry.get("required").getAsBoolean()) continue;
				value = entry.get("id");
			}
			String name = value.getAsString();
			boolean tag = name.startsWith("#");
			ResourceLocation id = ResourceLocation.parse(tag ? name.substring(1) : name), source = id.withPrefix(items ? ITEMS : ENTITIES);
			if (tag ? exists(resources, registry, source.withSuffix(".json"), id) : registry.containsKey(id)) continue;
			String kind = tag ? "tag" : items ? "item" : "entity";
			errors.add(new LoadError(file, "values[" + i + "]", "unknown " + kind + " '" + name + "', the game drops the whole tag unless this entry is optional"));
		}
		return errors;
	}

	private static <T> boolean exists(ResourceManager resources, Registry<T> registry, ResourceLocation file, ResourceLocation tag) {
		return registry.getTags().anyMatch(known -> known.getFirst().location().equals(tag)
			&& (isLive(known.getFirst(), known.getSecond()) || resources.getResource(file).isPresent()));
	}

	// a reload keeps deleted tags in the registry with old entries, only the entries forget them
	public static <T> boolean isLive(TagKey<T> tag, HolderSet.Named<T> entries) {
		return entries.stream().anyMatch(entry -> entry.is(tag));
	}

	private static boolean isSelf(ResourceLocation file, JsonElement entry) {
		String name = entry.getAsString();
		return name.startsWith("#") && ResourceLocation.parse(name.substring(1)).withPrefix(file.getPath().startsWith(ITEMS) ? ITEMS : ENTITIES).equals(file);
	}

	private static boolean isBoolean(JsonElement json) {
		return json instanceof JsonPrimitive p && p.isBoolean();
	}

	private static boolean isEntry(@Nullable JsonElement json) {
		if (!(json instanceof JsonPrimitive p) || !p.isString()) return false;
		ResourceLocation id = ResourceLocation.tryParse(p.getAsString().replaceFirst("^#", ""));
		// ResourceLocation allows an empty path
		return id != null && !id.getPath().isEmpty();
	}

	private TagFiles() {
	}
}
