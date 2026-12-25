package com.alexander.ucm.ai;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.mixin.BrainAccessor;
import com.alexander.ucm.mixin.DrownedAccessor;
import com.alexander.ucm.mixin.GateBehaviorAccessor;
import com.alexander.ucm.mixin.MobAccessor;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.DoNothing;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.behavior.OneShot;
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
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import org.slf4j.helpers.MessageFormatter;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AiEdit {
	final ResourceLocation file;
	final EntityFilter filter;
	final List<String> remove;
	final List<String> brain;
	final Map<Activity, Activities.Edit> activities;
	final Map<String, Integer> priorities;
	final Map<PathType, Float> malus;
	@Nullable
	final Boolean openDoors;
	@Nullable
	final Boolean passDoors;
	@Nullable
	final Boolean canFloat;
	private final Map<EntityType<?>, Set<String>> warned = new IdentityHashMap<>();
	private final List<LoadError> warnings;

	public AiEdit(ResourceLocation file, EntityFilter filter, List<String> remove, List<String> brain,
			Map<Activity, Activities.Edit> activities, Map<String, Integer> priorities, Map<PathType, Float> malus,
				@Nullable Boolean openDoors, @Nullable Boolean passDoors, @Nullable Boolean canFloat, List<LoadError> warnings) {
		this.file = file;
		this.filter = filter;
		this.remove = remove;
		this.brain = brain;
		this.activities = activities;
		this.priorities = priorities;
		this.malus = malus;
		this.openDoors = openDoors;
		this.passDoors = passDoors;
		this.canFloat = canFloat;
		this.warnings = warnings;
	}

	public boolean matches(EntityType<?> type) {
		return filter.test(type);
	}

	public static void apply(Mob mob, Scripts scripts) {
		List<AiEdit> edits = scripts.ai(mob.getType());
		if (edits.isEmpty()) return;
		Originals originals = new Originals(edits, navigations(mob));
		((AiMob) mob).ucm$setAiOriginals(originals);
		Map<Goal, Integer> priorities = new HashMap<>();
		for (AiEdit edit : edits) {
			for (String name : edit.editGoals(mob, originals, priorities)) {
				edit.warn(mob, name, "found no goal named {} on {} right now");
			}
			edit.editNavigation(mob, originals);
		}
		move(mob, originals, priorities);
		addDoorGoal(mob, originals);
		if (originals.editsBrain) editBrain(mob, originals);
		if (originals.activities != null) originals.activities.attach(mob, mob.getBrain());
	}

	@SuppressWarnings("unchecked")
	private static void editBrain(Mob mob, Originals originals) {
		Set<String> matched = originals.match(mob.getBrain());
		for (AiEdit edit : originals.edits) {
			for (String name : edit.brain) {
				if (!matched.contains(name)) edit.warn(mob, name, "found no brain behavior named {} on {} right now");
			}
		}
		originals.unsupported.forEach((name, edit) -> edit.warn(mob, name, "can't remove {} on {}, that behavior doesn't go through the usual start path"));
		ServerLevel level = (ServerLevel) mob.level();
		for (BehaviorControl<?> behavior : originals.blocked) {
			if (behavior.getStatus() == Behavior.Status.RUNNING) ((BehaviorControl<LivingEntity>) behavior).doStop(level, mob, level.getGameTime());
		}
	}

	public static boolean removed(LivingEntity entity, BehaviorControl<?> behavior) {
		if (!(entity instanceof AiMob mob)) return false;
		Originals originals = mob.ucm$aiOriginals();
		if (originals == null || !originals.editsBrain) return false;
		if (originals.brain != entity.getBrain()) originals.match(entity.getBrain());
		return originals.blocked.contains(behavior);
	}

	public static String name(Goal goal) {
		if (goal instanceof ScriptGoal script) return script.script().file().toString();
		return goal.getClass().getSimpleName().isEmpty() ? goal.getClass().getName() : goal.getClass().getSimpleName();
	}

	public static String name(BehaviorControl<?> behavior) {
		if (behavior instanceof ScriptBehavior script) return script.file().toString();
		Class<?> type = type(behavior);
		return type.getSimpleName().isEmpty() ? type.getName() : type.getSimpleName();
	}

	public record Listed(Activity activity, int priority, BehaviorControl<?> behavior, String shown) {
	}

	public static List<Listed> behaviors(Mob mob) {
		Map<Activity, List<Listed>> byActivity = new LinkedHashMap<>();
		var byPriority = ((BrainAccessor) mob.getBrain()).ucm$behaviors();
		byPriority.forEach((priority, activities) -> activities.forEach((activity, behaviors) -> {
			List<Listed> section = byActivity.computeIfAbsent(activity, key -> new ArrayList<>());
			behaviors.forEach(behavior -> list(section, activity, priority, behavior, ""));
		}));
		return byActivity.values().stream().flatMap(List::stream).toList();
	}

	private static void list(List<Listed> section, Activity activity, int priority, BehaviorControl<?> behavior, String parent) {
		String shown = parent + name(behavior);
		section.add(new Listed(activity, priority, behavior, shown));
		for (BehaviorControl<?> child : children(behavior)) list(section, activity, priority, child, shown + " > ");
	}

	public static Iterable<BehaviorControl<?>> children(BehaviorControl<?> behavior) {
		if (behavior instanceof GateBehavior<?> gate) return ((GateBehaviorAccessor) gate).ucm$behaviors();
		if (behavior instanceof BuiltBehavior built && built.ucm$children() != null) return built.ucm$children();
		return List.of();
	}

	private static Class<?> type(BehaviorControl<?> behavior) {
		return behavior instanceof BuiltBehavior built && built.ucm$builder() != null ? built.ucm$builder() : behavior.getClass();
	}

	private static boolean named(BehaviorControl<?> behavior, Activity activity, String name) {
		// file ids contain slashes too, try the whole name first
		if (behavior instanceof ScriptBehavior script && name.equals(script.file().toString())) return true;
		int slash = name.indexOf('/');
		if (slash >= 0) {
			String prefix = name.substring(0, slash);
			ResourceLocation id = BuiltInRegistries.ACTIVITY.getKey(activity);
			if (!prefix.equals(activity.getName()) && (id == null || !prefix.equals(id.toString()))) return false;
			name = name.substring(slash + 1);
		}
		if (behavior instanceof ScriptBehavior script) return name.equals(script.file().toString());
		Class<?> type = type(behavior);
		return type.getSimpleName().equals(name) || type.getName().equals(name);
	}

	// skeletons and converted zombies redo goals or door flags
	public static void reapply(Mob mob) {
		Originals originals = ((AiMob) mob).ucm$aiOriginals();
		if (originals == null) return;
		Map<Goal, Integer> priorities = new HashMap<>();
		for (AiEdit edit : originals.edits) {
			edit.editGoals(mob, originals, priorities);
			edit.editNavigation(mob, originals);
		}
		move(mob, originals, priorities);
		addDoorGoal(mob, originals);
	}

	public static void restore(Mob mob) {
		Originals originals = ((AiMob) mob).ucm$aiOriginals();
		if (originals == null) return;
		((AiMob) mob).ucm$setAiOriginals(null);
		if (originals.activities != null) originals.activities.detach();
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

	private List<String> editGoals(Mob mob, Originals originals, Map<Goal, Integer> wanted) {
		List<String> missed = new ArrayList<>();
		for (String name : remove) {
			boolean found = originals.removed.stream().anyMatch(saved -> named(saved.goal(), name));
			for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
				for (WrappedGoal wrapped : matching(selector, name)) {
					found = true;
					save(originals.removed, selector, wrapped);
					selector.removeGoal(wrapped.getGoal());
				}
			}
			if (!found) missed.add(name);
		}
		for (Map.Entry<String, Integer> entry : priorities.entrySet()) {
			boolean found = originals.removed.stream().anyMatch(saved -> named(saved.goal(), entry.getKey()));
			for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
				for (WrappedGoal wrapped : matching(selector, entry.getKey())) {
					found = true;
					wanted.put(wrapped.getGoal(), entry.getValue());
				}
			}
			if (!found) missed.add(entry.getKey());
		}
		return missed;
	}

	// moving a running goal stops it, only move when the priority really changes
	private static void move(Mob mob, Originals originals, Map<Goal, Integer> priorities) {
		for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
			for (WrappedGoal wrapped : List.copyOf(selector.getAvailableGoals())) {
				Integer priority = priorities.get(wrapped.getGoal());
				if (priority == null || priority == wrapped.getPriority()) continue;
				save(originals.moved, selector, wrapped);
				selector.removeGoal(wrapped.getGoal());
				selector.addGoal(priority, wrapped.getGoal());
			}
		}
	}

	private void editNavigation(Mob mob, Originals originals) {
		Map<PathType, Float> current = ((MobAccessor) mob).ucm$getPathfindingMalus();
		malus.forEach((type, value) -> {
			if (!originals.malus.containsKey(type)) originals.malus.put(type, current.get(type));
			mob.setPathfindingMalus(type, value);
		});
		// vindicators set it every tick
		boolean vindicator = mob instanceof Vindicator && openDoors != null;
		if (vindicator) warn(mob, "can_open_doors", "can't change {} on {}, it resets that every tick");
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

	void warn(Mob mob, String name, String message) {
		if (warned.computeIfAbsent(mob.getType(), type -> new HashSet<>()).add(name)) {
			ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
			String text = MessageFormatter.arrayFormat(message, new Object[]{name, type}).getMessage();
			Constants.LOGGER.warn("UCM ai {} {}", file, text);
			warnings.add(new LoadError(file, "", text));
		}
	}

	// the door flag only changes pathfinding, a goal has to open it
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
		if (mob instanceof Drowned drowned) {
			return List.of(((DrownedAccessor) drowned).ucm$groundNavigation(), ((DrownedAccessor) drowned).ucm$waterNavigation());
		}
		return List.of(mob.getNavigation());
	}

	private static List<WrappedGoal> matching(GoalSelector selector, String name) {
		return selector.getAvailableGoals().stream().filter(wrapped -> named(wrapped.getGoal(), name)).toList();
	}

	private static boolean named(Goal goal, String name) {
		if (goal instanceof ScriptGoal script) return name.equals(script.script().file().toString());
		return goal.getClass().getSimpleName().equals(name) || goal.getClass().getName().equals(name);
	}

	private static void save(List<Saved> list, GoalSelector selector, WrappedGoal wrapped) {
		if (list.stream().noneMatch(saved -> saved.goal() == wrapped.getGoal())) list.add(new Saved(selector, wrapped.getGoal(), wrapped.getPriority()));
	}

	public record Saved(GoalSelector selector, Goal goal, int priority) {
	}

	// never saved, a loaded mob gets the edits again on join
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
		final boolean editsBrain;
		final Set<BehaviorControl<?>> blocked = Collections.newSetFromMap(new IdentityHashMap<>());
		final Map<String, AiEdit> unsupported = new HashMap<>();
		@Nullable
		Brain<?> brain;
		@Nullable
		final Activities activities;

		Originals(List<AiEdit> edits, List<PathNavigation> navigations) {
			this.edits = edits;
			navs = navigations.stream().map(Nav::new).toList();
			editsBrain = edits.stream().anyMatch(edit -> !edit.brain.isEmpty());
			activities = edits.stream().anyMatch(edit -> !edit.activities.isEmpty()) ? new Activities(edits) : null;
		}

		private Set<String> match(Brain<?> current) {
			brain = current;
			blocked.clear();
			unsupported.clear();
			Set<String> matched = new HashSet<>();
			for (Map<Activity, Set<BehaviorControl<?>>> activities : ((BrainAccessor) current).ucm$behaviors().values()) {
				activities.forEach((activity, behaviors) -> behaviors.forEach(behavior -> match(behavior, activity, matched)));
			}
			return matched;
		}

		private void match(BehaviorControl<?> behavior, Activity activity, Set<String> matched) {
			for (AiEdit edit : edits) {
				for (String name : edit.brain) {
					if (!named(behavior, activity, name)) continue;
					boolean usual = behavior instanceof Behavior<?> || behavior instanceof OneShot<?> || behavior instanceof GateBehavior<?>
						|| behavior instanceof DoNothing || behavior instanceof ScriptBehavior;
					if (!usual) {
						unsupported.put(name, edit);
						continue;
					}
					blocked.add(behavior);
					matched.add(name);
				}
			}
			for (BehaviorControl<?> child : children(behavior)) match(child, activity, matched);
		}

		public List<Saved> removed() {
			return removed;
		}

		public List<Saved> moved() {
			return moved;
		}

		@Nullable
		public Activities activities() {
			return activities;
		}
	}
}
