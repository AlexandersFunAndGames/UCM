package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

record Entry(ResourceLocation id, ResourceLocation file, String name, @Nullable ResourceLocation move, Component group, Component label) {
	static List<Entry> all() {
		Map<ResourceLocation, Entry> fitting = new TreeMap<>();
		new TreeMap<>(ClientAnimations.files()).forEach((file, json) -> {
			if (!(json instanceof JsonObject object) || !(object.get("animations") instanceof JsonObject list)) return;
			for (String name : list.keySet()) {
				Animation animation = Animations.parse(file, name, list.get(name));
				if (animation == null || !PreviewPlayer.BONES.containsAll(animation.bones().keySet())) continue;
				fitting.putIfAbsent(animation.id(), new Entry(animation.id(), file, name, null, Component.translatable("ucm.animator.group.animations"), Component.literal(animation.id().toString())));
			}
		});
		Moves moves = ClientMoves.moves();
		Weapon held = moves.weapon(Minecraft.getInstance().player.getMainHandItem());
		Set<Entry> entries = new LinkedHashSet<>();
		List<Weapon> weapons = new ArrayList<>(moves.weapons());
		weapons.sort(Comparator.comparing((Weapon weapon) -> weapon != held).thenComparing(Weapon::id));
		for (Weapon weapon : weapons) {
			Component group = Component.literal(weapon.id().getPath());
			combo(entries, fitting, group, "attack", weapon.attacks());
			combo(entries, fitting, group, "sprint", weapon.sprint());
			combo(entries, fitting, group, "jump", weapon.jump());
			combo(entries, fitting, group, "air", weapon.air());
			combo(entries, fitting, group, "sneak", weapon.sneak());
			new TreeMap<>(weapon.keys()).forEach((key, move) -> attack(entries, fitting, group, Component.translatable("ucm.animator.slot.key", key), move));
		}
		Set<ResourceLocation> grouped = entries.stream().map(Entry::move).collect(Collectors.toSet());
		for (Move move : new TreeMap<>(moves.moves()).values()) {
			if (!grouped.contains(move.id())) attack(entries, fitting, Component.translatable("ucm.animator.group.attacks"), Component.literal(move.id().getPath()), move);
		}
		Set<ResourceLocation> played = entries.stream().map(Entry::id).collect(Collectors.toSet());
		fitting.values().stream().filter(entry -> !played.contains(entry.id())).forEach(entries::add);
		return List.copyOf(entries);
	}

	private static void combo(Set<Entry> entries, Map<ResourceLocation, Entry> fitting, Component group, String slot, List<Move> combo) {
		for (int i = 0; i < combo.size(); i++) attack(entries, fitting, group, Component.translatable("ucm.animator.slot." + slot, i + 1), combo.get(i));
	}

	private static void attack(Set<Entry> entries, Map<ResourceLocation, Entry> fitting, Component group, Component slot, Move move) {
		for (Move.Phase phase : move.phases()) {
			if (phase.animation() != null) attack(entries, fitting.get(phase.animation()), group, slot, move, "ucm.animator.attack");
			if (phase.firstPerson() != null) attack(entries, fitting.get(phase.firstPerson()), group, slot, move, "ucm.animator.attack.first_person");
		}
	}

	private static void attack(Set<Entry> entries, @Nullable Entry entry, Component group, Component slot, Move move, String label) {
		if (entry != null) entries.add(new Entry(entry.id(), entry.file(), entry.name(), move.id(), group, Component.translatable(label, slot, entry.id().getPath())));
	}
}
