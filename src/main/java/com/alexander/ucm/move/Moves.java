package com.alexander.ucm.move;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

public final class Moves {
	public static final String MOVES = "moves/";
	public static final String WEAPONS = "weapons/";
	public static final Moves EMPTY = new Moves(Map.of(), List.of(), Map.of());
	private static final Set<String> WEAPON_KEYS = Set.of("items", "offhand", "two_handed", "parent", "priority", "attacks", "sprint", "jump", "air", "sneak", "combo_reset", "keys", "reach", "branches");
	private static final Set<String> ITEM_KEYS = Set.of("item", "components");
	private static final Set<String> OPTIONAL_LISTS = Set.of("sprint", "jump", "air", "sneak", "branches");
	private static final Set<String> MOVE_KEYS = Set.of("name", "phases", "cooldown", "length", "early_clicks");
	private static final Set<String> PHASE_KEYS = Set.of("name", "duration", "animation", "first_person", "movement", "hit", "combo", "carry", "land", "hit_again", "scripts", "sound", "branches");
	private static final Set<String> BRANCH_KEYS = Set.of("on", "move", "stop", "after", "before", "if");
	private static final Set<String> IF_KEYS = Set.of("ground", "sprinting", "sneaking", "falling", "held", "recent_hits", "within");
	private static final Set<String> SOUND_KEYS = Set.of("id", "volume", "pitch");
	private static final Set<String> MOVEMENT_KEYS = Set.of("impulse", "keys", "reset", "relative", "input", "turn");
	private static final Set<String> SPOT_KEYS = Set.of("to", "easing");
	private static final Set<String> HIT_KEYS = Set.of("shape", "hand", "range", "angle", "size", "damage", "cleave", "knockback", "hitstun", "ignore_iframes", "crit", "offset", "yaw", "keys", "interrupt", "start", "end", "from", "to", "sound", "particle", "freeze", "shake",
		"speed", "width", "pierce", "returns", "spin", "tilt");
	private static final Set<String> INTERRUPT_KEYS = Set.of("damage", "hitstun", "sound", "particle", "freeze", "shake");
	private static final Move.Sound INTERRUPT_SOUND = new Move.Sound(Holder.direct(SoundEvent.createVariableRangeEvent(ResourceLocation.withDefaultNamespace("item.shield.break"))), 1, 1);
	private static final ResourceLocation INTERRUPT_PARTICLE = ResourceLocation.withDefaultNamespace("enchanted_hit");
	private static final Set<String> AREA_KEYS = Set.of("range", "angle", "size", "offset", "yaw");
	private static final Set<String> SCRIPT_KEYS = Set.of("start", "tick", "hit");
	private static final Set<String> KEY_NAMES = Set.of("1", "2", "3", "4");
	public static final int MAX_TICKS = 72000;
	private static final float MAX_RANGE = 64;
	private static final float MAX_IMPULSE = 4;
	private static final float MAX_DAMAGE = 100;
	private static final Comparator<Weapon> FIRST = Comparator.comparingInt(Weapon::priority).reversed().thenComparing(weapon -> weapon.offhand() == null);
	private static final Set<ResourceLocation> SHADOWED = ConcurrentHashMap.newKeySet();
	public static Predicate<ItemStack> betterCombat = stack -> false;

	private final Map<ResourceLocation, Move> moves;
	private final List<Weapon> weapons;
	private final Map<ResourceLocation, JsonElement> files;
	private final Map<Item, List<Weapon>> byItem = new IdentityHashMap<>();
	private final Map<ResourceLocation, Failure> failures = new LinkedHashMap<>();
	private List<LoadError> ties = List.of();

	public static final class Failure {
		private final String first;
		private int count;

		private Failure(String first) {
			this.first = first;
		}

		public String first() {
			return first;
		}

		public int count() {
			return count;
		}
	}

	private Moves(Map<ResourceLocation, Move> moves, List<Weapon> weapons, Map<ResourceLocation, JsonElement> files) {
		this.moves = moves;
		this.weapons = weapons;
		this.files = files;
	}

	public Moves with(Collection<Weapon> others) {
		return new Moves(moves, others.stream().sorted(FIRST).toList(), files);
	}

	@Nullable
	public Move move(ResourceLocation id) {
		return moves.get(id);
	}

	public Map<ResourceLocation, Move> moves() {
		return moves;
	}

	public List<Weapon> weapons() {
		return weapons;
	}

	@Nullable
	public Weapon weapon(LivingEntity holder) {
		return weapon(Hits.held(holder, InteractionHand.MAIN_HAND), Hits.held(holder, InteractionHand.OFF_HAND));
	}

	@Nullable
	public Weapon weapon(ItemStack main, ItemStack off) {
		Weapon weapon = find(main, off);
		if (weapon == null || !betterCombat.test(main)) return weapon;
		if (SHADOWED.add(weapon.id())) Constants.LOGGER.warn("Skipping UCM weapon {} for {} and other Better Combat weapons, Better Combat handles them", weapon.file(), BuiltInRegistries.ITEM.getKey(main.getItem()));
		return null;
	}

	public boolean twoHanded(LivingEntity holder) {
		Weapon weapon = weapon(holder);
		return weapon != null && weapon.twoHanded();
	}

	@Nullable
	public Weapon find(ItemStack main, ItemStack off) {
		if (main.isEmpty()) return null;
		Weapon best = null;
		int most = -1;
		for (Weapon weapon : byItem(main)) {
			if (best != null && weapon.priority() < best.priority()) break;
			if (!weapon.matches(main) || !fits(weapon, off)) continue;
			int exact = weapon.exact(main, off);
			if (exact <= most) continue;
			best = weapon;
			most = exact;
		}
		return best;
	}

