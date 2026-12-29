package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// sounds.json and subtitle texts of one pack, nothing is written before save()
public final class SoundEvents {
	public static final int MAX_SUBTITLE = 1024, MAX_SOUNDS = 1024;
	private final Path pack;
	private final Map<Path, JsonObject> files = new LinkedHashMap<>(), disk = new HashMap<>();

	public record Info(String id, String message, String event, String subtitle, List<String> sounds,
		Map<String, String> events) {
		public static Info failed(String id, String message) {
			return new Info(id, message, "", "", List.of(), Map.of());
		}
	}

	static class Refused extends Exception {
		Refused(String message) {
			super(message);
		}
	}

	interface Step {
		void run() throws IOException;
	}

	SoundEvents(Path pack) {
		this.pack = pack;
	}

	public static Info info(MinecraftServer server, String open, String id) {
		if (!EditorFiles.isSafe(id, AssetFiles.FOLDERS) || !id.contains(":sounds/")) return Info.failed(id, "ucm.editor.bad_id");
		if (!open.equals(EditorFiles.PACK) && !EditorPacks.exists(server, open)) return Info.failed(id, "ucm.editor.pack.gone");
		try {
			return new SoundEvents(EditorFiles.packDir(server, open)).info(ResourceLocation.parse(id));
		} catch (Refused e) {
			return Info.failed(id, e.getMessage());
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read the sound events for {}", id, e);
			return Info.failed(id, "ucm.editor.asset.unreadable");
		}
	}

	Info info(ResourceLocation file) throws IOException, Refused {
		String namespace = file.getNamespace();
		JsonObject sounds = sounds(namespace);
		// every event with its subtitle
		Map<String, String> events = new LinkedHashMap<>();
		for (String name : sounds.keySet()) {
			String text = text(namespace, sounds.getAsJsonObject(name));
			// the game can't send longer ones
			if (name.length() > EditorFiles.MAX_ID || text.length() > MAX_SUBTITLE) throw new Refused("ucm.editor.asset.sounds_too_big");
			events.put(name, text);
		}
		String own = event(file);
		String event = sounds.has(own) && plays(sounds, own, file) ? own
			: events.keySet().stream().filter(other -> plays(sounds, other, file)).findFirst().orElse("");
		if (event.isEmpty()) return new Info(file.toString(), "", "", "", List.of(), events);
		List<String> names = list(sounds, event).asList().stream().filter(sound -> !isEventName(sound)).map(SoundEvents::name).toList();
		if (names.size() > MAX_SOUNDS || names.stream().anyMatch(name -> name.length() > EditorFiles.MAX_ID)) {
			throw new Refused("ucm.editor.asset.sounds_too_big");
		}
		return new Info(file.toString(), "", event, text(namespace, sounds.getAsJsonObject(event)), names, events);
	}

	// an empty target gives the file its own event
	void added(ResourceLocation file, String subtitle, String target) throws IOException, Refused {
		if (!file.getPath().startsWith("sounds/")) return;
		JsonObject sounds = sounds(file.getNamespace());
		String event = target.isEmpty() ? event(file) : target;
		if (!target.isEmpty()) {
			if (!sounds.has(target)) throw new Refused("ucm.editor.asset.no_event");
			if (!plays(sounds, target, file)) list(sounds, target).add(full(file));
		} else if (!sounds.has(event)) {
			sounds.add(event, entry(file));
		}
		if (!subtitle.isEmpty()) subtitle(file.getNamespace(), event, subtitle);
	}

	void removed(ResourceLocation file) throws IOException, Refused {
		if (!file.getPath().startsWith("sounds/")) return;
		JsonObject sounds = sounds(file.getNamespace());
		for (String event : List.copyOf(sounds.keySet())) {
			JsonArray list = list(sounds, event);
			if (!list.asList().removeIf(sound -> isFile(sound, file)) || !list.isEmpty()) continue;
			subtitle(file.getNamespace(), event, "");
			sounds.remove(event);
		}
	}

