package com.alexander.ucm.attack;

import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;

public final class Attacks {
	public static final String ATTACKS = "attacks/";

	private final Map<ResourceLocation, Attack> attacks;
	private final Map<Move.Trigger, List<Attack>> byInput = new HashMap<>();
	private final List<Attack> charging;
	private final Map<ResourceLocation, Integer> depths;
	private final Map<ResourceLocation, JsonElement> files;
	private List<LoadError> ties = List.of();

	private Attacks(Map<ResourceLocation, Attack> attacks, Map<ResourceLocation, JsonElement> files) {
		this.attacks = Collections.unmodifiableMap(attacks);
		this.files = files;
		depths = depths(attacks.values());
		charging = attacks.values().stream().filter(attack -> attack.charging() != null).toList();
		for (Attack attack : attacks.values()) {
			if (attack.input() != null) byInput.computeIfAbsent(attack.input(), input -> new ArrayList<>()).add(attack);
		}
	}

	public static Attacks load(Map<ResourceLocation, JsonElement> files, @Nullable HolderLookup.Provider registries, Function<Expr, Attack.Start> starts,
		Predicate<ResourceLocation> animations, Map<ResourceLocation, List<AnimationWindow>> windows, Set<ResourceLocation> keys,
		Set<ResourceLocation> stateFiles, List<LoadError> errors) {
		Map<ResourceLocation, Attack> attacks = parse(files, registries, starts, stateFiles, errors);
		attacks.values().removeIf(attack -> !AttackParser.checkKey(attack, keys, errors));
		attacks.values().removeIf(attack -> !AttackParser.checkAnimations(attack, files.get(attack.file()).getAsJsonObject(), animations, errors));
		boolean dropped = true;
		while (dropped) {
			dropped = attacks.values().removeIf(attack -> !AttackParser.checkAfter(attack, files.get(attack.file()).getAsJsonObject(), attacks,
				files.keySet(), windows, errors));
		}
		Map<ResourceLocation, JsonElement> sent = new HashMap<>();
		attacks.values().forEach(attack -> sent.put(attack.file(), AttackParser.forClients(attack, files.get(attack.file()).getAsJsonObject())));
		return new Attacks(attacks, Map.copyOf(sent));
	}

	public static Attacks load(Map<ResourceLocation, JsonElement> files, @Nullable HolderLookup.Provider registries) {
		return new Attacks(parse(files, registries, null, null, new ArrayList<>()), files);
	}