	public boolean fits(Weapon weapon, ItemStack off) {
		return weapon.offhand() == null || weapon.offhand().matches(off) && !twoHanded(off);
	}

	private boolean twoHanded(ItemStack stack) {
		Weapon weapon = find(stack, ItemStack.EMPTY);
		return weapon != null && weapon.twoHanded();
	}

	private List<Weapon> byItem(ItemStack stack) {
		return byItem.computeIfAbsent(stack.getItem(), item -> weapons.stream().filter(weapon -> weapon.items().lists(stack)).toList());
	}

	public void tagsChanged() {
		byItem.clear();
	}

	public Map<ResourceLocation, JsonElement> files() {
		return files;
	}

	public List<LoadError> ties() {
		return ties;
	}

	public Collection<LoadError> shadowed() {
		Map<ResourceLocation, LoadError> found = new LinkedHashMap<>();
		for (Item item : BuiltInRegistries.ITEM) {
			ItemStack stack = new ItemStack(item);
			for (Weapon weapon : byItem(stack)) {
				if (!betterCombat.test(stack)) break;
				String text = "skipped for " + BuiltInRegistries.ITEM.getKey(item) + " and other Better Combat weapons, Better Combat handles them";
				found.putIfAbsent(weapon.id(), new LoadError(weapon.file(), "", text));
				if (weapon.offhand() == null && weapon.items().plain(stack)) break;
			}
		}
		return found.values();
	}

	public void fail(ResourceLocation move, String message) {
		Failure failure = failures.computeIfAbsent(move, id -> new Failure(message));
		if (failure.count++ > 0) return;
		Constants.LOGGER.error("UCM move {} failed, further failures are only counted until the next reload: {}", move, message);
	}

	public Map<ResourceLocation, Failure> failures() {
		return failures;
	}

	// needs bound tags, so it runs on install instead of load
	public void checkTies() {
		tagsChanged();
		List<LoadError> found = new ArrayList<>();
		Map<Match, List<Weapon>> owners = new HashMap<>();
		Map<Weapon, Set<Match>> offhands = new IdentityHashMap<>();
		Set<Weapon> blamed = new HashSet<>();
		int priority = Integer.MIN_VALUE;
		for (Weapon weapon : weapons) {
			if (weapon.priority() != priority) {
				priority = weapon.priority();
				owners.clear();
			}
			Set<Match> offhand = weapon.offhand() == null ? null : resolve(weapon, "offhand", weapon.offhand(), found);
			offhands.put(weapon, offhand);
			for (Match match : resolve(weapon, "items", weapon.items(), found)) {
				List<Weapon> others = owners.computeIfAbsent(match, i -> new ArrayList<>());
				for (Weapon other : others) {
					if (overlap(offhand, offhands.get(other)) && blamed.add(other)) found.add(new LoadError(weapon.file(), "priority", "ties with " + other.file() + " for " + BuiltInRegistries.ITEM.getKey(match.item) + " at priority " + priority));
				}
				others.add(weapon);
			}
			blamed.clear();
		}
		ties = List.copyOf(found);
	}

	private record Match(Item item, DataComponentPatch components) {}

	private static boolean overlap(@Nullable Set<Match> a, @Nullable Set<Match> b) {
		return a == null || b == null ? a == b : !Collections.disjoint(a, b);
	}

	private Set<Match> resolve(Weapon weapon, String key, Weapon.Items list, List<LoadError> found) {
		boolean own = files.get(weapon.file()).getAsJsonObject().has(key);
		Set<Match> items = new HashSet<>();
		list.ids().forEach(item -> items.add(new Match(item, DataComponentPatch.EMPTY)));
		for (TagKey<Item> tag : list.tags()) {
			Optional<HolderSet.Named<Item>> holders = BuiltInRegistries.ITEM.getTag(tag);
			if (holders.isPresent()) holders.get().forEach(holder -> items.add(new Match(holder.value(), DataComponentPatch.EMPTY)));
			else if (own) found.add(new LoadError(weapon.file(), key, "unknown item tag '#" + tag.location() + "'"));
		}
		if (own) list.missing().forEach(id -> found.add(new LoadError(weapon.file(), key, "unknown item '" + id + "'")));
		list.special().forEach(each -> resolve(weapon, key, each.of(), found).forEach(match -> items.add(new Match(match.item, each.components()))));
		return items;
	}

	public static Moves load(Map<ResourceLocation, JsonElement> files, Predicate<ResourceLocation> animations, Function<ResourceLocation, Map<String, ValueType>> functions, List<LoadError> errors) {
		Map<ResourceLocation, Move> moves = new HashMap<>();
		Map<ResourceLocation, JsonElement> loaded = new HashMap<>();
		Map<ResourceLocation, JsonElement> weaponFiles = new TreeMap<>();
		files.forEach((file, json) -> {
			if (file.getPath().startsWith(WEAPONS)) {
				weaponFiles.put(file, json);
				return;
			}
			Move move = move(file, json, animations, functions, errors);
			if (move == null) return;
			moves.put(move.id(), move);
			loaded.put(file, json);
		});
		boolean dropped = true;
		while (dropped) {
			dropped = false;
			for (Iterator<Move> it = moves.values().iterator(); it.hasNext(); ) {
				Move move = it.next();
				Parser parser = new Parser(move.id().withPrefix(MOVES), errors);
				for (int i = 0; i < move.phases().size(); i++) targets(move.phases().get(i).branches(), "phases[" + i + "].", moves, files.keySet(), parser);
				if (!parser.failed()) continue;
				it.remove();
				loaded.remove(move.id().withPrefix(MOVES));
				dropped = true;
			}
		}
		List<Weapon> weapons = new ArrayList<>();
		weaponFiles.forEach((file, json) -> {
			Weapon weapon = parseWeapon(file, json, moves, files, errors);
			if (weapon == null) return;
			weapons.add(weapon);
			loaded.put(file, json);
		});
		weapons.sort(FIRST);
		return new Moves(Map.copyOf(moves), List.copyOf(weapons), Map.copyOf(loaded));
	}