	// a rename stays in its namespace
	void renamed(ResourceLocation from, ResourceLocation to) throws IOException, Refused {
		if (!from.getPath().startsWith("sounds/")) return;
		String namespace = from.getNamespace();
		JsonObject sounds = sounds(namespace);
		String old = event(from), renamed = event(to);
		boolean own = sounds.has(old) && plays(sounds, old, from);
		if (own && !old.equals(renamed) && sounds.has(renamed)) throw new Refused("ucm.editor.asset.event_exists");
		boolean played = false;
		for (String event : sounds.keySet()) {
			JsonArray list = list(sounds, event);
			for (int i = 0; i < list.size(); i++) {
				JsonElement sound = list.get(i);
				String name;
				if (isFile(sound, from)) {
					name = full(to);
					played = true;
				} else if (own && isEventName(sound) && name(sound).equals(ResourceLocation.fromNamespaceAndPath(namespace, old).toString())) {
					name = ResourceLocation.fromNamespaceAndPath(namespace, renamed).toString();
				} else {
					continue;
				}
				if (sound instanceof JsonObject object) object.addProperty("name", name);
				else list.set(i, new JsonPrimitive(name));
			}
		}
		if (own) {
			JsonObject entry = sounds.remove(old).getAsJsonObject();
			// our key follows the event, or a new sound with the old name would take its text
			String key = key(namespace, old), next = key(namespace, renamed);
			if (new JsonPrimitive(key).equals(entry.get("subtitle")) && !used(sounds, key) && texts(namespace).has(key) && !texts(namespace).has(next)) {
				entry.addProperty("subtitle", next);
				texts(namespace).add(next, texts(namespace).remove(key));
			}
			sounds.add(renamed, entry);
		} else if (!played && !sounds.has(renamed)) {
			sounds.add(renamed, entry(to));
		}
	}

	// names is the whole new list, entries that stay keep their volume and so on
	void changed(ResourceLocation file, String event, String subtitle, List<String> names) throws IOException, Refused {
		JsonObject sounds = sounds(file.getNamespace());
		if (!sounds.has(event)) throw new Refused("ucm.editor.asset.no_event");
		JsonArray list = list(sounds, event);
		list.asList().removeIf(sound -> !isEventName(sound) && !names.contains(name(sound)));
		Set<String> kept = new HashSet<>();
		for (JsonElement sound : list) {
			if (!isEventName(sound)) kept.add(name(sound));
		}
		for (String name : names) {
			if (!kept.add(name)) continue;
			if (!name.startsWith(file.getNamespace() + ":") || !inPack(name)) throw new Refused("ucm.editor.asset.no_sound");
			list.add(name);
		}
		if (list.isEmpty()) throw new Refused("ucm.editor.asset.last_sound");
		// an unchanged text keeps the key, even one without a text in this pack
		if (!subtitle.equals(text(file.getNamespace(), sounds.getAsJsonObject(event)))) subtitle(file.getNamespace(), event, subtitle);
	}

	private boolean inPack(String name) {
		int colon = name.indexOf(':');
		String id = name.substring(0, colon + 1) + "sounds/" + name.substring(colon + 1) + ".ogg";
		return EditorFiles.isSafe(id, AssetFiles.FOLDERS) && Files.isRegularFile(EditorFiles.target(pack, ResourceLocation.parse(id)));
	}

	private String text(String namespace, JsonObject entry) throws IOException, Refused {
		if (!entry.has("subtitle")) return "";
		return texts(namespace).get(entry.get("subtitle").getAsString()) instanceof JsonPrimitive p ? p.getAsString() : "";
	}

	private void subtitle(String namespace, String event, String text) throws IOException, Refused {
		JsonObject entry = sounds(namespace).getAsJsonObject(event);
		String own = key(namespace, event);
		if (text.isEmpty()) {
			if (new JsonPrimitive(own).equals(entry.remove("subtitle")) && !used(sounds(namespace), own)) texts(namespace).remove(own);
			return;
		}
		String key = entry.has("subtitle") ? entry.get("subtitle").getAsString() : own;
		// another event can still use the text of a renamed or deleted one
		while (!entry.has("subtitle") && used(sounds(namespace), key)) key += "_2";
		texts(namespace).addProperty(key, text);
		entry.addProperty("subtitle", key);
	}