	private static Map<ResourceLocation, Attack> parse(Map<ResourceLocation, JsonElement> files, @Nullable HolderLookup.Provider registries,
		@Nullable Function<Expr, Attack.Start> starts, @Nullable Set<ResourceLocation> stateFiles, List<LoadError> errors) {
		DynamicOps<JsonElement> ops = registries == null ? JsonOps.INSTANCE : registries.createSerializationContext(JsonOps.INSTANCE);
		Map<ResourceLocation, Attack> attacks = new TreeMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			Attack attack = AttackParser.parse(file, json, registries, ops, starts, stateFiles, errors);
			if (attack != null) attacks.put(attack.id(), attack);
		});
		return attacks;
	}

	@Nullable
	public Attack attack(ResourceLocation id) {
		return attacks.get(id);
	}

	public Map<ResourceLocation, Attack> attacks() {
		return attacks;
	}

	public Map<ResourceLocation, JsonElement> files() {
		return files;
	}

	@Nullable
	public Attack pick(Player player, Move.Trigger input, int held, Chain chain) {
		for (Attack attack : fitting(player, input)) {
			if (attack.ready(chain) && attack.canStart(player, held)) return attack;
		}
		return null;
	}

	// only conditions count, a cooldown doesn't change the answer
	public boolean leavesVanilla(Player player, Move.Trigger input, int held, Chain chain) {
		if (byInput.getOrDefault(input, List.of()).stream().noneMatch(attack -> attack.vanillaAttack() && attack.fits(player))) return false;
		Chain.Current current = chain.current();
		if (current != null && current.running()) return false;
		boolean leaves = false;
		for (Attack attack : fitting(player, input)) {
			if (!attack.follows(chain)) continue;
			if (attack.canStartQuietly(player, held)) return false;
			leaves |= attack.vanillaAttack();
		}
		return leaves;
	}

	// the attack a held button charges for, can_start only matters once it starts
	@Nullable
	public Attack charging(Player player, int held, Chain chain) {
		for (Attack attack : fitting(player, charging)) {
			if (attack.ready(chain)) return held < attack.charging().after() ? null : attack;
		}
		return null;
	}

	public List<Attack> fitting(Player player, Move.Trigger input) {
		return fitting(player, byInput.getOrDefault(input, List.of()));
	}

	private static List<Attack> fitting(Player player, List<Attack> attacks) {
		List<Attack> fitting = new ArrayList<>(attacks);
		fitting.removeIf(attack -> !attack.fits(player));
		ItemStack main = Hits.held(player, InteractionHand.MAIN_HAND);
		// stable sort, ties keep id order
		fitting.sort(firstPick(main));
		return fitting;
	}

	private static Comparator<Attack> firstPick(ItemStack main) {
		return Comparator.comparingInt(Attack::priority).thenComparing(attack -> !attack.after().isEmpty())
			.thenComparingInt(attack -> attack.exact(main))
			.thenComparing(attack -> attack.offhand() != null).thenComparing(attack -> attack.canStart() != null).reversed();
	}

	public List<Attack> listed(ItemStack stack) {
		Set<ResourceLocation> hidden = hidden(stack);
		return attacks.values().stream()
			.filter(attack -> attack.name() != null && attack.asksFor(stack) && !hidden.contains(attack.id()))
			.sorted(Comparator.comparingInt((Attack attack) -> depths.getOrDefault(attack.id(), Integer.MAX_VALUE)).thenComparingInt(Attacks::inputOrder)
				.thenComparing(attack -> attack.name().getString()))
			.toList();
	}

	// attacks another one on the same button takes the place of, and what only follows those
	private Set<ResourceLocation> hidden(ItemStack stack) {
		Set<ResourceLocation> hidden = new HashSet<>();
		List<Attack> ranked = attacks.values().stream().sorted(firstPick(stack)).toList();
		List<Attack> held = ranked.stream().filter(attack -> attack.holding() != null && attack.holding().matches(stack)).toList();
		for (Attack attack : held) {
			if (ranked.stream().takeWhile(other -> other != attack).anyMatch(other -> other.replaces(attack, stack))) hidden.add(attack.id());
		}
		while (hidden.addAll(held.stream().filter(attack -> !attack.after().isEmpty()
			&& attack.after().stream().allMatch(after -> hidden.contains(after.attack()))).map(Attack::id).toList()));
		return hidden;
	}

	// how many attacks have to come before each one, without the ones nothing leads to
	private static Map<ResourceLocation, Integer> depths(Collection<Attack> attacks) {
		Map<ResourceLocation, Integer> depths = new HashMap<>();
		List<Attack> open = new ArrayList<>(attacks);
		for (int depth = 0; ; depth++) {
			List<Attack> next = open.stream().filter(attack -> attack.after().isEmpty()
				|| attack.after().stream().anyMatch(after -> depths.containsKey(after.attack()))).toList();
			if (next.isEmpty()) return depths;
			for (Attack attack : next) depths.put(attack.id(), depth);
			open.removeAll(next);
		}
	}

	// pack keys and attacks without an input go last
	private static int inputOrder(Attack attack) {
		int index = attack.input() == null ? -1 : Move.Trigger.BUILT_IN.indexOf(attack.input());
		return index < 0 ? Move.Trigger.BUILT_IN.size() : index;
	}

	public boolean fits(Player player, Move.Trigger input) {
		for (Attack attack : byInput.getOrDefault(input, List.of())) {
			if (attack.fits(player)) return true;
		}
		return false;
	}

	public List<LoadError> ties() {
		return ties;
	}

	private record Asks(Move.Trigger input, int priority, Set<Attack.After> after, @Nullable Set<Object> holding, @Nullable Set<Object> offhand) {
	}

	// needs bound tags, so it runs on install
	public void checkTies() {
		List<LoadError> found = new ArrayList<>();
		Map<Asks, Attack> firsts = new HashMap<>();
		for (Attack attack : attacks.values()) {
			if (attack.holding() != null) Moves.unknownItems(attack.file(), "holding", attack.holding(), found);
			if (attack.offhand() != null) Moves.unknownItems(attack.file(), "offhand", attack.offhand(), found);
			if (attack.canStart() != null || attack.input() == null) continue;
			Asks asks = new Asks(attack.input(), attack.priority(), Set.copyOf(attack.after()), all(attack.holding()), all(attack.offhand()));
			Attack first = firsts.putIfAbsent(asks, attack);
			if (first == null) continue;
			// a first one with a cooldown is fine, the other plays meanwhile
			if (first.cooldown() > 0) {
				if (attack.cooldown() == 0) firsts.put(asks, attack);
			} else found.add(new LoadError(attack.file(), "priority", "ties with " + first.file() + ", so it can never start"));
		}
		ties = List.copyOf(found);
	}

	@Nullable
	private static Set<Object> all(@Nullable Weapon.Items items) {
		if (items == null) return null;
		Set<Object> all = new HashSet<>(items.ids());
		all.addAll(items.tags());
		all.addAll(items.special());
		all.addAll(items.missing());
		return all;
	}
}