	@Nullable
	public static Move parse(ResourceLocation file, JsonElement json) {
		return parse(file, json, new ArrayList<>());
	}

	@Nullable
	public static Move parse(ResourceLocation file, JsonElement json, List<LoadError> errors) {
		return move(file, json, id -> true, id -> Map.of(), errors);
	}

	@Nullable
	public static Weapon parseWeapon(ResourceLocation file, JsonElement json, Map<ResourceLocation, Move> moves, Map<ResourceLocation, JsonElement> files, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		if (object.has("parent")) object = inherit(file, object, moves, files, parser);
		return object == null ? null : build(file, object, moves, files.keySet(), parser);
	}

	@Nullable
	private static JsonObject inherit(ResourceLocation file, JsonObject object, Map<ResourceLocation, Move> moves, Map<ResourceLocation, JsonElement> files, Parser parser) {
		ResourceLocation id = id(object.get("parent"), "parent", parser);
		if (id == null) return null;
		ResourceLocation parent = id.withPrefix(WEAPONS);
		Set<ResourceLocation> seen = new HashSet<>(Set.of(file));
		for (ResourceLocation at = parent; at != null; at = parentFile(files.get(at))) {
			if (!seen.add(at)) return parser.fail("parent", at.equals(file) ? "loops back to this weapon" : id + " failed to load");
		}
		if (!files.containsKey(parent)) return parser.fail("parent", "unknown weapon '" + id + "'");

		Parser theirs = new Parser(parent, new ArrayList<>());
		JsonObject base = files.get(parent) instanceof JsonObject found ? found : null;
		if (base != null && base.has("parent")) base = inherit(parent, base, moves, files, theirs);
		Weapon built = base == null ? null : build(parent, base, moves, files.keySet(), theirs);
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
		return id == null ? null : id.withPrefix(WEAPONS);
	}

