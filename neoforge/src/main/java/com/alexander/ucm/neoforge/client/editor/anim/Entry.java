package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.MobAttack;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

record Entry(ResourceLocation id, @Nullable ResourceLocation move, @Nullable ResourceLocation weapon, Component group, Component slot, @Nullable String phase, @Nullable MobAttack goal) {
	static List<Entry> all(Drafts drafts) {
		Moves moves = drafts.moves();
		Weapon held = moves.weapon(Minecraft.getInstance().player);
		List<Entry> entries = new ArrayList<>();
		List<Weapon> weapons = new ArrayList<>(drafts.weapons());
		weapons.sort(Comparator.comparing((Weapon weapon) -> held == null || !weapon.id().equals(held.id())).thenComparing(Weapon::id));
		for (Weapon weapon : weapons) {
			combo(entries, drafts, weapon, "attack", weapon.attacks());
			combo(entries, drafts, weapon, "sprint", weapon.sprint());
			combo(entries, drafts, weapon, "jump", weapon.jump());
			combo(entries, drafts, weapon, "air", weapon.air());
			combo(entries, drafts, weapon, "sneak", weapon.sneak());
			new TreeMap<>(weapon.keys()).forEach((key, move) -> attack(entries, drafts, weapon, Component.translatable("ucm.animator.slot.key", key), move));
		}
		Set<ResourceLocation> grouped = entries.stream().map(Entry::move).collect(Collectors.toSet());
		for (Move move : new TreeMap<>(drafts.allMoves()).values()) {
			if (!grouped.contains(move.id())) attack(entries, drafts, null, Component.literal(move.id().getPath()), move);
		}
		Set<ResourceLocation> played = drafts.allMoves().values().stream().flatMap(move -> drafts.move(move).phases().stream()).flatMap(phase -> Stream.of(phase.animation(), phase.firstPerson())).collect(Collectors.toSet());
		for (ResourceLocation id : drafts.animations()) {
			if (!played.contains(id)) entries.add(new Entry(id, null, null, Component.translatable("ucm.animator.group.animations"), Component.literal(id.toString()), null, null));
		}
		return entries;
	}

	static List<Entry> all(EntityType<?> mob, List<MobAttack> attacks, Drafts drafts) {
		List<Entry> entries = attacks(mob, attacks, drafts);
		List<MobAttack> goals = entries.stream().map(Entry::goal).distinct().toList();
		for (ResourceLocation id : drafts.animations()) {
			if (goals.stream().noneMatch(goal -> goal.plays(id))) entries.add(new Entry(id, null, null, Component.translatable("ucm.animator.group.animations"), Component.literal(id.toString()), null, null));
		}
		String from = EntityType.getKey(mob).getNamespace();
		Component mod = Component.translatable("ucm.animator.group.native", ModList.get().getModContainerById(from).map(container -> container.getModInfo().getDisplayName().strip()).orElse(from));
		drafts.originals().entrySet().stream().sorted(Comparator.comparing(original -> !Native.loops(original.getValue())))
			.forEach(original -> entries.add(new Entry(original.getKey(), null, null, mod, Native.name(original.getValue()), null, null)));
		return entries;
	}

	static List<Entry> attacks(EntityType<?> mob, List<MobAttack> attacks, Drafts drafts) {
		List<Entry> entries = new ArrayList<>();
		Component group = Component.translatable("ucm.animator.group.mob");
		for (MobAttack attack : attacks) {
			if (!attack.types().contains(mob)) continue;
			Map<ResourceLocation, String> parts = new LinkedHashMap<>();
			for (MobAttack.Phase phase : attack.phases()) phase.animations().stream().filter(drafts::canOpen).forEach(id -> parts.putIfAbsent(id, phase.name()));
			if (parts.isEmpty()) continue;
			Component slot = Component.literal(attack.goal().getPath().substring(attack.goal().getPath().indexOf('/') + 1));
			entries.add(new Entry(parts.keySet().iterator().next(), null, null, group, slot, null, attack));
			if (parts.size() > 1) parts.forEach((id, phase) -> entries.add(new Entry(id, null, null, group, slot, phase, attack)));
		}
		return entries;
	}

	private static void combo(List<Entry> entries, Drafts drafts, Weapon weapon, String slot, List<Move> combo) {
		for (int i = 0; i < combo.size(); i++) attack(entries, drafts, weapon, Component.translatable("ucm.animator.slot." + slot, i + 1), combo.get(i));
	}

	private static void attack(List<Entry> entries, Drafts drafts, @Nullable Weapon weapon, Component slot, Move move) {
		Map<ResourceLocation, String> parts = new LinkedHashMap<>();
		for (Move.Phase phase : drafts.move(move).phases()) {
			if (phase.played() != null && drafts.canOpen(phase.played())) parts.putIfAbsent(phase.played(), phase.name());
		}
		if (parts.isEmpty()) return;
		Component group = weapon == null ? Component.translatable("ucm.animator.group.attacks") : Component.literal(weaponName(drafts, weapon.id()));
		ResourceLocation of = weapon == null ? null : weapon.id();
		entries.add(new Entry(parts.keySet().iterator().next(), move.id(), of, group, slot, null, null));
		if (parts.size() > 1) parts.forEach((id, phase) -> entries.add(new Entry(id, move.id(), of, group, slot, phase, null)));
	}

	private static String weaponName(Drafts drafts, ResourceLocation id) {
		boolean twice = drafts.weapons().stream().anyMatch(other -> !other.id().equals(id) && other.id().getPath().equals(id.getPath()));
		return twice ? id.toString() : id.getPath();
	}

	String namespace() {
		if (phase != null) return id.getNamespace();
		if (goal != null) return goal.goal().getNamespace();
		return (move != null ? move : id).getNamespace();
	}

	boolean plays(Entry other) {
		return id.equals(other.id) && (move != null || goal != null) && Objects.equals(move, other.move) && Objects.equals(goal, other.goal);
	}

	boolean samePart(Entry other) {
		return plays(other) && group.equals(other.group) && slot.equals(other.slot);
	}

	Component label(Drafts drafts) {
		if (goal != null && "".equals(phase)) return Component.literal(id.getPath());
		return phase == null ? title(drafts) : Component.translatable("ucm.animator.attack", phase, id.getPath());
	}

	Component title(Drafts drafts) {
		Component by = move != null && weapon == null ? drafts.moveName(move) : slot;
		if (phase != null && !phase.isEmpty()) return Component.translatable("ucm.animator.attack", by, phase);
		return move == null || weapon == null ? by : Component.translatable("ucm.animator.attack", slot, drafts.moveName(move));
	}
}
