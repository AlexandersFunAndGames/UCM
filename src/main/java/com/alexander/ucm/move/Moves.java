package com.alexander.ucm.move;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;

public final class Moves {
	public static final String MOVES = "moves/";
	public static final String WEAPONS = "weapons/";
	public static final Moves EMPTY = new Moves(Map.of(), List.of(), Map.of(), JsonOps.INSTANCE);
	public static final int MAX_TICKS = 72000;
	private static final Comparator<Weapon> FIRST = Comparator.comparingInt(Weapon::priority).reversed().thenComparing(weapon -> weapon.offhand() == null);

	private final Map<ResourceLocation, Move> moves;
	private final List<Weapon> weapons;
	private final Map<ResourceLocation, JsonElement> files;
	private final DynamicOps<JsonElement> ops;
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

	private Moves(Map<ResourceLocation, Move> moves, List<Weapon> weapons, Map<ResourceLocation, JsonElement> files, DynamicOps<JsonElement> ops) {
		this.moves = moves;
		this.weapons = weapons;
		this.files = files;
		this.ops = ops;
	}

	public Moves with(Collection<Weapon> others) {
		return new Moves(moves, others.stream().sorted(FIRST).toList(), files, ops);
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

	public boolean twoHanded(LivingEntity holder) {
		Weapon weapon = weapon(holder);
		return weapon != null && weapon.twoHanded();
	}

	public boolean hasMoves(LivingEntity holder) {
		Weapon weapon = weapon(holder);
		return weapon != null && weapon.hasMoves();
	}

	public boolean fits(Weapon weapon, ItemStack off) {
		return weapon.offhand() == null || weapon.offhand().matches(off) && !twoHanded(off);
	}

	private boolean twoHanded(ItemStack stack) {
		Weapon weapon = weapon(stack, ItemStack.EMPTY);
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

	public DynamicOps<JsonElement> ops() {
		return ops;
	}

	public List<LoadError> ties() {
		return ties;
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
			JsonObject own = files.get(weapon.file()).getAsJsonObject();
			if (own.has("offhand")) unknownItems(weapon.file(), "offhand", weapon.offhand(), found);
			if (own.has("items")) unknownItems(weapon.file(), "items", weapon.items(), found);
			Set<Match> offhand = weapon.offhand() == null ? null : resolve(weapon.offhand());
			offhands.put(weapon, offhand);
			for (Match match : resolve(weapon.items())) {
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

	private static Set<Match> resolve(Weapon.Items list) {
		Set<Match> items = new HashSet<>();
		list.ids().forEach(item -> items.add(new Match(item, DataComponentPatch.EMPTY)));
		for (TagKey<Item> tag : list.tags()) {
			BuiltInRegistries.ITEM.getTag(tag).ifPresent(holders -> holders.forEach(holder -> items.add(new Match(holder.value(), DataComponentPatch.EMPTY))));
		}
		list.special().forEach(each -> resolve(each.of()).forEach(match -> items.add(new Match(match.item, each.components()))));
		return items;
	}

	public static void unknownItems(ResourceLocation file, String key, Weapon.Items list, List<LoadError> found) {
		for (TagKey<Item> tag : list.tags()) {
			if (BuiltInRegistries.ITEM.getTag(tag).isEmpty()) found.add(new LoadError(file, key, "unknown item tag '#" + tag.location() + "'"));
		}
		list.missing().forEach(id -> found.add(new LoadError(file, key, "unknown item '" + id + "'")));
		list.special().forEach(each -> unknownItems(file, key, each.of(), found));
	}

	public static Moves load(Map<ResourceLocation, JsonElement> files, Predicate<ResourceLocation> animations, Function<ResourceLocation, Map<String, ValueType>> functions, DynamicOps<JsonElement> ops, List<LoadError> errors) {
		Map<ResourceLocation, Move> moves = new HashMap<>();
		Map<ResourceLocation, JsonElement> loaded = new HashMap<>();
		Map<ResourceLocation, JsonElement> weaponFiles = new TreeMap<>();
		files.forEach((file, json) -> {
			if (file.getPath().startsWith(WEAPONS)) {
				weaponFiles.put(file, json);
				return;
			}
			Move move = MoveParser.parse(file, json, animations, functions, errors);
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
				for (int i = 0; i < move.phases().size(); i++) MoveParser.targets(move.phases().get(i).branches(), "phases[" + i + "].", moves, files.keySet(), parser);
				if (!parser.failed()) continue;
				it.remove();
				loaded.remove(move.id().withPrefix(MOVES));
				dropped = true;
			}
		}
		List<Weapon> weapons = new ArrayList<>();
		weaponFiles.forEach((file, json) -> {
			Weapon weapon = WeaponParser.parse(file, json, moves, files, ops, errors);
			if (weapon == null) return;
			weapons.add(weapon);
			loaded.put(file, json);
		});
		weapons.sort(FIRST);
		return new Moves(Map.copyOf(moves), List.copyOf(weapons), Map.copyOf(loaded), ops);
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
}