	@Nullable
	public static String breaks(ResourceLocation weapon, Map<ResourceLocation, Move> moves, Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, JsonElement> changed) {
		for (ResourceLocation file : new TreeSet<>(files.keySet())) {
			if (!isUnder(file, weapon, changed) || parseWeapon(file, files.get(file), moves, files, new ArrayList<>()) == null) continue;
			List<LoadError> errors = new ArrayList<>();
			if (parseWeapon(file, changed.get(file), moves, changed, errors) == null) return file.withPath(file.getPath().substring(WEAPONS.length())) + " wouldn't load: " + errors.getFirst().message();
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
	private static Weapon build(ResourceLocation file, JsonObject object, Map<ResourceLocation, Move> moves, Set<ResourceLocation> files, Parser parser) {
		unknownKeys(object, WEAPON_KEYS, "", parser);

		Weapon.Items items = items(object, "items", parser);
		Weapon.Items offhand = object.has("offhand") ? items(object, "offhand", parser) : null;
		boolean twoHanded = flag(object, "two_handed", false, "", parser);
		if (twoHanded && object.has("offhand")) parser.fail("two_handed", "use two_handed or offhand, not both");

		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
		else if (object.has("priority")) parser.fail("priority", "expected a whole number");

		if (!object.has("attacks")) parser.fail("attacks", "missing \"attacks\"");
		List<Move> attacks = combo(object, "attacks", moves, files, parser);
		List<Move> sprint = combo(object, "sprint", moves, files, parser);
		List<Move> jump = combo(object, "jump", moves, files, parser);
		List<Move> air = combo(object, "air", moves, files, parser);
		List<Move> sneak = combo(object, "sneak", moves, files, parser);
		Map<Integer, Move> keys = keys(object, moves, files, parser);
		int comboReset = whole(object, "combo_reset", 10, MAX_TICKS, "", parser);
		float reach = number(object, "reach", 0, MAX_RANGE, "", parser);
		List<Move.Branch> branches = branches(object, "", true, parser);
		if (!parser.failed()) targets(branches, "", moves, files, parser);
		return parser.failed() ? null : new Weapon(file.withPath(file.getPath().substring(WEAPONS.length())), items, offhand, twoHanded, priority, attacks, sprint, jump, air, sneak, keys,
			comboReset, reach, branches);
	}

	private static Weapon.Items items(JsonObject object, String key, Parser parser) {
		if (!(object.get(key) instanceof JsonArray list) || list.isEmpty()) return parser.fail(key, object.has(key) ? "expected a list of item ids or tags" : "missing \"" + key + "\"");
		Set<Item> items = new LinkedHashSet<>();
		List<TagKey<Item>> tags = new ArrayList<>();
		List<Weapon.Special> special = new ArrayList<>();
		List<ResourceLocation> missing = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			String path = key + "[" + i + "]";
			Weapon.Items item = list.get(i) instanceof JsonObject exact ? special(exact, path, parser) : item(list.get(i), path, parser);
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
	private static Weapon.Items special(JsonObject object, String path, Parser parser) {
		unknownKeys(object, ITEM_KEYS, path + ".", parser);
		Weapon.Items of = item(object.get("item"), path + ".item", parser);
		if (of == null || !of.missing().isEmpty()) return of;
		if (!(object.get("components") instanceof JsonObject wanted) || wanted.isEmpty()) return parser.fail(path + ".components", "expected components, like {\"minecraft:custom_model_data\": 7}");
		DataResult<DataComponentPatch> components = DataComponentPatch.CODEC.parse(JsonOps.INSTANCE, wanted);
		if (components.isError()) return parser.fail(path + ".components", components.error().get().message());
		return new Weapon.Items(Set.of(), List.of(), List.of(new Weapon.Special(of, components.getOrThrow())), List.of());
	}

	private static void targets(List<Move.Branch> branches, String at, Map<ResourceLocation, Move> moves, Set<ResourceLocation> files, Parser parser) {
		for (int i = 0; i < branches.size(); i++) {
			ResourceLocation id = branches.get(i).move();
			if (id == null || moves.containsKey(id)) continue;
			parser.fail(at + "branches[" + i + "].move", files.contains(id.withPrefix(MOVES)) ? "uses move " + id + ", which failed to load" : "unknown move '" + id + "'");
		}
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
		return parser.fail(path, files.contains(id.withPrefix(MOVES)) ? "uses move " + id + ", which failed to load" : "unknown move '" + id + "'");
	}

	@Nullable
	private static Move move(ResourceLocation file, JsonElement json, Predicate<ResourceLocation> animations, Function<ResourceLocation, Map<String, ValueType>> functions, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		unknownKeys(object, MOVE_KEYS, "", parser);

		int cooldown = whole(object, "cooldown", 0, MAX_TICKS, "", parser);
		boolean earlyClicks = flag(object, "early_clicks", false, "", parser);
		Component name = object.has("name") ? name(object.get("name"), parser) : null;
		int length = 0;
		if (object.get("length") instanceof JsonPrimitive p && p.isString() && p.getAsString().equals("attack_speed")) length = Move.ATTACK_SPEED;
		else if (object.get("length") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() > 0 && p.getAsInt() <= MAX_TICKS) length = p.getAsInt();
		else if (object.has("length")) parser.fail("length", "expected ticks, 1 to " + MAX_TICKS + ", or \"attack_speed\"");

		List<Move.Phase> phases = new ArrayList<>();
		if (object.get("phases") instanceof JsonArray list && !list.isEmpty()) {
			Set<String> names = new HashSet<>();
			int lastHit = list.size() - 1;
			while (lastHit >= 0 && !(list.get(lastHit) instanceof JsonObject phase && phase.has("hit"))) lastHit--;
			for (int i = 0; i < list.size(); i++) {
				Move.Phase phase = phase(list.get(i), "phases[" + i + "]", length != 0, lastHit >= 0 && i > lastHit, names, animations, functions, parser);
				if (phase != null) phases.add(phase);
			}
		} else {
			parser.fail("phases", object.has("phases") ? "needs a list of at least one phase" : "missing \"phases\"");
		}
		if (parser.failed()) return null;
		Move move = new Move(file.withPath(file.getPath().substring(MOVES.length())), List.copyOf(phases), cooldown, length, earlyClicks, name);
		JsonArray list = object.getAsJsonArray("phases");
		boolean thrown = false;
		for (int i = 0; i < phases.size(); i++) {
			List<Move.Hit> hits = phases.get(i).hits();
			boolean listed = list.get(i).getAsJsonObject().get("hit") instanceof JsonArray;
			for (int j = 0; j < hits.size(); j++) {
				String at = "phases[" + i + "].hit" + (listed ? "[" + j + "]" : "") + ".shape";
				if (hits.get(j).area().shape() == Move.Shape.BLADE && move.swing(i) < 0) parser.fail(at, "\"blade\" needs an \"animation\" on this phase or one before it");
				if (hits.get(j).thrown() == null) continue;
				if (thrown) parser.fail(at, "a move can only throw the weapon once");
				thrown = true;
			}
		}
		return parser.failed() ? null : move;
	}

	@Nullable
	private static Component name(JsonElement json, Parser parser) {
		if (json instanceof JsonPrimitive p && p.isString() && !p.getAsString().isBlank()) return Component.translatable(p.getAsString());
		Optional<Component> text = json instanceof JsonObject ? ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, json).result() : Optional.empty();
		return text.isPresent() ? text.get() : parser.fail("name", "expected a lang key, plain text or a text component");
	}

	@Nullable
	private static Move.Phase phase(JsonElement json, String path, boolean weights, boolean afterHits, Set<String> names, Predicate<ResourceLocation> animations, Function<ResourceLocation, Map<String, ValueType>> functions,
		Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail(path, "expected an object");
		String at = path + ".";
		unknownKeys(object, PHASE_KEYS, at, parser);
		String name = object.get("name") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (name.isEmpty()) parser.fail(at + "name", "expected a phase name");
		else if (!names.add(name)) parser.fail(at + "name", "there's already a phase named '" + name + "'");

		float duration = 0;
		if (object.get("duration") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsDouble(), 0, MAX_TICKS, false) && (weights || Parser.whole(p))) {
			duration = p.getAsFloat();
		} else {
			parser.fail(at + "duration", !object.has("duration") ? "missing \"duration\"" : weights ? "expected a weight above 0, the move has a length" : "expected whole ticks, 1 to " + MAX_TICKS);
		}

		ResourceLocation animation = object.has("animation") ? id(object.get("animation"), at + "animation", parser) : null;
		if (animation != null && !animations.test(animation)) parser.fail(at + "animation", "unknown animation '" + animation + "'");

		ResourceLocation firstPerson = null;
		boolean model = animation != null && !object.has("first_person");
		if (object.has("first_person")) {
			JsonElement view = object.get("first_person");
			if (view instanceof JsonObject body) unknownKeys(body, Set.of("model"), at + "first_person.", parser);
			View parsed = view(view);
			if (parsed == null) {
				parser.fail(at + "first_person", "expected an id like \"mypack:name\"");
			} else {
				model = parsed.model();
				firstPerson = parsed.animation();
				if (firstPerson != null && !animations.test(firstPerson)) parser.fail(at + "first_person", "unknown animation '" + firstPerson + "'");
				else if (firstPerson != null && firstPerson.equals(animation)) parser.fail(at + "first_person", "same as \"animation\", first person needs its own one");
			}
			if (model && animation == null) parser.fail(at + "first_person", "\"model\" shows the body, it needs an \"animation\"");
		}

		Move.Movement movement = null;
		if (object.get("movement") instanceof JsonObject movementJson) movement = movement(movementJson, at + "movement.", parser);
		else if (object.has("movement")) parser.fail(at + "movement", "expected an object");

		List<Move.Hit> hits = new ArrayList<>();
		if (object.get("hit") instanceof JsonObject hitJson) {
			hits.add(hit(hitJson, at + "hit.", parser));
		} else if (object.get("hit") instanceof JsonArray list && !list.isEmpty()) {
			for (int i = 0; i < list.size(); i++) {
				if (list.get(i) instanceof JsonObject hitJson) hits.add(hit(hitJson, at + "hit[" + i + "].", parser));
				else parser.fail(at + "hit[" + i + "]", "expected an object");
			}
		} else if (object.get("hit") instanceof JsonArray) {
			parser.fail(at + "hit", "needs at least one hitbox");
		} else if (object.has("hit")) {
			parser.fail(at + "hit", "expected an object or a list of them");
		}

		boolean combo = flag(object, "combo", afterHits, at, parser);
		boolean carry = flag(object, "carry", false, at, parser);
		boolean land = flag(object, "land", false, at, parser);
		boolean hitAgain = flag(object, "hit_again", false, at, parser);

		ResourceLocation[] scripts = new ResourceLocation[3];
		if (object.get("scripts") instanceof JsonObject scriptsJson) {
			unknownKeys(scriptsJson, SCRIPT_KEYS, at + "scripts.", parser);
			scripts[0] = script(scriptsJson, "start", at + "scripts.", functions, parser);
			scripts[1] = script(scriptsJson, "tick", at + "scripts.", functions, parser);
			scripts[2] = script(scriptsJson, "hit", at + "scripts.", functions, parser);
		} else if (object.has("scripts")) {
			parser.fail(at + "scripts", "expected an object like {\"start\": \"mypack:dash\"}");
		}
		Move.Sound sound = object.has("sound") ? sound(object.get("sound"), at + "sound", parser) : null;
		List<Move.Branch> branches = branches(object, at, false, parser);
		return new Move.Phase(name, duration, animation, firstPerson, model, movement, List.copyOf(hits), combo, carry, land, hitAgain, scripts[0], scripts[1], scripts[2], sound, branches);
	}

	private static List<Move.Branch> branches(JsonObject object, String at, boolean weapon, Parser parser) {
		if (!object.has("branches")) return List.of();
		if (!(object.get("branches") instanceof JsonArray list)) return parser.fail(at + "branches", "expected a list like [{\"on\": \"click\", \"move\": \"mypack:kick\"}]");
		List<Move.Branch> branches = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			Move.Branch branch = branch(list.get(i), at + "branches[" + i + "]", weapon, parser);
			if (branch != null) branches.add(branch);
		}
		return List.copyOf(branches);
	}

