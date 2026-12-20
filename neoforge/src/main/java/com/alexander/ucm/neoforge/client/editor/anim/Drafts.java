package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class Drafts {
	private record Source(ResourceLocation file, String name, Animation animation) {
	}

	final Saving saving = new Saving();
	private final Map<ResourceLocation, Clip> clips = new HashMap<>();
	private final Map<ResourceLocation, Attack> attacks = new HashMap<>();
	private Map<ResourceLocation, JsonElement> files = Map.of();
	private Map<ResourceLocation, Source> sources = Map.of();
	private List<ResourceLocation> animations = List.of();
	private final Map<ResourceLocation, Original> originals = new TreeMap<>();
	private Map<Original, Supplier<JsonObject>> originalJson = Map.of();
	private final Map<ResourceLocation, Native> natives = new HashMap<>();
	private Moves moves = Moves.EMPTY;
	@Nullable
	private Clip removed;

	Drafts() {
		for (Draft draft : EditorClient.DRAFTS) {
			if (draft instanceof Clip open) clips.put(open.animation().id(), open);
			else if (draft instanceof Attack open) attacks.put(open.file(), open);
		}
		EditorClient.DRAFTS.clear();
	}

	boolean outdated() {
		return files != ClientAnimations.files() || moves != ClientMoves.moves();
	}

	void reload() {
		files = ClientAnimations.files();
		moves = ClientMoves.moves();
		saving.reloaded();
		clips.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(json(open.file(), open.name())));
		attacks.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		sources = new TreeMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			if (!(json instanceof JsonObject object) || !(object.get("animations") instanceof JsonObject list)) return;
			for (String name : list.keySet()) {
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
			if (isTheirs(source.animation) || bones.containsAll(keyed) && (own == null || own.equals(source.file) || !keyed.isEmpty())) fitting.add(id);
		});
		clips.forEach((id, open) -> {
			Set<String> keyed = open.animation().bones().keySet();
			if (sources.containsKey(id) || open.isVersion()) return;
			if (isTheirs(open.animation()) || bones.containsAll(keyed) && (open.file().equals(own) || !keyed.isEmpty())) fitting.add(id);
		});
		animations = List.copyOf(fitting);
	}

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
		return Stream.concat(sources.values().stream().map(Source::file), clips.values().stream().map(Draft::file)).anyMatch(file -> file.getPath().equals(path));
	}

	@Nullable
	private JsonElement json(ResourceLocation file, String name) {
		return files.get(file) instanceof JsonObject object && object.get("animations") instanceof JsonObject list ? list.get(name) : null;
	}

	Moves moves() {
		return moves;
	}

	List<ResourceLocation> animations() {
		return animations;
	}

	boolean canOpen(ResourceLocation id) {
		return sources.containsKey(id) || clips.containsKey(id);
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

	Clip copy(Clip from) {
		String name = from.name() + ".first_person";
		Clip made = from.copy(name);
		for (int i = 2; shown(made.animation().id()) != null; i++) made = from.copy(name + i);
		clips.put(made.animation().id(), made);
		return made;
	}

	@Nullable
	Clip make(ResourceLocation file, String name) {
		return add(Clip.empty(file, "animation." + name));
	}

	@Nullable
	Clip copy(Clip original, ResourceLocation file, String name) {
		return add(original.copy(file, "animation." + name));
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
		return Stream.concat(sources.values().stream().map(Source::animation), clips.values().stream().map(Clip::animation))
			.filter(other -> other.replaces() && other.copyOf().equals(copy.copyOf()) && !other.id().equals(copy.id())).map(Animation::id).findFirst().orElse(null);
	}

	boolean canRemove(@Nullable Clip open, @Nullable ResourceLocation file) {
		return open != null && open.isNew() && !open.isVersion() && !open.canUndo() && open.file().equals(file)
			&& attacks.values().stream().noneMatch(attack -> attack.plays(open.animation().id()));
	}

	void remove(Clip open) {
		clips.remove(open.animation().id());
		removed = open;
	}

	boolean canPutBack(@Nullable ResourceLocation file) {
		return removed != null && removed.file().equals(file) && !canOpen(removed.animation().id());
	}

	Clip putBack() {
		Clip open = removed;
		clips.put(open.animation().id(), open);
		removed = null;
		return open;
	}

	Move move(Move saved) {
		Attack open = attacks.get(saved.id().withPrefix(Moves.MOVES));
		return open == null ? saved : open.move();
	}

	Attack attack(ResourceLocation move) {
		return attacks.computeIfAbsent(move.withPrefix(Moves.MOVES), file -> new Attack(file, moves.files().get(file).getAsJsonObject()));
	}

	@Nullable
	Animation shown(ResourceLocation id) {
		Clip open = originals.containsKey(id) ? original(id).clip() : clips.get(id);
		return open == null ? ClientAnimations.animation(id) : open.animation();
	}

	@Nullable
	Entry find(List<Entry> entries, Entry old) {
		if (entries.contains(old)) return old;
		return entries.stream().filter(entry -> entry.samePart(old)).findFirst()
			.or(() -> entries.stream().filter(entry -> entry.plays(old)).findFirst())
			.or(() -> Optional.of(old).filter(this::onlyHere))
			.or(() -> entries.stream().filter(entry -> old.move() != null && old.move().equals(entry.move())).findFirst())
			.or(() -> entries.stream().filter(entry -> entry.id().equals(old.id())).findFirst()).orElse(null);
	}

	private boolean onlyHere(Entry entry) {
		Attack open = entry.move() == null ? null : attacks.get(entry.move().withPrefix(Moves.MOVES));
		return open != null && open.dirty() && open.plays(entry.id()) && canOpen(entry.id());
	}

	boolean unsaved(Entry entry) {
		if (entry.goal() != null && entry.phase() == null) return entry.goal().phases().stream().flatMap(phase -> phase.animations().stream()).anyMatch(this::dirty);
		if (entry.move() == null) return dirty(entry.id());
		Attack open = attacks.get(entry.move().withPrefix(Moves.MOVES));
		if (entry.phase() == null && open != null && open.dirty()) return true;
		return move(moves.move(entry.move())).phases().stream().filter(phase -> entry.phase() == null || entry.id().equals(phase.played())).anyMatch(phase -> dirty(phase.animation()) || dirty(phase.firstPerson()));
	}

	private boolean dirty(@Nullable ResourceLocation id) {
		return clips.containsKey(id) && clips.get(id).dirty();
	}

	List<Draft> unsaved() {
		return Stream.concat(clips.values().stream(), attacks.values().stream()).filter(draft -> draft.dirty() && !isUnused(draft)).toList();
	}

	List<String> unsavedNames() {
		return unsaved().stream().map(draft -> draft instanceof Clip open ? open.animation().id().getPath() : draft.file().getPath()).toList();
	}

	private boolean isUnused(Draft draft) {
		return draft instanceof Clip open && open.isNew() && open.isVersion() && attacks.values().stream().noneMatch(other -> other.plays(open.animation().id()));
	}

	List<Draft> toSave(@Nullable Clip clip, @Nullable Attack attack) {
		Stream<Clip> played = clips.values().stream().filter(open -> attack != null && attack.plays(open.animation().id()));
		return Stream.concat(played, Stream.of(clip, attack).filter(Objects::nonNull)).distinct().filter(draft -> draft.dirty() && !isUnused(draft)).toList();
	}

	void clear() {
		clips.clear();
		attacks.clear();
	}
}
