package com.alexander.ucm.move;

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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

public final class Moves {
	public static final String WEAPONS = "weapons/";
	public static final Moves EMPTY = new Moves(List.of(), Map.of(), JsonOps.INSTANCE);
	public static final int MAX_TICKS = 72000;
	// stable sort. offhand weapons go first or never get picked
	private static final Comparator<Weapon> FIRST = Comparator.comparingInt(Weapon::priority).reversed().thenComparing(weapon -> weapon.offhand() == null);

	private final List<Weapon> weapons;
	private final Map<ResourceLocation, JsonElement> files;
	private final DynamicOps<JsonElement> ops;
	private final Map<Item, List<Weapon>> byItem = new IdentityHashMap<>();
	private List<LoadError> ties = List.of();

	private Moves(List<Weapon> weapons, Map<ResourceLocation, JsonElement> files, DynamicOps<JsonElement> ops) {
		this.weapons = weapons;
		this.files = files;
		this.ops = ops;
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

	// synced as is so clients build the same set
	public Map<ResourceLocation, JsonElement> files() {
		return files;
	}

	public DynamicOps<JsonElement> ops() {
		return ops;
	}

	public List<LoadError> ties() {
		return ties;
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
					if (overlap(offhand, offhands.get(other)) && blamed.add(other)) {
						String message = "ties with " + other.file() + " for " + BuiltInRegistries.ITEM.getKey(match.item) + " at priority " + priority;
						found.add(new LoadError(weapon.file(), "priority", message));
					}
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
			BuiltInRegistries.ITEM.getTag(tag)
				.ifPresent(holders -> holders.forEach(holder -> items.add(new Match(holder.value(), DataComponentPatch.EMPTY))));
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

	// these say what's wrong with an id, null when it's fine
	public static Moves load(Map<ResourceLocation, JsonElement> files, Function<ResourceLocation, String> unknown, Function<ResourceLocation, String> unknownAnimation,
		DynamicOps<JsonElement> ops, List<LoadError> errors) {
		Map<ResourceLocation, JsonElement> loaded = new HashMap<>();
		List<Weapon> weapons = new ArrayList<>();
		new TreeMap<>(files).forEach((file, json) -> {
			Weapon weapon = WeaponParser.parse(file, json, files, ops, errors);
			if (weapon == null || weapon.drag() != null && !plays(file, weapon.drag(), unknown, errors)) return;
			if (weapon.gun() != null && !plays(file, weapon.gun(), unknownAnimation, errors)) return;
			weapons.add(weapon);
			loaded.put(file, json);
		});
		weapons.sort(FIRST);
		return new Moves(List.copyOf(weapons), Map.copyOf(loaded), ops);
	}

	private static boolean plays(ResourceLocation file, Weapon.Drag drag, Function<ResourceLocation, String> unknown, List<LoadError> errors) {
		String effect = drag.effect() == null ? null : unknown.apply(drag.effect()), touch = drag.touch() == null ? null : unknown.apply(drag.touch());
		if (effect != null) errors.add(new LoadError(file, "drag.effect", effect));
		if (touch != null) errors.add(new LoadError(file, "drag.touch", touch));
		return effect == null && touch == null;
	}

	private static boolean plays(ResourceLocation file, GunLooks gun, Function<ResourceLocation, String> unknown, List<LoadError> errors) {
		int before = errors.size();
		gun.looks().forEach((moment, look) -> {
			String animation = look.animation() == null ? null : unknown.apply(look.animation()), body = look.body() == null ? null : unknown.apply(look.body());
			if (animation != null) errors.add(new LoadError(file, "gun." + moment.key(), animation));
			if (body != null) errors.add(new LoadError(file, "gun." + moment.key() + ".body", body));
		});
		return errors.size() == before;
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