	@Nullable
	private static Move.Branch branch(JsonElement json, String path, boolean weapon, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail(path, "expected an object like {\"on\": \"click\", \"move\": \"mypack:kick\"}");
		String at = path + ".";
		unknownKeys(object, BRANCH_KEYS, at, parser);
		Move.Trigger on = object.get("on") instanceof JsonPrimitive p && p.isString() ? enumOf(Move.Trigger.class, p.getAsString()) : null;
		if (on == null) parser.fail(at + "on", object.has("on") ? "expected click, hold, release, use, key_1 to key_4, hit or land" : "missing \"on\"");
		else if (weapon && on != Move.Trigger.CLICK && !on.name().startsWith("KEY_")) parser.fail(at + "on", "weapon branches only start on click or key_1 to key_4");

		boolean stop = flag(object, "stop", false, at, parser);
		ResourceLocation move = object.has("move") ? id(object.get("move"), at + "move", parser) : null;
		if (stop && object.has("move")) parser.fail(at + "stop", "use move or stop, not both");
		else if (!stop && !object.has("move")) parser.fail(path, "needs a \"move\" or \"stop\": true");
		else if (stop && weapon) parser.fail(at + "stop", "weapon branches can't stop, there's no move running");

		if (weapon) {
			for (String key : List.of("after", "before")) {
				if (object.has(key)) parser.fail(at + key, "weapon branches have no phase to time");
			}
		}
		float after = number(object, "after", 0, 1, at, parser);
		float before = number(object, "before", 1, 1, at, parser);
		if (after >= before) parser.fail(at + "before", "has to come after \"after\"");

		Move.Conditions conditions = Move.Conditions.NONE;
		if (object.get("if") instanceof JsonObject check) conditions = conditions(check, at + "if.", parser);
		else if (object.has("if")) parser.fail(at + "if", "expected an object like {\"ground\": false}");
		return new Move.Branch(on, move, after, before, conditions);
	}

