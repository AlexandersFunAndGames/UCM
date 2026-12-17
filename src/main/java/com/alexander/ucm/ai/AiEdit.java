package com.alexander.ucm.ai;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.mixin.DrownedAccessor;
import com.alexander.ucm.mixin.MobAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.DoorInteractGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.GoalUtils;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AiEdit {
	final ResourceLocation file;
	final EntityFilter filter;
	final List<String> remove;
	final Map<String, Integer> priorities;
	final Map<PathType, Float> malus;
	@Nullable
	final Boolean openDoors;
	@Nullable
	final Boolean passDoors;
	@Nullable
	final Boolean canFloat;
	private final Map<EntityType<?>, Set<String>> warned = new IdentityHashMap<>();

	public AiEdit(ResourceLocation file, EntityFilter filter, List<String> remove, Map<String, Integer> priorities, Map<PathType, Float> malus,
			@Nullable Boolean openDoors, @Nullable Boolean passDoors, @Nullable Boolean canFloat) {
		this.file = file;
		this.filter = filter;
		this.remove = remove;
		this.priorities = priorities;
		this.malus = malus;
		this.openDoors = openDoors;
		this.passDoors = passDoors;
		this.canFloat = canFloat;
	}

	public boolean matches(EntityType<?> type) {
		return filter.test(type);
	}

	public static void apply(Mob mob, Scripts scripts) {
		List<AiEdit> edits = scripts.ai(mob.getType());
		if (edits.isEmpty()) return;
		Originals originals = new Originals(edits, navigations(mob));
		((AiMob) mob).ucm$setAiOriginals(originals);
		for (AiEdit edit : edits) {
			for (String name : edit.editGoals(mob, originals)) {
				edit.warn(mob, name, "UCM ai {} found no goal named {} on {} right now");
			}
			edit.editNavigation(mob, originals);
		}
		addDoorGoal(mob, originals);
	}

	public static void reapply(Mob mob) {
		Originals originals = ((AiMob) mob).ucm$aiOriginals();
		if (originals == null) return;
		for (AiEdit edit : originals.edits) {
			edit.editGoals(mob, originals);
			edit.editNavigation(mob, originals);
		}
		addDoorGoal(mob, originals);
	}

	public static void restore(Mob mob) {
		Originals originals = ((AiMob) mob).ucm$aiOriginals();
		if (originals == null) return;
		((AiMob) mob).ucm$setAiOriginals(null);
		for (Saved saved : originals.removed) {
			saved.selector().addGoal(saved.priority(), saved.goal());
		}
		for (Saved saved : originals.moved) {
			if (saved.selector().getAvailableGoals().stream().noneMatch(wrapped -> wrapped.getGoal() == saved.goal())) continue;
			saved.selector().removeGoal(saved.goal());
			saved.selector().addGoal(saved.priority(), saved.goal());
		}
		Map<PathType, Float> current = ((MobAccessor) mob).ucm$getPathfindingMalus();
		originals.malus.forEach((type, value) -> {
			if (value == null) current.remove(type);
			else current.put(type, value);
		});
		if (originals.doorGoal != null) mob.goalSelector.removeGoal(originals.doorGoal);
		for (Nav nav : originals.navs) {
			NodeEvaluator nodes = nav.navigation.getNodeEvaluator();
			if (nav.openDoors != null) nodes.setCanOpenDoors(nav.openDoors);
			if (nav.passDoors != null) nodes.setCanPassDoors(nav.passDoors);
			if (nav.canFloat != null) nav.navigation.setCanFloat(nav.canFloat);
		}
		if (mob instanceof AbstractSkeleton skeleton) skeleton.reassessWeaponGoal();
	}

	@Nullable
	public static Originals originals(Mob mob) {
		return ((AiMob) mob).ucm$aiOriginals();
	}

	private List<String> editGoals(Mob mob, Originals originals) {
		List<String> missed = new ArrayList<>();
		for (String name : remove) {
			boolean hit = originals.removed.stream().anyMatch(saved -> named(saved.goal(), name));
			for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
				for (WrappedGoal wrapped : matching(selector, name)) {
					hit = true;
					save(originals.removed, selector, wrapped);
					selector.removeGoal(wrapped.getGoal());
				}
			}
			if (!hit) missed.add(name);
		}
		for (Map.Entry<String, Integer> entry : priorities.entrySet()) {
			boolean hit = originals.removed.stream().anyMatch(saved -> named(saved.goal(), entry.getKey()));
			for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
				for (WrappedGoal wrapped : matching(selector, entry.getKey())) {
					hit = true;
					if (wrapped.getPriority() == entry.getValue()) continue;
					save(originals.moved, selector, wrapped);
					selector.removeGoal(wrapped.getGoal());
					selector.addGoal(entry.getValue(), wrapped.getGoal());
				}
			}
			if (!hit) missed.add(entry.getKey());
		}
		return missed;
	}

	private void editNavigation(Mob mob, Originals originals) {
		Map<PathType, Float> current = ((MobAccessor) mob).ucm$getPathfindingMalus();
		malus.forEach((type, value) -> {
			if (!originals.malus.containsKey(type)) originals.malus.put(type, current.get(type));
			mob.setPathfindingMalus(type, value);
		});
		// vindicators set it every tick
		boolean vindicator = mob instanceof Vindicator && openDoors != null;
		if (vindicator) warn(mob, "can_open_doors", "UCM ai {} can't change {} on {}, it resets that every tick");
		for (Nav nav : originals.navs) {
			NodeEvaluator nodes = nav.navigation.getNodeEvaluator();
			boolean doors = nav.navigation instanceof GroundPathNavigation || nav.navigation instanceof FlyingPathNavigation;
			if (doors && !vindicator && openDoors != null) {
				if (nav.openDoors == null) nav.openDoors = nodes.canOpenDoors();
				nodes.setCanOpenDoors(openDoors);
			}
			if (doors && passDoors != null) {
				if (nav.passDoors == null) nav.passDoors = nodes.canPassDoors();
				nodes.setCanPassDoors(passDoors);
			}
			if (canFloat != null) {
				if (nav.canFloat == null) nav.canFloat = nav.navigation.canFloat();
				nav.navigation.setCanFloat(canFloat);
			}
		}
	}

	private void warn(Mob mob, String name, String message) {
		if (warned.computeIfAbsent(mob.getType(), type -> new HashSet<>()).add(name)) {
			Constants.LOGGER.warn(message, file, name, BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()));
		}
	}

	private static void addDoorGoal(Mob mob, Originals originals) {
		if (originals.doorGoal != null || !GoalUtils.hasGroundPathNavigation(mob) || mob instanceof Vindicator) return;
		Boolean open = null;
		for (AiEdit edit : originals.edits) {
			if (edit.openDoors != null) open = edit.openDoors;
		}
		if (!Boolean.TRUE.equals(open)) return;
		if (mob.goalSelector.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.getGoal() instanceof DoorInteractGoal)) return;
		originals.doorGoal = new OpenDoorGoal(mob, true);
		mob.goalSelector.addGoal(1, originals.doorGoal);
	}

	// drowned swap between these two as they swim
	private static List<PathNavigation> navigations(Mob mob) {
		if (mob instanceof Drowned drowned) return List.of(((DrownedAccessor) drowned).ucm$groundNavigation(), ((DrownedAccessor) drowned).ucm$waterNavigation());
		return List.of(mob.getNavigation());
	}

	private static List<WrappedGoal> matching(GoalSelector selector, String name) {
		return selector.getAvailableGoals().stream().filter(wrapped -> !(wrapped.getGoal() instanceof ScriptGoal) && named(wrapped.getGoal(), name)).toList();
	}

	private static boolean named(Goal goal, String name) {
		return goal.getClass().getSimpleName().equals(name) || goal.getClass().getName().equals(name);
	}

	private static void save(List<Saved> list, GoalSelector selector, WrappedGoal wrapped) {
		if (list.stream().noneMatch(saved -> saved.goal() == wrapped.getGoal())) list.add(new Saved(selector, wrapped.getGoal(), wrapped.getPriority()));
	}

	public record Saved(GoalSelector selector, Goal goal, int priority) {
	}

	private static final class Nav {
		final PathNavigation navigation;
		@Nullable
		Boolean openDoors;
		@Nullable
		Boolean passDoors;
		@Nullable
		Boolean canFloat;

		Nav(PathNavigation navigation) {
			this.navigation = navigation;
		}
	}

	public static final class Originals {
		final List<AiEdit> edits;
		final List<Nav> navs;
		final List<Saved> removed = new ArrayList<>();
		final List<Saved> moved = new ArrayList<>();
		final Map<PathType, Float> malus = new EnumMap<>(PathType.class);
		@Nullable
		OpenDoorGoal doorGoal;

		Originals(List<AiEdit> edits, List<PathNavigation> navigations) {
			this.edits = edits;
			navs = navigations.stream().map(Nav::new).toList();
		}

		public List<Saved> removed() {
			return removed;
		}
	}
}