	private JsonObject sounds(String namespace) throws IOException, Refused {
		JsonObject sounds = load(pack.resolve("assets").resolve(namespace).resolve("sounds.json"), "ucm.editor.asset.bad_sounds");
		if (!sounds.keySet().stream().allMatch(ResourceLocation::isValidPath) || !sounds.asMap().values().stream().allMatch(SoundEvents::isEvent)) throw new Refused("ucm.editor.asset.bad_sounds");
		return sounds;
	}

	private JsonObject texts(String namespace) throws IOException, Refused {
		return load(pack.resolve("assets").resolve(namespace).resolve("lang/en_us.json"), "ucm.editor.asset.bad_sound_texts");
	}

	private JsonObject load(Path path, String refused) throws IOException, Refused {
		JsonObject json = files.get(path);
		if (json != null) return json;
		try {
			json = Files.exists(path) ? GsonHelper.parse(Files.readString(path)) : new JsonObject();
		} catch (JsonParseException e) {
			throw new Refused(refused);
		}
		files.put(path, json);
		disk.put(path, json.deepCopy());
		return json;
	}

	void save() throws IOException {
		save(() -> {}, () -> {});
	}

	// the sound is only touched once the new files are written, undo runs when they can't be swapped in
	void save(Step sound, Step undo) throws IOException {
		List<Path> changed = new ArrayList<>();
		try {
			for (Map.Entry<Path, JsonObject> file : files.entrySet()) {
				Path path = file.getKey();
				if (file.getValue().equals(disk.get(path))) continue;
				Files.createDirectories(path.getParent());
				Files.writeString(temp(path), EditorFiles.pretty(file.getValue()) + "\n");
				changed.add(path);
			}
			sound.run();
			try {
				for (Path path : changed) Files.move(temp(path), path, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				undo.run();
				throw e;
			}
		} finally {
			for (Path path : files.keySet()) Files.deleteIfExists(temp(path));
		}
	}

	private static Path temp(Path path) {
		return path.resolveSibling(path.getFileName() + ".tmp");
	}

	private static boolean isEvent(JsonElement json) {
		return json instanceof JsonObject event && (!event.has("subtitle") || isText(event.get("subtitle")))
			&& event.get("sounds") instanceof JsonArray sounds
			&& sounds.asList().stream().allMatch(sound -> isText(sound instanceof JsonObject object ? object.get("name") : sound));
	}

	private static boolean isText(JsonElement json) {
		return json instanceof JsonPrimitive p && p.isString();
	}

	private static JsonArray list(JsonObject sounds, String event) {
		return sounds.getAsJsonObject(event).getAsJsonArray("sounds");
	}

	private static boolean plays(JsonObject sounds, String event, ResourceLocation file) {
		return list(sounds, event).asList().stream().anyMatch(sound -> isFile(sound, file));
	}

	// a "type": "event" entry names another event, not a file
	private static boolean isEventName(JsonElement sound) {
		return sound instanceof JsonObject object && new JsonPrimitive("event").equals(object.get("type"));
	}

	private static boolean isFile(JsonElement sound, ResourceLocation file) {
		return !isEventName(sound) && name(sound).equals(full(file));
	}

	private static boolean used(JsonObject sounds, String key) {
		JsonPrimitive subtitle = new JsonPrimitive(key);
		return sounds.asMap().values().stream().anyMatch(entry -> subtitle.equals(entry.getAsJsonObject().get("subtitle")));
	}

	private static String name(JsonElement sound) {
		String name = (sound instanceof JsonObject object ? object.get("name") : sound).getAsString();
		return name.contains(":") ? name : "minecraft:" + name;
	}

	// without the namespace the game looks in minecraft
	private static String full(ResourceLocation file) {
		return file.getNamespace() + ":" + AssetFiles.name(file);
	}

	static String event(ResourceLocation file) {
		return AssetFiles.name(file).replace('/', '.');
	}

	private static String key(String namespace, String event) {
		return "subtitles." + namespace + "." + event;
	}

	private static JsonObject entry(ResourceLocation file) {
		JsonArray sounds = new JsonArray();
		sounds.add(full(file));
		JsonObject entry = new JsonObject();
		entry.add("sounds", sounds);
		return entry;
	}
}
