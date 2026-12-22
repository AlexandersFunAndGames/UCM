package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class Drafts {
	private record Source(ResourceLocation file, String name, Animation animation) {
	}

	final Saving saving = new Saving();
	private final Map<ResourceLocation, Clip> clips = new HashMap<>();
	private final Map<ResourceLocation, Attack> attacks = new HashMap<>();
	private final Map<ResourceLocation, WeaponDraft> weapons = new HashMap<>();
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
			else if (draft instanceof WeaponDraft open) {
				open.moves(this::allMoves);
				weapons.put(open.file(), open);
			}
		}
		EditorClient.DRAFTS.clear();
	}

	boolean outdated() {
		return files != ClientAnimations.files() || moves != ClientMoves.moves();
	}

	void reload() {
		files = ClientAnimations.files();
		moves = ClientMoves.moves();
		clips.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(json(open.file(), open.name())));
		attacks.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		weapons.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		weapons.values().forEach(open -> open.moves(this::allMoves));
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
			if (isTheirs(open.animation()) || bones.containsAll(keyed) && (open.file().equals(own) || !keyed.isEmpty() || own == null && attacks.values().stream().anyMatch(attack -> attack.plays(id)))) fitting.add(id);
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

	Collection<Weapon> weapons() {
		Map<ResourceLocation, Weapon> all = new TreeMap<>();
		moves.weapons().forEach(weapon -> all.put(weapon.id(), weapon));
		weapons.values().stream().map(WeaponDraft::weapon).filter(Objects::nonNull).forEach(weapon -> all.put(weapon.id(), weapon));
		return all.values();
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

	Component moveName(ResourceLocation id) {
		Attack open = attacks.get(id.withPrefix(Moves.MOVES));
		Move move = open == null ? moves.move(id) : open.move();
		return move == null ? Component.literal(Move.readable(id)) : move.title();
	}

	Attack attack(ResourceLocation move) {
		return attacks.computeIfAbsent(move.withPrefix(Moves.MOVES), file -> new Attack(file, moves.files().get(file).getAsJsonObject()));
	}

	@Nullable
	Attack makeAttack(String name) {
		ResourceLocation file = Constants.id(Moves.MOVES + name), animation = Constants.id(name);
		if (has(file) || canOpen(animation)) return null;
		clips.put(animation, Clip.empty(Constants.id("animations/" + name), "animation." + name));
		Attack made = Attack.empty(file, animation);
		attacks.put(file, made);
		return made;
	}

	void drop(Attack made) {
		attacks.remove(made.file());
		clips.remove(made.move().phases().getFirst().animation());
	}

	void drop(WeaponDraft made) {
		weapons.remove(made.file());
	}

	@Nullable
	Component copy(Attack from, String name) {
		Attack made = from.copy(name, this::canOpen);
		if (has(made.file())) return Component.translatable("ucm.animator.new.taken", name);
		Map<ResourceLocation, ResourceLocation> copies = new HashMap<>();
		for (int i = 0; i < made.move().phases().size(); i++) {
			Move.Phase old = from.move().phases().get(i), copy = made.move().phases().get(i);
			if (!Objects.equals(old.animation(), copy.animation())) copies.put(old.animation(), copy.animation());
			if (!Objects.equals(old.firstPerson(), copy.firstPerson())) copies.put(old.firstPerson(), copy.firstPerson());
		}
		Map<ResourceLocation, ResourceLocation> claimed = new HashMap<>();
		for (Map.Entry<ResourceLocation, ResourceLocation> copy : copies.entrySet()) {
			if (canOpen(copy.getValue())) return Component.translatable("ucm.animator.new.taken", copy.getValue().toString());
			ResourceLocation other = claimed.putIfAbsent(copy.getValue(), copy.getKey());
			if (other != null) return Component.translatable("ucm.animator.copy.clash", other.toString(), copy.getKey().toString(), copy.getValue().toString());
		}
		copies.forEach((old, id) -> {
			Clip original = clip(old);
			clips.put(id, original.copy(original.file(), "animation." + id.getPath()));
		});
		attacks.put(made.file(), made);
		return null;
	}

	@Nullable
	Draft newest(@Nullable Attack attack, @Nullable Draft open, Predicate<Draft> can) {
		if (attack == null) return open;
		Draft weapon = weapons.values().stream().filter(can).max(Comparator.comparingInt(Draft::changed)).orElse(null);
		return weapon != null && (open == null || !can.test(open) || weapon.changed() > open.changed()) ? weapon : open;
	}

	int weaponCount() {
		return weapons.size();
	}

	WeaponDraft weapon(ResourceLocation file) {
		return weapons.computeIfAbsent(file, f -> new WeaponDraft(f, moves.files().get(f).getAsJsonObject(), this::allMoves));
	}

	@Nullable
	WeaponDraft makeWeapon(String name, ResourceLocation item, ResourceLocation attack) {
		ResourceLocation file = Constants.id(Moves.WEAPONS + name);
		if (has(file)) return null;
		WeaponDraft made = WeaponDraft.empty(file, item, attack, this::allMoves);
		weapons.put(file, made);
		return made;
	}

	boolean has(ResourceLocation file) {
		return moves.files().containsKey(file) || attacks.containsKey(file) || weapons.containsKey(file);
	}

	Map<ResourceLocation, Move> allMoves() {
		Map<ResourceLocation, Move> all = new HashMap<>(moves.moves());
		attacks.values().forEach(open -> all.put(open.move().id(), open.move()));
		return all;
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
			.or(() -> entries.stream().filter(entry -> entry.plays(old) && Objects.equals(entry.weapon(), old.weapon())).findFirst())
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
		return (open != null ? open.move() : moves.move(entry.move())).phases().stream().filter(phase -> entry.phase() == null || entry.id().equals(phase.played())).anyMatch(phase -> dirty(phase.animation()) || dirty(phase.firstPerson()));
	}

	private boolean dirty(@Nullable ResourceLocation id) {
		return clips.containsKey(id) && clips.get(id).dirty();
	}

	List<Draft> unsaved() {
		return Stream.of(clips.values(), attacks.values(), weapons.values()).<Draft>flatMap(Collection::stream).filter(draft -> draft.dirty() && !isUnused(draft)).toList();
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
		weapons.clear();
	}
}