	private static Move.Conditions conditions(JsonObject object, String at, Parser parser) {
		unknownKeys(object, IF_KEYS, at, parser);
		int held = whole(object, "held", 0, MAX_TICKS, at, parser);
		int recentHits = 0;
		if (object.get("recent_hits") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() > 0) recentHits = p.getAsInt();
		else if (object.has("recent_hits")) parser.fail(at + "recent_hits", "expected a whole number above 0");
		int within = whole(object, "within", 100, MAX_TICKS, at, parser);
		if (object.has("within") && !object.has("recent_hits")) parser.fail(at + "within", "only goes with \"recent_hits\"");
		else if (within == 0) parser.fail(at + "within", "expected whole ticks, 1 to " + MAX_TICKS);
		return new Move.Conditions(state(object, "ground", at, parser), state(object, "sprinting", at, parser), state(object, "sneaking", at, parser), state(object, "falling", at, parser), held, recentHits,
			within);
	}

	@Nullable
	private static Boolean state(JsonObject object, String key, String at, Parser parser) {
		return object.has(key) ? flag(object, key, false, at, parser) : null;
	}

	@Nullable
	private static Move.Sound sound(JsonElement json, String path, Parser parser) {
		ResourceLocation id;
		float volume = 1, pitch = 1;
		if (json instanceof JsonPrimitive) {
			id = id(json, path, parser);
		} else if (json instanceof JsonObject object) {
			String at = path + ".";
			unknownKeys(object, SOUND_KEYS, at, parser);
			id = object.has("id") ? id(object.get("id"), at + "id", parser) : parser.fail(at + "id", "missing \"id\"");
			volume = number(object, "volume", 1, 10, at, parser);
			pitch = number(object, "pitch", 1, 2, at, parser);
			if (pitch < 0.5F) parser.fail(at + "pitch", "expected a number, 0.5 to 2");
		} else {
			return parser.fail(path, "expected a sound id, or {\"id\": \"mypack:swing\", \"volume\": 1, \"pitch\": 1}");
		}
		return id == null ? null : new Move.Sound(Holder.direct(SoundEvent.createVariableRangeEvent(id)), volume, pitch);
	}

	@Nullable
	private static ResourceLocation particle(JsonElement json, String path, Parser parser) {
		ResourceLocation id = id(json, path, parser);
		if (id != null && !(BuiltInRegistries.PARTICLE_TYPE.get(id) instanceof SimpleParticleType)) return parser.fail(path, "unknown particle '" + id + "', or one that needs settings like dust");
		return id;
	}

	@Nullable
	private static ResourceLocation script(JsonObject object, String key, String at, Function<ResourceLocation, Map<String, ValueType>> functions, Parser parser) {
		if (!object.has(key)) return null;
		ResourceLocation id = id(object.get(key), at + key, parser);
		if (id == null) return null;
		Map<String, ValueType> params = functions.apply(id);
		if (params == null) return parser.fail(at + key, "unknown function '" + id + "', or it failed to load");
		params.forEach((name, type) -> {
			ValueType given = name.equals("this") ? ValueType.PLAYER : name.equals("target") && key.equals("hit") ? ValueType.LIVING : null;
			if (given == null) parser.fail(at + key, id + " takes $" + name + ", " + key + " scripts only get $this" + (key.equals("hit") ? " and $target" : ""));
			else if (!type.accepts(given)) parser.fail(at + key, id + " takes $" + name + " as " + type + ", it gets a " + given);
		});
		return id;
	}

	private static Move.Movement movement(JsonObject object, String at, Parser parser) {
		unknownKeys(object, MOVEMENT_KEYS, at, parser);
		Vec3 impulse = object.has("impulse") ? vector(object.get("impulse"), at + "impulse", MAX_IMPULSE, false, parser) : Vec3.ZERO;
		boolean body = false;
		if (object.has("relative")) {
			String relative = object.get("relative") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (relative.equals("body")) body = true;
			else if (!relative.equals("look")) parser.fail(at + "relative", "expected \"look\" or \"body\"");
		}
		float input = number(object, "input", 1, MAX_IMPULSE, at, parser);
		boolean turn = flag(object, "turn", true, at, parser);
		List<Move.Spot> keys = new ArrayList<>();
		if (object.get("keys") instanceof JsonObject list && list.size() > 0) {
			if (object.has("impulse")) parser.fail(at + "keys", "use impulse or keys, not both");
			list.entrySet().forEach(entry -> spot(entry.getKey(), entry.getValue(), keys, at + "keys." + entry.getKey(), parser));
			keys.sort(Comparator.comparingDouble(Move.Spot::at));
		} else if (object.has("keys")) {
			parser.fail(at + "keys", "expected keys by time, like {\"0.5\": [0, 3, 0], \"1\": [2, 3, 0]}");
		}
		return new Move.Movement(impulse, List.copyOf(keys), flag(object, "reset", false, at, parser), body, input, turn);
	}

	private static void spot(String name, JsonElement json, List<Move.Spot> keys, String path, Parser parser) {
		float time = Animations.isNumber(name) ? Float.parseFloat(name) : 0;
		if (time <= 0 || time > 1) {
			parser.fail(path, "expected how far into the phase it is, above 0 up to 1");
			return;
		}
		if (keys.stream().anyMatch(key -> key.at() == time)) {
			parser.fail(path, "there's already a key at that time");
			return;
		}
		Easing easing = Easing.LINEAR;
		if (json instanceof JsonObject key) {
			unknownKeys(key, SPOT_KEYS, path + ".", parser);
			if (key.has("easing")) easing = key.get("easing") instanceof JsonPrimitive p && p.isString() ? Easing.byName(p.getAsString()) : null;
			if (easing == null || easing == Easing.STEP || easing == Easing.CATMULLROM) parser.fail(path + ".easing", "expected an easing like \"easeOutQuad\"");
			json = key.get("to");
			path += ".to";
		}
		keys.add(new Move.Spot(time, vector(json, path, MAX_RANGE, false, parser), easing));
	}

