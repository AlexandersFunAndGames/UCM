package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.MobAttack;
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

// loose is a plain animation, not an attack or one of the mob's own
record Entry(ResourceLocation id, Component group, Component slot, @Nullable String phase, @Nullable MobAttack goal, boolean loose) {
	static List<Entry> all(Drafts drafts) {
		return drafts.animations().stream().map(Entry::animation).toList();
	}

	private static Entry animation(ResourceLocation id) {
		return new Entry(id, Component.translatable("ucm.animator.group.animations"), Component.literal(id.toString()), null, null, true);
	}

	static List<Entry> all(EntityType<?> mob, List<MobAttack> attacks, Drafts drafts) {
		List<Entry> entries = attacks(mob, attacks, drafts);
		List<MobAttack> goals = entries.stream().map(Entry::goal).distinct().toList();
		for (ResourceLocation id : drafts.animations()) {
			if (goals.stream().noneMatch(goal -> goal.plays(id))) entries.add(animation(id));
		}
		String from = EntityType.getKey(mob).getNamespace();
		String modName = ModList.get().getModContainerById(from).map(container -> container.getModInfo().getDisplayName().strip()).orElse(from);
		Component mod = Component.translatable("ucm.animator.group.native", modName);
		drafts.originals().entrySet().stream().sorted(Comparator.comparing(original -> !Native.loops(original.getValue())))
			.forEach(original -> entries.add(new Entry(original.getKey(), mod, Native.name(original.getValue()), null, null, false)));
		return entries;
	}

	static List<Entry> attacks(EntityType<?> mob, List<MobAttack> attacks, Drafts drafts) {
		List<Entry> entries = new ArrayList<>();
		Component group = Component.translatable("ucm.animator.group.mob");
		for (MobAttack attack : attacks) {
			if (!attack.types().contains(mob)) continue;
			Map<ResourceLocation, String> parts = new LinkedHashMap<>();
			for (MobAttack.Phase phase : attack.phases()) {
				phase.animations().stream().filter(drafts::canOpen).forEach(id -> parts.putIfAbsent(id, phase.name()));
			}
			if (parts.isEmpty()) continue;
			String name = slotName(attack.goal());
			boolean shared = attacks.stream().anyMatch(other -> other.types().contains(mob) && slotName(other.goal()).equals(name)
				&& !other.goal().getNamespace().equals(attack.goal().getNamespace()));
			Component slot = shared ? Component.translatable("ucm.animator.namespace", name, attack.goal().getNamespace()) : Component.literal(name);
			entries.add(new Entry(parts.keySet().iterator().next(), group, slot, null, attack, false));
			if (parts.size() > 1) parts.forEach((id, phase) -> entries.add(new Entry(id, group, slot, phase, attack, false)));
		}
		return entries;
	}

	private static String slotName(ResourceLocation goal) {
		return goal.getPath().substring(goal.getPath().indexOf('/') + 1);
	}

	boolean plays(Entry other) {
		return id.equals(other.id) && goal != null && goal.equals(other.goal);
	}

	boolean samePart(Entry other) {
		return plays(other) && group.equals(other.group) && slot.equals(other.slot);
	}

	Component label() {
		if (goal != null && "".equals(phase)) return Component.literal(id.getPath());
		return phase == null ? title() : Component.translatable("ucm.animator.attack", phase, id.getPath());
	}

	Component title() {
		return phase == null || phase.isEmpty() ? slot : Component.translatable("ucm.animator.attack", slot, phase);
	}
}
