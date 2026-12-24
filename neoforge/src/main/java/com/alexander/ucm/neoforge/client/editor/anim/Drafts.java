package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.WeaponParser;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorRowsPayload;
import com.alexander.ucm.neoforge.EditorSectionPayload;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.editor.PackPicker;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

final class Drafts {
	private record Source(ResourceLocation file, String name, Animation animation) {
	}

	final Saving saving = new Saving(this);
	private final Map<ResourceLocation, Clip> clips = new HashMap<>();
	private final Map<ResourceLocation, Rows> rows = new HashMap<>();
	private final Map<ResourceLocation, JsonObject> sections = new HashMap<>();
	private final Map<ResourceLocation, List<LoadError>> errors = new HashMap<>();
	private final Set<ResourceLocation> asked = new HashSet<>();
	private final Map<Clip, Clip> waiting = new HashMap<>();
	private final Map<ResourceLocation, Attack> attacks = new HashMap<>();
	private final Map<ResourceLocation, WeaponDraft> weapons = new HashMap<>();
	private Map<ResourceLocation, JsonElement> files = Map.of();
	private Map<ResourceLocation, Source> sources = Map.of();
	private List<ResourceLocation> animations = List.of();
	private final Map<ResourceLocation, Original> originals = new TreeMap<>();
	private Map<Original, Supplier<JsonObject>> originalJson = Map.of();
	private final Map<ResourceLocation, Native> natives = new HashMap<>();
	private Moves moves = Moves.EMPTY;
	private Collection<Weapon> laid = List.of();
	private Moves opened = Moves.EMPTY;
	@Nullable
	private List<Object> laidFrom;
	@Nullable
	private Clip removed;
	@Nullable
	private Rows removedRows;
	private final Deque<WeaponDraft> dropped = new ArrayDeque<>();
	private int droppedAt;

	Drafts() {
		for (Draft draft : EditorClient.DRAFTS) {
			if (draft instanceof Clip open) clips.put(open.animation().id(), open);
			else if (draft instanceof Rows open) rows.put(open.animation(), open);
			else if (draft instanceof Attack open) attacks.put(open.file(), open);
			else if (draft instanceof WeaponDraft open) {
				open.moves(this::allMoves, this::weaponFiles, moves.ops());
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
		rows.values().removeIf(open -> canDrop(open) && !isNew(open.animation()) && json(open.file(), open.name()) == null);
		sections.clear();
		errors.clear();
		asked.clear();
		waiting.values().forEach(from -> ask(from.file()));
		attacks.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		weapons.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		weapons.values().forEach(open -> open.moves(this::allMoves, this::weaponFiles, moves.ops()));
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
			if (isTheirs(source.animation) || bones.containsAll(keyed) && (own == null || isFor(source.file, own) || !keyed.isEmpty())) fitting.add(id);
		});
		clips.forEach((id, open) -> {
			Set<String> keyed = open.animation().bones().keySet();
			if (sources.containsKey(id) || open.isVersion()) return;
			if (isTheirs(open.animation()) || bones.containsAll(keyed) && (isFor(open.file(), own) || !keyed.isEmpty() || own == null && attacks.values().stream().anyMatch(attack -> attack.plays(id)))) fitting.add(id);
		});
		animations = List.copyOf(fitting);
	}

	private static boolean isFor(ResourceLocation file, @Nullable ResourceLocation own) {
		return own != null && own.getPath().equals(file.getPath());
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
		List<Object> from = List.of(moves, Draft.edits(), weapons.size());
		if (from.equals(laidFrom)) return laid;
		laidFrom = from;
		Map<ResourceLocation, Weapon> all = new TreeMap<>();
		Map<ResourceLocation, JsonElement> files = weaponFiles();
		Map<ResourceLocation, Move> open = allMoves();
		moves.weapons().forEach(weapon -> all.put(weapon.id(), weapon));
		files.forEach((file, json) -> {
			if (!file.getPath().startsWith(Moves.WEAPONS) || Collections.disjoint(chain(file).keySet(), weapons.keySet())) return;
			Weapon weapon = WeaponParser.parse(file, json, open, files, moves.ops(), new ArrayList<>());
			if (weapon != null) all.put(weapon.id(), weapon);
		});
		opened = moves.with(all.values());
		return laid = all.values();
	}

	Moves open() {
		weapons();
		return opened;
	}

	@Nullable
	Weapon find(ItemStack held) {
		return open().weapon(held, ItemStack.EMPTY);
	}

