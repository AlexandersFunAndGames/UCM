package com.alexander.ucm.ai;

import com.alexander.ucm.mixin.BrainAccessor;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.schedule.Activity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Activities {
	private static final Map<ResourceLocation, Activity> UNREGISTERED = new ConcurrentHashMap<>();

	private final Map<Activity, Owned> edits = new LinkedHashMap<>();
	private final List<Activity> placed = new ArrayList<>();
	private final Set<Activity> removed = Collections.newSetFromMap(new IdentityHashMap<>());
	private final List<Activity> order = new ArrayList<>();
	private final List<Activity> single = new ArrayList<>(1);
	@Nullable
	Brain<?> brain;

	Activities(List<AiEdit> files) {
		for (AiEdit file : files) {
			file.activities.forEach((activity, edit) -> edits.put(activity, new Owned(edit, file)));
		}
		edits.keySet().forEach(activity -> place(activity, new HashSet<>()));
	}

	private void place(Activity activity, Set<Activity> seen) {
		Owned owned = edits.get(activity);
		if (owned == null || owned.edit.anchor() == null || placed.contains(activity) || !seen.add(activity)) return;
		place(owned.edit.anchor(), seen);
		placed.add(activity);
	}

	// always the same instance, the brain's maps and sets match by identity
	public static Activity of(ResourceLocation id) {
		return BuiltInRegistries.ACTIVITY.getOptional(id).orElseGet(() -> UNREGISTERED.computeIfAbsent(id, key -> new Activity(key.toString())));
	}

	public static void follow(AiMob mob, Brain<?> brain) {
		AiEdit.Originals originals = mob.ucm$aiOriginals();
		if (originals == null || originals.activities == null || originals.activities.brain == brain) return;
		originals.activities.attach((Mob) mob, brain);
	}

	void attach(Mob mob, Brain<?> current) {
		brain = current;
		((AiBrain) current).ucm$setActivities(this);
		removed.clear();
		BrainAccessor access = (BrainAccessor) current;
		edits.forEach((activity, owned) -> {
			Edit edit = owned.edit;
			AiEdit file = owned.file;
			boolean addedAnchor = edit.anchor() != null && edits.get(edit.anchor()) instanceof Owned anchor && anchor.edit.added();
			if (edit.anchor() != null && !addedAnchor && !uses(access, edit.anchor())) {
				file.warn(mob, edit.anchor().getName(), "places an activity next to {}, which the brain of {} never uses");
			}
			if (edit.remove() && (activity.equals(access.ucm$defaultActivity()) || access.ucm$coreActivities().contains(activity))) {
				file.warn(mob, activity.getName(), "can't remove {} on {}, it's the brain's default or core activity");
			} else if (edit.remove()) {
				removed.add(activity);
			}
			if (edit.requires() == null) return;
			for (Pair<MemoryModuleType<?>, MemoryStatus> requirement : edit.requires()) {
				if (!current.checkMemory(requirement.getFirst(), MemoryStatus.REGISTERED)) {
					file.warn(mob, BuiltInRegistries.MEMORY_MODULE_TYPE.getKey(requirement.getFirst()).toString(),
						"requires memory {}, but the brain of {} never has it");
				}
			}
		});
	}

	static boolean uses(BrainAccessor brain, Activity activity) {
		return brain.ucm$requirements().containsKey(activity) || brain.ucm$behaviors().values().stream()
			.anyMatch(activities -> activities.containsKey(activity));
	}

	void detach() {
		if (brain != null) ((AiBrain) brain).ucm$setActivities(null);
		brain = null;
	}

	public List<Activity> order(List<Activity> asked) {
		order.clear();
		for (Activity activity : asked) {
			if (!removed.contains(activity)) order.add(activity);
		}
		for (int i = 0; i < placed.size(); i++) {
			Activity activity = placed.get(i);
			Edit edit = edits.get(activity).edit;
			if (!order.contains(edit.anchor()) || !edit.added() && !order.contains(activity)) continue;
			order.remove(activity);
			order.add(order.indexOf(edit.anchor()) + (edit.after() ? 1 : 0), activity);
		}
		return order;
	}

	public Activity pick(Brain<?> current, Activity asked) {
		single.clear();
		single.add(asked);
		List<Activity> options = order(single);
		for (int i = 0; i < options.size(); i++) {
			if (((BrainAccessor) current).ucm$requirementsMet(options.get(i))) return options.get(i);
		}
		return asked;
	}

	public boolean met(Brain<?> current, Activity activity, boolean vanilla) {
		if (removed.contains(activity)) return false;
		Owned owned = edits.get(activity);
		if (owned == null) return vanilla;
		Edit edit = owned.edit;
		if (edit.requires() == null) return vanilla || edit.added();
		for (int i = 0; i < edit.requires().size(); i++) {
			Pair<MemoryModuleType<?>, MemoryStatus> requirement = edit.requires().get(i);
			if (!current.checkMemory(requirement.getFirst(), requirement.getSecond())) return false;
		}
		return true;
	}

	public Set<Activity> removed() {
		return removed;
	}

	public List<Activity> added() {
		return edits.keySet().stream().filter(activity -> edits.get(activity).edit.added()).toList();
	}

	private record Owned(Edit edit, AiEdit file) {
	}

	public record Edit(boolean remove, @Nullable Activity anchor, boolean after, @Nullable List<Pair<MemoryModuleType<?>, MemoryStatus>> requires,
		boolean added) {
	}
}