	private static Move.Hit hit(JsonObject object, String at, Parser parser) {
		unknownKeys(object, HIT_KEYS, at, parser);
		Move.Shape shape = object.get("shape") instanceof JsonPrimitive p && p.isString() ? enumOf(Move.Shape.class, p.getAsString()) : null;
		if (shape == null) parser.fail(at + "shape", object.has("shape") ? "expected \"arc\", \"box\", \"sphere\", \"blade\" or \"thrown\"" : "missing \"shape\"");

		InteractionHand hand = InteractionHand.MAIN_HAND;
		if (object.has("hand")) {
			String name = object.get("hand") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (name.equals("off")) hand = InteractionHand.OFF_HAND;
			else if (!name.equals("main")) parser.fail(at + "hand", "expected \"main\" or \"off\"");
		}

		Move.Area area = area(object, new Move.Area(shape, 0, 90, Vec3.ZERO, Vec3.ZERO, 0), shape != Move.Shape.BLADE, at, parser);
		if (shape == Move.Shape.BLADE) {
			for (String key : List.of("offset", "yaw", "keys")) {
				if (object.has(key)) parser.fail(at + key, "blade hits follow the animation, they don't use " + key);
			}
		} else if (shape == Move.Shape.THROWN) {
			for (String key : List.of("offset", "yaw", "keys", "end")) {
				if (object.has(key)) parser.fail(at + key, "thrown hits fly where you look, they don't use " + key);
			}
			if (object.has("hand")) parser.fail(at + "hand", "thrown hits are always the main hand");
			if (area.range() > 0 && area.range() < 1) parser.fail(at + "range", "expected blocks, 1 to " + (int) MAX_RANGE);
		}
		List<Move.Key> keys = new ArrayList<>();
		if (object.get("keys") instanceof JsonObject list && list.size() > 0) {
			list.entrySet().forEach(entry -> {
				String path = at + "keys." + entry.getKey();
				float time = Animations.isNumber(entry.getKey()) ? Float.parseFloat(entry.getKey()) : -1;
				if (time < 0 || time > 1) {
					parser.fail(path, "expected how far into the phase it is, 0 to 1");
				} else if (keys.stream().anyMatch(key -> key.at() == time)) {
					parser.fail(path, "there's already a key at that time");
				} else if (entry.getValue() instanceof JsonObject key) {
					unknownKeys(key, AREA_KEYS, path + ".", parser);
					keys.add(new Move.Key(time, area(key, area, false, path + ".", parser)));
				} else {
					parser.fail(path, "expected an object");
				}
			});
			keys.sort(Comparator.comparingDouble(Move.Key::at));
		} else if (object.has("keys")) {
			parser.fail(at + "keys", "expected keys by time, like {\"0\": {\"yaw\": -60}, \"1\": {\"yaw\": 60}}");
		}
		float damage = number(object, "damage", 1, MAX_DAMAGE, at, parser);
		float cleave = number(object, "cleave", shape == Move.Shape.BLADE ? 0.5F : 1, MAX_DAMAGE, at, parser);
		float knockback = number(object, "knockback", 1, MAX_DAMAGE, at, parser);
		int hitstun = whole(object, "hitstun", 0, MAX_TICKS, at, parser);
		boolean ignoreIframes = flag(object, "ignore_iframes", false, at, parser);
		Boolean crit = state(object, "crit", at, parser);
		Move.Interrupt interrupt = null;
		if (object.get("interrupt") instanceof JsonObject block) {
			String path = at + "interrupt.";
			unknownKeys(block, INTERRUPT_KEYS, path, parser);
			Move.Sound sound = block.has("sound") ? sound(block.get("sound"), path + "sound", parser) : INTERRUPT_SOUND;
			ResourceLocation particle = block.has("particle") ? particle(block.get("particle"), path + "particle", parser) : INTERRUPT_PARTICLE;
			interrupt = new Move.Interrupt(number(block, "damage", 1, MAX_DAMAGE, path, parser), whole(block, "hitstun", 0, MAX_TICKS, path, parser), sound, particle,
				whole(block, "freeze", 4, 10, path, parser), number(block, "shake", 2, 5, path, parser));
		} else if (object.has("interrupt")) {
			parser.fail(at + "interrupt", "expected an object like {\"damage\": 1.5, \"hitstun\": 10}");
		}
		if (shape != Move.Shape.BLADE) {
			for (String key : List.of("from", "to")) {
				if (object.has(key)) parser.fail(at + key, "only blade hits use " + key);
			}
		}
		float start = number(object, "start", 0, 1, at, parser), end = number(object, "end", 1, 1, at, parser);
		float from = number(object, "from", 0, 1, at, parser), to = number(object, "to", 1, 1, at, parser);
		if (start >= end && shape != Move.Shape.THROWN) parser.fail(at + "end", "has to be above \"start\"");
		if (from >= to) parser.fail(at + "to", "has to be above \"from\"");
		Move.Sound sound = object.has("sound") ? sound(object.get("sound"), at + "sound", parser) : null;
		ResourceLocation particle = object.has("particle") ? particle(object.get("particle"), at + "particle", parser) : null;
		int freeze = whole(object, "freeze", 2, 10, at, parser);
		float shake = number(object, "shake", 1, 5, at, parser);
		return new Move.Hit(hand, area, List.copyOf(keys), damage, cleave, knockback, hitstun, ignoreIframes, crit, interrupt, start, end, from, to, sound, particle, freeze, shake, thrown(object, shape, at, parser));
	}