	@Nullable
	Weapon group(ItemStack held) {
		Weapon weapon = find(held);
		if (weapon == null) return null;
		Weapon.Items items = weapon.items();
		boolean one = items.tags().isEmpty() && items.special().stream().allMatch(each -> each.of().tags().isEmpty()) && items.ids().size() + items.special().size() + items.missing().size() == 1;
		return one && (items.ids().isEmpty() || WeaponDraft.entry(held).isJsonPrimitive()) ? null : weapon;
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

	void fileGone(ResourceLocation file) {
		rows.values().stream().filter(open -> open.file().equals(file) && clips.containsKey(open.animation()) && clips.get(open.animation()).dirty()).forEach(open -> open.saved(new JsonObject()));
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
		if (!answer.refused().isEmpty()) return true;
		asked.remove(file);
		sections.put(file, JsonParser.parseString(answer.json()).getAsJsonObject());
		errors.put(file, answer.errors());
		rows.values().removeIf(open -> open.file().equals(file) && canDrop(open) && !open.json().equals(section(file, open.name())));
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

	Clip copy(Clip from) {
		String name = from.name() + ".first_person";
		Clip made = from.copy(name);
		for (int i = 2; shown(made.animation().id()) != null; i++) made = from.copy(name + i);
		clips.put(made.animation().id(), made);
		copyRows(from, made);
		return made;
	}

	@Nullable
	Clip make(ResourceLocation file, String name) {
		return add(Clip.emptyForMob(file, "animation." + name));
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
		dropped.clear();
		return made;
	}

	@Nullable
	ResourceLocation rival(Animation copy) {
		return Stream.concat(sources.values().stream().map(Source::animation), clips.values().stream().map(Clip::animation))
			.filter(other -> other.replaces() && other.copyOf().equals(copy.copyOf()) && !other.id().equals(copy.id())).map(Animation::id).findFirst().orElse(null);
	}

	boolean canRemove(@Nullable Clip open, @Nullable ResourceLocation file) {
		return open != null && open.isNew() && !open.isVersion() && !open.canUndo() && !saving.has(open) && isFor(open.file(), file)
			&& !waiting.containsKey(open) && (rows(open) == null || !rows(open).canUndo())
			&& attacks.values().stream().noneMatch(attack -> attack.plays(open.animation().id()));
	}

	void remove(Clip open) {
		clips.remove(open.animation().id());
		removedRows = rows.remove(open.animation().id());
		removed = open;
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
		ResourceLocation file = inPack(Moves.MOVES + name), animation = inPack(name);
		if (has(file) || canOpen(animation)) return null;
		clips.put(animation, Clip.empty(inPack("animations/" + name), "animation." + name));
		Attack made = Attack.empty(file, animation);
		attacks.put(file, made);
		return made;
	}

	void drop(Attack made) {
		attacks.remove(made.file());
		clips.remove(made.move().phases().getFirst().animation());
		rows.remove(made.move().phases().getFirst().animation());
	}

	private boolean canRemove(WeaponDraft open) {
		return open.isNew() && !open.canUndo() && !saving.has(open) && weapons.values().stream().noneMatch(other -> open.file().equals(other.parent()));
	}

	@Nullable
	WeaponDraft removable(Draft last) {
		return weapons.values().stream().filter(this::canRemove).max(Comparator.comparingInt(WeaponDraft::made))
			.filter(made -> last.undoAt() < made.made()).orElse(null);
	}

	void remove(WeaponDraft made) {
		if (droppedAt != Draft.fresh()) dropped.clear();
		droppedAt = Draft.fresh();
		weapons.remove(made.file());
		made.remade();
		dropped.push(made);
	}

	boolean canPutBack(@Nullable Draft last) {
		WeaponDraft made = dropped.peek();
		return made != null && droppedAt == Draft.fresh() && !has(made.file()) && (last == null || last.redoAt() < made.made());
	}

	WeaponDraft putBackWeapon() {
		WeaponDraft made = dropped.pop();
		weapons.put(made.file(), made);
		made.remade();
		return made;
	}

	void drop(WeaponDraft made) {
		weapons.remove(made.file());
	}

	@Nullable
	Component copy(Attack from, String name) {
		Attack made = from.copy(inPack(name), this::canOpen);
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
			Clip original = clip(old), copy = original.copy(inPack(original.file().getPath()), "animation." + id.getPath());
			clips.put(id, copy);
			copyRows(original, copy);
		});
		attacks.put(made.file(), made);
		dropped.clear();
		return null;
	}

	@Nullable
	Draft newest(@Nullable Attack attack, @Nullable Draft open, ToIntFunction<Draft> step) {
		if (attack == null) return open;
		Draft weapon = weapons.values().stream().max(Comparator.comparingInt(step)).orElse(null);
		return weapon != null && step.applyAsInt(weapon) > (open == null ? 0 : step.applyAsInt(open)) ? weapon : open;
	}

