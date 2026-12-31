package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorRowsPayload;
import com.alexander.ucm.neoforge.EditorSectionPayload;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.editor.PackPicker;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class Drafts {
	private static final int KEPT = 100;

	private record Source(ResourceLocation file, String name, Animation animation) {
	}

	private record Posed(Animation base, Animation animation) {
	}

	// test values of queries, by name, gone with the editor
	final Map<String, Float> tests = new HashMap<>();
	final Saving saving = new Saving(this);
	private final Map<ResourceLocation, Clip> clips = new HashMap<>();
	private final Map<ResourceLocation, Rows> rows = new HashMap<>();
	private final Map<ResourceLocation, Posed> posed = new HashMap<>();
	private final Map<ResourceLocation, JsonObject> sections = new HashMap<>();
	private final Map<ResourceLocation, List<LoadError>> errors = new HashMap<>();
	private final Set<ResourceLocation> asked = new HashSet<>();
	private final Map<Clip, Clip> waiting = new HashMap<>();
	private Map<ResourceLocation, JsonElement> files = Map.of();
	private Map<ResourceLocation, Source> sources = Map.of();
	private List<ResourceLocation> animations = List.of();
	private final Map<ResourceLocation, Original> originals = new TreeMap<>();
	private Map<Original, Supplier<JsonObject>> originalJson = Map.of();
	private final Map<ResourceLocation, Native> natives = new HashMap<>();
	@Nullable
	private Clip removed;
	@Nullable
	private Rows removedRows;
	@Nullable
	private ResourceLocation imported;

	Drafts() {
		take();
	}

	void take() {
		for (Draft draft : Stream.concat(EditorClient.DRAFTS.stream(), EditorClient.HISTORY.stream()).toList()) {
			if (draft instanceof Clip open) clips.put(open.animation().id(), open);
			else if (draft instanceof Rows open) rows.put(open.animation(), open);
		}
		EditorClient.DRAFTS.clear();
		EditorClient.HISTORY.clear();
	}

	boolean outdated() {
		return files != ClientAnimations.files();
	}

	void reload() {
		files = ClientAnimations.files();
		clips.entrySet().removeIf(entry -> {
			Clip open = entry.getValue();
			if (saving.has(open) || !open.outdated(json(open.file(), open.name()))) return false;
			Rows about = rows.get(entry.getKey());
			if (about != null && canDrop(about)) rows.remove(entry.getKey());
			return true;
		});
		rows.values().removeIf(open -> canDrop(open) && !isNew(open.animation()) && json(open.file(), open.name()) == null);
		sections.clear();
		errors.clear();
		asked.clear();
		waiting.values().forEach(from -> ask(from.file()));
		sources = new TreeMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			if (!(json instanceof JsonObject object) || !(object.get("animations") instanceof JsonObject list)) return;
			for (String name : list.keySet()) {
				// unknown queries too, the formula gets fixed in here
				Animation animation = Animations.parse(file, name, list.get(name));
				if (animation != null) sources.putIfAbsent(animation.id(), new Source(file, name, animation));
			}
		});
	}

	void fit(Collection<String> bones, @Nullable ResourceLocation own, Map<Original, Supplier<JsonObject>> theirs) {
		originalJson = theirs;
		originals.clear();
		natives.clear();
		for (Original original : theirs.keySet()) {
			ResourceLocation id = original.file().withSuffix("/" + Native.path(original));
			while (originals.containsKey(id)) id = id.withSuffix("_");
			originals.put(id, original);
		}
		Set<ResourceLocation> fitting = new TreeSet<>();
		sources.forEach((id, source) -> {
			Set<String> keyed = source.animation.bones().keySet();
			boolean bonesFit = bones.containsAll(keyed) && (own == null || isFor(source.file, own) || !keyed.isEmpty());
			if (source.file.equals(imported) || isTheirs(source.animation) || bonesFit) fitting.add(id);
		});
		clips.forEach((id, open) -> {
			Set<String> keyed = open.animation().bones().keySet();
			if (sources.containsKey(id)) return;
			if (open.file().equals(imported) || isTheirs(open.animation()) || bones.containsAll(keyed) && (isFor(open.file(), own) || !keyed.isEmpty()
				|| own == null && open.isNew() && Who.of(open.file()) == null)) fitting.add(id);
		});
		animations = List.copyOf(fitting);
	}

	List<Draft> imported(String name, JsonObject converted, List<Component> notes) {
		ResourceLocation file = inPack("animations/" + name);
		for (int i = 2; hasFile(file); i++) file = inPack("animations/" + name + "_" + i);
		imported = file;
		JsonObject section = converted.get("ucm") instanceof JsonObject object ? object : new JsonObject();
		List<Draft> made = new ArrayList<>();
		// the server refuses a file over MAX_JSON
		JsonObject written = new JsonObject(), fitting = new JsonObject();
		written.addProperty("format_version", "1.8.0");
		written.add("animations", fitting);
		for (Map.Entry<String, JsonElement> entry : converted.getAsJsonObject("animations").entrySet()) {
			String key = entry.getKey();
			List<LoadError> broken = new ArrayList<>();
			Animation parsed = Animations.parse(file, key, entry.getValue(), broken, ClientAnimations.queries());
			if (parsed == null) {
				notes.add(Component.translatable("ucm.import.left_out.broken", key, broken.getFirst().message()));
				continue;
			}
			String free = key;
			for (int i = 2; isTaken(file.withPath(Animations.path(free))); i++) free = key + "_" + i;
			if (!free.equals(key)) notes.add(Component.translatable("ucm.import.renamed", key, free));
			Clip copy = new Clip(file, free, entry.getValue().getAsJsonObject()).copy(file, free);
			fitting.add(free, copy.json());
			if (EditorFiles.pretty(written).getBytes(StandardCharsets.UTF_8).length > EditorFiles.MAX_JSON) {
				fitting.remove(free);
				notes.add(Component.translatable("ucm.import.left_out.too_big", key, EditorFiles.MAX_JSON / 1024));
				continue;
			}
			Clip clip = add(copy);
			made.add(clip);
			if (section.get(key) instanceof JsonObject about) {
				Rows open = new Rows(file, free, about, clip.animation().length()).copy(file, free);
				rows.put(clip.animation().id(), open);
				made.add(open);
			}
		}
		return made;
	}

	private boolean hasFile(ResourceLocation file) {
		return ClientAnimations.files().containsKey(file) || clips.values().stream().anyMatch(open -> open.file().equals(file));
	}

	private boolean isTaken(ResourceLocation animation) {
		// canOpen also covers animations the loader skipped
		return ClientAnimations.ids().contains(animation) || canOpen(animation);
	}

	void dropImported() {
		clips.values().stream().filter(open -> open.file().equals(imported)).toList().forEach(this::remove);
		removed = null;
	}

	private static boolean isFor(ResourceLocation file, @Nullable ResourceLocation own) {
		return own != null && own.getPath().equals(file.getPath());
	}

	// geckolib ignores missing bones
	private boolean isTheirs(Animation animation) {
		return animation.copyOf() != null && originals.values().stream().anyMatch(original -> original.file().equals(animation.copyOf().file()));
	}

	Map<ResourceLocation, Original> originals() {
		return originals;
	}

	@Nullable
	Native original(ResourceLocation id) {
		Original original = originals.get(id);
		return original == null ? null : natives.computeIfAbsent(id, i -> Native.open(original, originalJson.get(original).get()));
	}

	float length(Original original) {
		for (Map.Entry<ResourceLocation, Original> entry : originals.entrySet()) {
			if (!entry.getValue().equals(original)) continue;
			Clip open = original(entry.getKey()).clip();
			return open == null ? Float.NaN : open.animation().length();
		}
		return Float.NaN;
	}

	boolean hasOwn(EntityType<?> mob) {
		String path = "animations/" + EntityType.getKey(mob).getPath();
		return Stream.concat(sources.values().stream().map(Source::file), clips.values().stream().map(Draft::file))
			.anyMatch(file -> file.getPath().equals(path));
	}

	@Nullable
	private JsonElement json(ResourceLocation file, String name) {
		return files.get(file) instanceof JsonObject object && object.get("animations") instanceof JsonObject list ? list.get(name) : null;
	}

	List<ResourceLocation> animations() {
		return animations;
	}

	boolean canOpen(ResourceLocation id) {
		return sources.containsKey(id) || clips.containsKey(id);
	}

	@Nullable
	ResourceLocation file(ResourceLocation id) {
		Source source = sources.get(id);
		return source == null ? null : source.file;
	}

	boolean isNew(@Nullable ResourceLocation id) {
		return clips.containsKey(id) && clips.get(id).isNew();
	}

	@Nullable
	Clip clip(ResourceLocation id) {
		if (originals.containsKey(id)) return original(id).clip();
		return clips.computeIfAbsent(id, i -> {
			Source of = sources.get(i);
			return new Clip(of.file, of.name, json(of.file, of.name).getAsJsonObject());
		});
	}

	@Nullable
	Rows rows(Clip open) {
		ResourceLocation id = open.animation().id();
		return clips.get(id) == open ? rows.get(id) : null;
	}

	Map<String, Float> values(ResourceLocation id) {
		Rows open = rows.get(id);
		return open == null ? ClientAnimations.values(id) : open.defaults();
	}

	void openRows(Clip open) {
		ResourceLocation id = open.animation().id();
		if (clips.get(id) != open || waiting.containsKey(open)) return;
		if (open.isNew() || sections.containsKey(open.file())) rows.computeIfAbsent(id, i -> readRows(open));
		else ask(open.file());
	}

	private Rows readRows(Clip of) {
		return new Rows(of.file(), of.name(), section(of.file(), of.name()), of.animation().length());
	}

	List<LoadError> errors(Rows open) {
		return errors.getOrDefault(open.file(), List.of()).stream().filter(error -> sections.get(open.file()).keySet().stream()
			.filter(name -> (error.path() + ".").startsWith("ucm." + name + "."))
			.max(Comparator.comparingInt(String::length)).filter(open.name()::equals).isPresent()).toList();
	}

	JsonObject section(ResourceLocation file, String name) {
		return sections.containsKey(file) && sections.get(file).get(name) instanceof JsonObject entry ? entry : new JsonObject();
	}

	// only with a dirty clip, the server refuses rows alone
	void fileGone(ResourceLocation file) {
		rows.values().stream()
			.filter(open -> open.file().equals(file) && clips.containsKey(open.animation()) && clips.get(open.animation()).dirty())
			.forEach(open -> open.saved(new JsonObject()));
	}

	private boolean canDrop(Rows open) {
		return !saving.has(open) && !open.dirty();
	}

	private void ask(ResourceLocation file) {
		if (asked.add(file)) PacketDistributor.sendToServer(new EditorRowsPayload(file.toString()));
	}

	boolean arrived(EditorSectionPayload answer) {
		ResourceLocation file = ResourceLocation.parse(answer.id());
		if (!asked.contains(file)) return false;
		// stays in asked so a refused file isn't requested again
		if (!answer.refused().isEmpty()) return true;
		asked.remove(file);
		sections.put(file, JsonParser.parseString(answer.json()).getAsJsonObject());
		errors.put(file, answer.errors());
		rows.values().removeIf(open -> open.file().equals(file) && !saving.has(open) && open.outdated(section(file, open.name())));
		waiting.entrySet().removeIf(copy -> {
			Clip made = copy.getKey(), from = copy.getValue();
			if (!from.file().equals(file)) return false;
			rows.put(made.animation().id(), readRows(from).copy(made.file(), made.name()));
			return true;
		});
		clips.values().stream().filter(open -> open.file().equals(file)).forEach(this::openRows);
		return true;
	}

	private void copyRows(Clip from, Clip made) {
		openRows(from);
		Rows open = rows(from);
		if (open != null) rows.put(made.animation().id(), open.copy(made.file(), made.name()));
		else if (clips.containsValue(from)) waiting.put(made, waiting.getOrDefault(from, from));
	}

	@Nullable
	Clip make(@Nullable ResourceLocation file, String name) {
		if (file == null) return add(Clip.empty(inPack("animations/" + name), "animation." + name));
		return add(Clip.emptyForMob(file, "animation." + name));
	}

	@Nullable
	Clip make(ResourceLocation file, String name, Original original, float length) {
		return add(Clip.replacing(file, "animation." + name, original, length));
	}

	void startRow(Clip made, Rows.Kind kind) {
		Rows first = new Rows(made.file(), made.name(), new JsonObject(), made.animation().length());
		first.add(kind, 0);
		rows.put(made.animation().id(), first.copy(made.file(), made.name()));
	}

	@Nullable
	Clip copy(Clip original, ResourceLocation file, String name) {
		Clip made = add(original.copy(file, "animation." + name));
		if (made != null) copyRows(original, made);
		return made;
	}

	@Nullable
	private Clip add(Clip made) {
		ResourceLocation id = made.animation().id();
		if (sources.containsKey(id) || clips.containsKey(id)) return null;
		clips.put(id, made);
		removed = null;
		return made;
	}

	@Nullable
	ResourceLocation rival(Animation copy) {
		return all()
			.filter(other -> other.replaces() && other.copyOf().equals(copy.copyOf()) && Objects.equals(other.state(), copy.state())
				&& !other.id().equals(copy.id()))
			.map(Animation::id).findFirst().orElse(null);
	}

	Stream<Animation> all() {
		return Stream.concat(sources.values().stream().map(Source::animation), clips.values().stream().map(Clip::animation));
	}

	boolean canRemove(@Nullable Clip open, @Nullable ResourceLocation file) {
		return open != null && open.isNew() && !open.canUndo() && !saving.has(open) && isFor(open.file(), file)
			&& !waiting.containsKey(open) && (rows(open) == null || !rows(open).canUndo());
	}

	void remove(Clip open) {
		clips.remove(open.animation().id());
		removedRows = rows.remove(open.animation().id());
		removed = open;
		open.stamp();
	}

	int removedAt() {
		return removed.changed();
	}

	boolean canPutBack(@Nullable ResourceLocation file) {
		return removed != null && isFor(removed.file(), file) && !canOpen(removed.animation().id());
	}

	Clip putBack() {
		Clip open = removed;
		clips.put(open.animation().id(), open);
		if (removedRows != null) rows.put(open.animation().id(), removedRows);
		removed = null;
		return open;
	}

	Collection<Clip> clips() {
		return clips.values();
	}

	void forget(ResourceLocation id) {
		Clip gone = clips.remove(id);
		rows.remove(id);
		posed.remove(id);
		if (gone != null) waiting.remove(gone);
		if (removed != null && removed.animation().id().equals(id)) removed = null;
	}

	static ResourceLocation inPack(String path) {
		return ResourceLocation.fromNamespaceAndPath(PackPicker.namespace(), path);
	}

	@Nullable
	Animation shown(ResourceLocation id) {
		Clip open = originals.containsKey(id) ? original(id).clip() : clips.get(id);
		return open == null ? ClientAnimations.animation(id) : posed(open.animation());
	}

	// unsaved windows too
	List<AnimationWindow> windows(ResourceLocation id) {
		Rows open = rows.get(id);
		if (open == null) return ClientAnimations.windows(id);
		return open.rows().stream().filter(row -> row.spot().kind() == Rows.Kind.WINDOWS)
			.map(row -> new AnimationWindow(row.spot().at(), row.from(), row.to(), 0, false)).toList();
	}

	// pose modes are in the rows, the clip doesn't have them
	Animation posed(Animation animation) {
		Rows open = rows.get(animation.id());
		Animation loaded = open == null ? ClientAnimations.animation(animation.id()) : null;
		if (open == null && loaded == null) return animation;
		Map<String, Boolean> poses = open != null ? open.poses() : loaded.poses();
		// the preview only samples again for a new instance
		Posed last = posed.get(animation.id());
		if (last == null || last.base != animation || !last.animation.poses().equals(poses)) {
			last = new Posed(animation, animation.posed(poses));
			posed.put(animation.id(), last);
		}
		return last.animation;
	}

	@Nullable
	Entry find(List<Entry> entries, Entry old) {
		if (entries.contains(old)) return old;
		return entries.stream().filter(entry -> entry.samePart(old)).findFirst()
			.or(() -> entries.stream().filter(entry -> entry.plays(old)).findFirst())
			.or(() -> entries.stream().filter(entry -> entry.id().equals(old.id())).findFirst()).orElse(null);
	}

	boolean unsaved(Entry entry) {
		if (entry.goal() != null && entry.phase() == null) {
			return entry.goal().phases().stream().flatMap(phase -> phase.animations().stream()).anyMatch(this::dirty);
		}
		return dirty(entry.id());
	}

	private boolean dirty(@Nullable ResourceLocation id) {
		return clips.containsKey(id) && clips.get(id).dirty() || rows.containsKey(id) && rows.get(id).dirty();
	}

	private Stream<ResourceLocation> edited() {
		return Stream.concat(clips.keySet().stream(), rows.keySet().stream()).distinct();
	}

	// clip before rows, rows need the animation in the file
	private Stream<Draft> changes(ResourceLocation id) {
		return Stream.of(clips.get(id), rows.get(id)).filter(draft -> draft != null && draft.dirty());
	}

	List<Draft> unsaved() {
		return edited().flatMap(this::changes).toList();
	}

	List<Draft> history(boolean discarded) {
		return edited().filter(id -> !discarded || !dirty(id))
			.map(id -> Stream.of(clips.get(id), rows.get(id)).filter(draft -> draft != null && !draft.dirty() && draft.hasHistory()).toList())
			.filter(kept -> !kept.isEmpty())
			.sorted(Comparator.comparingInt((List<Draft> kept) -> kept.stream().mapToInt(Draft::changed).max().getAsInt()).reversed())
			.limit(KEPT).flatMap(List::stream).toList();
	}

	List<String> unsavedNames() {
		return unsaved().stream()
			.map(draft -> draft instanceof Clip open ? open.animation().id().getPath() : ((Rows) draft).animation().getPath())
			.distinct().toList();
	}

	List<Draft> toSave(@Nullable Clip clip) {
		return edited().filter(id -> clip != null && clip.animation().id().equals(id)).flatMap(this::changes).toList();
	}
}
