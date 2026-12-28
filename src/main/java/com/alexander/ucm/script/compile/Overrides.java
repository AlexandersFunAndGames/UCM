package com.alexander.ucm.script.compile;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Where;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class Overrides {
	private static final Set<String> KEYS = Set.of("target", "path", "priority", "replace");
	private static final Pattern PATH = Pattern.compile("[^.\\[\\]]+(\\[\\d{1,9}])*+(\\.[^.\\[\\]]+(\\[\\d{1,9}])*+)*+");
	public static final JsonPrimitive ORIGINAL = new JsonPrimitive("$original");

	private final Map<ResourceLocation, JsonElement> files;
	private final Map<ResourceLocation, Target> targets = new HashMap<>();

	public Overrides(Map<ResourceLocation, JsonElement> files, List<LoadError> errors) {
		this.files = new LinkedHashMap<>(files);
		Map<Patch, Spot> spots = new TreeMap<>(Comparator.comparingInt(Patch::priority).thenComparing(Patch::file));
		Set<ResourceLocation> disabled = new HashSet<>();
		files.forEach((file, json) -> {
			if (!file.getPath().startsWith(Scripts.OVERRIDES)) return;
			int firstError = errors.size();
			Parser parser = new Parser(file, errors);
			Patch patch = parse(file, json, parser);
			if (patch == null) return;
			if (!files.containsKey(patch.target())) {
				if (!parser.failed()) parser.fail("target", "there's no " + patch.target());
			} else if (parser.failed()) {
				disabled.add(patch.target());
				blameBroken(patch.target(), errors, firstError);
			} else {
				Spot spot = find(patch, targets.computeIfAbsent(patch.target(),
					target -> new Target(files.get(target).deepCopy(), new IdentityHashMap<>(), new HashMap<>())).json(), parser);
				if (spot != null) spots.put(patch, spot);
			}
		});
		spots.forEach((patch, spot) -> replace(patch, spot, targets.get(patch.target()).moved()));
		spots.forEach((patch, spot) -> {
			Target target = targets.get(patch.target());
			if (contains(target.json(), spot.parent())) target.overridden().put(spot.where().path(), patch.file());
			else errors.add(new LoadError(patch.file(), patch.path() == null ? "target" : "path", "another override already replaced the block around this"));
		});
		targets.forEach((file, target) -> this.files.put(file, target.json()));
		this.files.keySet().removeAll(disabled);
	}

	public Map<ResourceLocation, JsonElement> files() {
		return files;
	}

	public Parser parser(ResourceLocation file, List<LoadError> errors) {
		Target target = targets.get(file);
		return target == null ? new Parser(file, errors) : new Parser(file, errors, target.moved(), target.overridden());
	}

	public void blame(ResourceLocation file, List<LoadError> errors, int from) {
		if (blameBroken(file, errors, from) || !targets.containsKey(file)) return;
		List<LoadError> own = List.copyOf(errors.subList(from, errors.size()));
		List<ResourceLocation> changed = targets.get(file).overridden().entrySet().stream()
			.filter(set -> own.stream().anyMatch(error -> !Parser.inside(error.path(), set.getKey()))).map(Map.Entry::getValue).distinct().sorted().toList();
		if (changed.isEmpty()) return;
		errors.add(new LoadError(file, "", "changed by " + changed.stream().map(ResourceLocation::toString).collect(Collectors.joining(", "))));
		changed.forEach(override -> errors.add(new LoadError(override, "", file + " failed to load with this override applied")));
	}

	// replacements parse inside their target, so errors disable it too
	private static boolean blameBroken(ResourceLocation file, List<LoadError> errors, int from) {
		List<ResourceLocation> broken = errors.subList(from, errors.size()).stream().map(LoadError::file).filter(f -> !f.equals(file)).distinct().toList();
		broken.forEach(override -> errors.add(new LoadError(file, "", "disabled because override " + override + " failed")));
		return !broken.isEmpty();
	}

	@Nullable
	private static Patch parse(ResourceLocation file, JsonElement json, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
		}
		String text = object.get("target") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		int hash = text.indexOf('#');
		String node = hash < 0 ? null : text.substring(hash + 1);
		ResourceLocation target = Parser.id(hash < 0 ? text : text.substring(0, hash));
		if (target == null || target.getPath().isEmpty() || "".equals(node))
			return parser.fail("target", "expected a target like \"namespace:events/file\" or \"namespace:events/file#node_id\"");
		if (Stream.of(Scripts.EVENTS, Scripts.FUNCTIONS, Scripts.GOALS).noneMatch(target.getPath()::startsWith))
			return parser.fail("target", "only events, functions and goals can be overridden");

		String path = null;
		if (object.has("path")) {
			path = object.get("path") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (!PATH.matcher(path).matches()) parser.fail("path", "expected a path like \"actions[0].amount\"");
		} else if (node == null) {
			parser.fail("target", "needs a \"path\" too, or a block's id like \"" + text + "#node_id\"");
		}
		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = (int) p.getAsDouble();
		else if (object.has("priority")) parser.fail("priority", "expected a whole number");
		if (!object.has("replace")) parser.fail("", "missing \"replace\"");
		return new Patch(file, target, node, path, priority, object.get("replace"));
	}

	@Nullable
	private static Spot find(Patch patch, JsonElement json, Parser parser) {
		Where at = new Where(patch.target(), "");
		Spot spot = null;
		if (patch.node() != null) {
			spot = block(json, patch.node(), at);
			if (spot == null) return parser.fail("target", "there's no block with the id '" + patch.node() + "' in " + patch.target());
			if (patch.path() == null) return spot;
			json = spot.value();
			at = spot.where();
		}
		for (String part : patch.path().split("[.\\[]")) {
			boolean index = part.endsWith("]");
			String key = index ? part.substring(0, part.length() - 1) : part;
			boolean there = index ? json instanceof JsonArray list && Integer.parseInt(key) < list.size() : json instanceof JsonObject;
			if (!there) return parser.fail("path", "there's nothing at '" + patch.path() + "' in " + patch.target() + (patch.node() == null ? "" : "#" + patch.node()));
			spot = new Spot(json, key, index ? at.index(Integer.parseInt(key)) : at.child(key));
			json = spot.value();
			at = spot.where();
		}
		return spot;
	}

	@Nullable
	private static Spot block(JsonElement json, String id, Where at) {
		if (json instanceof JsonObject object) {
			for (String key : object.keySet()) {
				Spot found = block(new Spot(object, key, at.child(key)), id);
				if (found != null) return found;
			}
		} else if (json instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) {
				Spot found = block(new Spot(list, String.valueOf(i), at.index(i)), id);
				if (found != null) return found;
			}
		}
		return null;
	}

	@Nullable
	private static Spot block(Spot spot, String id) {
		return isBlock(spot.value()) && new JsonPrimitive(id).equals(spot.value().getAsJsonObject().get("id")) ? spot : block(spot.value(), id, spot.where());
	}

	private static void replace(Patch patch, Spot spot, Map<JsonElement, Where> moved) {
		JsonElement old = spot.value();
		JsonElement replaced = patch.replace().deepCopy();
		if (old != null) {
			replaced = withOriginal(replaced, old);
			if (isBlock(old) && isBlock(replaced)) {
				JsonElement id = old.getAsJsonObject().remove("id");
				if (id != null && !replaced.getAsJsonObject().has("id")) replaced.getAsJsonObject().add("id", id);
			}
			moved.putIfAbsent(old, spot.where());
		}
		moved.putIfAbsent(replaced, new Where(patch.file(), "replace"));
		spot.set(replaced);
	}

	private static JsonElement withOriginal(JsonElement json, JsonElement old) {
		if (json.equals(ORIGINAL)) return old;
		if (json instanceof JsonObject object) object.asMap().replaceAll((key, value) -> withOriginal(value, old));
		else if (json instanceof JsonArray list) list.asList().replaceAll(value -> withOriginal(value, old));
		return json;
	}

	private static boolean isBlock(@Nullable JsonElement json) {
		if (!(json instanceof JsonObject object) || !(object.get("type") instanceof JsonPrimitive name) || !name.isString()) return false;
		ResourceLocation type = Parser.id(name.getAsString());
		return type != null && ScriptRegistries.NODE_TYPES.containsKey(type);
	}

	private static boolean contains(JsonElement json, JsonElement part) {
		if (json == part) return true;
		if (json instanceof JsonObject object) return object.asMap().values().stream().anyMatch(value -> contains(value, part));
		return json instanceof JsonArray list && list.asList().stream().anyMatch(value -> contains(value, part));
	}

	private record Patch(ResourceLocation file, ResourceLocation target, @Nullable String node, @Nullable String path, int priority, JsonElement replace) {
	}

	private record Target(JsonElement json, Map<JsonElement, Where> moved, Map<String, ResourceLocation> overridden) {
	}

	private record Spot(JsonElement parent, String key, Where where) {
		@Nullable
		JsonElement value() {
			return parent instanceof JsonArray list ? list.get(Integer.parseInt(key)) : parent.getAsJsonObject().get(key);
		}

		void set(JsonElement value) {
			if (parent instanceof JsonArray list) list.set(Integer.parseInt(key), value);
			else parent.getAsJsonObject().add(key, value);
		}
	}
}