	int weaponCount() {
		return weapons.size();
	}

	WeaponDraft weapon(ResourceLocation file) {
		return weapons.computeIfAbsent(file, f -> new WeaponDraft(f, moves.files().get(f).getAsJsonObject(), this::allMoves, this::weaponFiles, moves.ops()));
	}

	WeaponDraft makeWeapon(ItemStack item, ResourceLocation attack) {
		return add(WeaponDraft.empty(fileFor(item), WeaponDraft.entry(item), attack, this::allMoves, this::weaponFiles, moves.ops()));
	}

	WeaponDraft makeVersion(Weapon parent, ItemStack item) {
		JsonArray items = new JsonArray();
		items.add(WeaponDraft.entry(item));
		return add(WeaponDraft.version(fileFor(item), parent.id(), "items", items, this::allMoves, this::weaponFiles, moves.ops()));
	}

	WeaponDraft makeDual(WeaponDraft of) {
		ResourceLocation parent = of.weapon().id();
		return add(WeaponDraft.version(fileFor(parent.getPath() + "_dual"), parent, "offhand", of.items("items"), this::allMoves, this::weaponFiles, moves.ops()));
	}

	boolean hasDual(ResourceLocation weapon) {
		return weaponFiles().values().stream().anyMatch(json -> weapon.equals(WeaponParser.parentFile(json)) && json.getAsJsonObject().has("offhand"));
	}

	private WeaponDraft add(WeaponDraft made) {
		weapons.put(made.file(), made);
		dropped.clear();
		return made;
	}

	private ResourceLocation fileFor(ItemStack item) {
		return fileFor(BuiltInRegistries.ITEM.getKey(item.getItem()).getPath().replace('/', '_'));
	}

	private ResourceLocation fileFor(String name) {
		ResourceLocation file = inPack(Moves.WEAPONS + name);
		for (int i = 2; has(file); i++) file = inPack(Moves.WEAPONS + name + "_" + i);
		return file;
	}

	static ResourceLocation inPack(String path) {
		return ResourceLocation.fromNamespaceAndPath(PackPicker.namespace(), path);
	}

	boolean has(ResourceLocation file) {
		return moves.files().containsKey(file) || attacks.containsKey(file) || weapons.containsKey(file);
	}

	private Map<ResourceLocation, JsonElement> weaponFiles() {
		Map<ResourceLocation, JsonElement> all = new HashMap<>(moves.files());
		weapons.values().forEach(open -> all.put(open.file(), open.json()));
		return all;
	}

	Map<ResourceLocation, JsonElement> chain(ResourceLocation weapon) {
		Map<ResourceLocation, JsonElement> chain = new LinkedHashMap<>();
		for (ResourceLocation at = weapon; at != null && !chain.containsKey(at); at = WeaponParser.parentFile(chain.get(at))) {
			chain.put(at, weapons.containsKey(at) ? weapons.get(at).json() : moves.files().get(at));
		}
		return chain;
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
		return clips.containsKey(id) && clips.get(id).dirty() || rows.containsKey(id) && rows.get(id).dirty();
	}

	private Stream<ResourceLocation> edited() {
		return Stream.concat(clips.keySet().stream(), rows.keySet().stream()).distinct();
	}

	private Stream<Draft> changes(ResourceLocation id) {
		Clip open = clips.get(id);
		if (open != null && isUnused(open)) return Stream.empty();
		return Stream.of(open, rows.get(id)).filter(draft -> draft != null && draft.dirty());
	}

	List<Draft> unsaved() {
		List<WeaponDraft> parentsFirst = weapons.values().stream().sorted(Comparator.comparingInt(open -> chain(open.file()).size())).toList();
		Stream<Draft> others = Stream.of(attacks.values(), parentsFirst).<Draft>flatMap(Collection::stream).filter(Draft::dirty);
		return Stream.concat(edited().flatMap(this::changes), others).toList();
	}

	List<String> unsavedNames() {
		return unsaved().stream().map(draft -> draft instanceof Clip open ? open.animation().id().getPath() : draft instanceof Rows open ? open.animation().getPath() : draft.file().getPath()).distinct().toList();
	}

	private boolean isUnused(Clip open) {
		return open.isNew() && open.isVersion() && attacks.values().stream().noneMatch(other -> other.plays(open.animation().id()));
	}

	List<Draft> toSave(@Nullable Clip clip, @Nullable Attack attack) {
		Stream<ResourceLocation> played = edited().filter(id -> attack != null && attack.plays(id) || clip != null && clip.animation().id().equals(id));
		return Stream.concat(played.flatMap(this::changes), Stream.ofNullable(attack).filter(Draft::dirty)).toList();
	}
}