	@Nullable
	private static Move.Thrown thrown(JsonObject object, @Nullable Move.Shape shape, String at, Parser parser) {
		if (shape != Move.Shape.THROWN) {
			for (String key : List.of("speed", "width", "pierce", "returns", "spin", "tilt")) {
				if (object.has(key)) parser.fail(at + key, "only thrown hits use " + key);
			}
			return null;
		}
		int pierce = 0;
		if (object.get("pierce") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 0) pierce = p.getAsInt();
		else if (object.has("pierce")) parser.fail(at + "pierce", "expected a whole number, 0 goes through everyone");
		return new Move.Thrown(number(object, "speed", 1.2F, 0.1F, 4, at, parser), number(object, "width", 0.8F, 0.1F, 4, at, parser), pierce, flag(object, "returns", true, at, parser),
			number(object, "spin", 40, -180, 180, at, parser), number(object, "tilt", 0, -180, 180, at, parser));
	}

	private static Move.Area area(JsonObject object, Move.Area base, boolean required, String at, Parser parser) {
		Move.Shape shape = base.shape();
		float range = base.range();
		Vec3 size = base.size();
		if (shape == Move.Shape.BOX) {
			if (object.has("range")) parser.fail(at + "range", "box hits use size, not range");
			if (object.has("size")) size = vector(object.get("size"), at + "size", MAX_RANGE, true, parser);
			else if (required) parser.fail(at + "size", "missing \"size\", like [2, 2, 3]");
		} else if (shape != null) {
			if (object.has("size")) parser.fail(at + "size", "only box hits use size");
			if (object.get("range") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, MAX_RANGE, false)) range = p.getAsFloat();
			else if (required || object.has("range")) parser.fail(at + "range", object.has("range") ? "expected blocks above 0, up to " + (int) MAX_RANGE : "missing \"range\"");
		}
		float angle = base.angle();
		if (shape == Move.Shape.ARC && object.has("angle")) {
			if (object.get("angle") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, 360, false)) angle = p.getAsFloat();
			else parser.fail(at + "angle", "expected degrees, above 0 and up to 360");
		} else if (shape != null && shape != Move.Shape.ARC && object.has("angle")) {
			parser.fail(at + "angle", "only arc hits use angle");
		}
		Vec3 offset = object.has("offset") ? vector(object.get("offset"), at + "offset", MAX_RANGE, false, parser) : base.offset();
		float yaw = base.yaw();
		if (object.get("yaw") instanceof JsonPrimitive p && p.isNumber() && Math.abs(p.getAsFloat()) <= 360) yaw = p.getAsFloat();
		else if (object.has("yaw")) parser.fail(at + "yaw", "expected degrees, -360 to 360");
		return new Move.Area(shape, range, angle, size, offset, yaw);
	}

	private static Vec3 vector(JsonElement json, String path, float max, boolean positive, Parser parser) {
		if (json instanceof JsonArray array && array.size() == 3) {
			double[] values = new double[3];
			for (int i = 0; i < 3; i++) {
				if (array.get(i) instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsDouble(), positive ? 0 : -max, max, !positive)) values[i] = p.getAsDouble();
				else parser.fail(path + "[" + i + "]", (positive ? "expected a number above 0" : "expected a number from -" + (int) max) + ", up to " + (int) max);
			}
			return new Vec3(values[0], values[1], values[2]);
		}
		parser.fail(path, positive ? "expected [width, height, depth]" : "expected [forward, up, right]");
		return Vec3.ZERO;
	}

	public record View(@Nullable ResourceLocation animation, boolean model) {
	}

	@Nullable
	public static View view(JsonElement json) {
		boolean model = json instanceof JsonObject;
		if (model) json = ((JsonObject) json).get("model");
		String text = json instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (!model && text.equals("vanilla")) return new View(null, false);
		if (!model && text.equals("model")) return new View(null, true);
		ResourceLocation id = text.isEmpty() ? null : Parser.id(text);
		return id == null ? null : new View(id, model);
	}

	@Nullable
	private static ResourceLocation id(JsonElement json, String path, Parser parser) {
		ResourceLocation id = json instanceof JsonPrimitive p && p.isString() ? Parser.id(p.getAsString()) : null;
		return id != null ? id : parser.fail(path, "expected an id like \"mypack:name\"");
	}

	private static boolean inRange(double value, double min, double max, boolean includeMin) {
		return value <= max && (includeMin ? value >= min : value > min);
	}

	private static float number(JsonObject object, String key, float fallback, float max, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, max, true)) return p.getAsFloat();
		parser.fail(at + key, "expected a number, 0 to " + (int) max);
		return fallback;
	}

	private static float number(JsonObject object, String key, float fallback, float min, float max, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), min, max, true)) return p.getAsFloat();
		parser.fail(at + key, "expected a number, " + min + " to " + max);
		return fallback;
	}

	private static int whole(JsonObject object, String key, int fallback, int max, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 0 && p.getAsInt() <= max) return p.getAsInt();
		parser.fail(at + key, "expected whole ticks, 0 to " + max);
		return fallback;
	}

	private static boolean flag(JsonObject object, String key, boolean fallback, String at, Parser parser) {
		if (!object.has(key)) return fallback;
		if (object.get(key) instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
		parser.fail(at + key, "expected true or false");
		return fallback;
	}

	@Nullable
	private static <E extends Enum<E>> E enumOf(Class<E> type, String name) {
		for (E value : type.getEnumConstants()) {
			if (value.name().toLowerCase(Locale.ROOT).equals(name)) return value;
		}
		return null;
	}

	private static void unknownKeys(JsonObject object, Set<String> known, String at, Parser parser) {
		for (String key : object.keySet()) {
			if (!known.contains(key)) parser.fail(at + key, "unknown key '" + key + "'");
		}
	}
}
