package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

record Entry(ResourceLocation id, @Nullable ResourceLocation move, Component group, Component slot, @Nullable String phase) {
	static List<Entry> all(Moves moves, Collection<ResourceLocation> animations) {
		Weapon held = moves.weapon(Minecraft.getInstance().player.getMainHandItem());
		List<Entry> entries = new ArrayList<>();
		List<Weapon> weapons = new ArrayList<>(moves.weapons());
		weapons.sort(Comparator.comparing((Weapon weapon) -> weapon != held).thenComparing(Weapon::id));
		for (Weapon weapon : weapons) {
			Component group = Component.literal(weapon.id().getPath());
			combo(entries, animations, group, "attack", weapon.attacks());
			combo(entries, animations, group, "sprint", weapon.sprint());
			combo(entries, animations, group, "jump", weapon.jump());
			combo(entries, animations, group, "air", weapon.air());
			combo(entries, animations, group, "sneak", weapon.sneak());
			new TreeMap<>(weapon.keys()).forEach((key, move) -> attack(entries, animations, group, Component.translatable("ucm.animator.slot.key", key), move));
		}
		Set<ResourceLocation> grouped = entries.stream().map(Entry::move).collect(Collectors.toSet());
		for (Move move : new TreeMap<>(moves.moves()).values()) {
			if (!grouped.contains(move.id())) attack(entries, animations, Component.translatable("ucm.animator.group.attacks"), Component.literal(move.id().getPath()), move);
		}
		Set<ResourceLocation> played = moves.moves().values().stream().flatMap(move -> move.phases().stream()).flatMap(phase -> Stream.of(phase.animation(), phase.firstPerson())).collect(Collectors.toSet());
		for (ResourceLocation id : animations) {
			if (!played.contains(id)) entries.add(new Entry(id, null, Component.translatable("ucm.animator.group.animations"), Component.literal(id.toString()), null));
		}
		return entries;
	}

	private static void combo(List<Entry> entries, Collection<ResourceLocation> animations, Component group, String slot, List<Move> combo) {
		for (int i = 0; i < combo.size(); i++) attack(entries, animations, group, Component.translatable("ucm.animator.slot." + slot, i + 1), combo.get(i));
	}

	private static void attack(List<Entry> entries, Collection<ResourceLocation> animations, Component group, Component slot, Move move) {
		Map<ResourceLocation, String> parts = new LinkedHashMap<>();
		for (Move.Phase phase : move.phases()) {
			if (phase.played() != null && animations.contains(phase.played())) parts.putIfAbsent(phase.played(), phase.name());
		}
		if (parts.isEmpty()) return;
		entries.add(new Entry(parts.keySet().iterator().next(), move.id(), group, slot, null));
		if (parts.size() > 1) parts.forEach((id, phase) -> entries.add(new Entry(id, move.id(), group, slot, phase)));
	}

	boolean plays(Entry other) {
		return id.equals(other.id) && move != null && move.equals(other.move);
	}

	boolean samePart(Entry other) {
		return plays(other) && group.equals(other.group) && slot.equals(other.slot);
	}

	Component label() {
		return phase == null ? title() : Component.translatable("ucm.animator.attack", phase, id.getPath());
	}

	Component title() {
		if (phase != null) return Component.translatable("ucm.animator.attack", slot, phase);
		return move == null || slot.getString().equals(move.getPath()) ? slot : Component.translatable("ucm.animator.attack", slot, move.getPath());
	}
}
