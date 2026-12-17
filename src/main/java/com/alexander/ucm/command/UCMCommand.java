package com.alexander.ucm.command;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.Activities;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.ai.ScriptGoal;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.mixin.BrainAccessor;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.node.Text;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataStore;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.synchronization.SuggestionProviders;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior.Status;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.schedule.Activity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class UCMCommand {
	private static final int MAX_LINES = 50;

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
		dispatcher.register(Commands.literal(Constants.MOD_ID).requires(source -> source.hasPermission(2))
			.then(Commands.literal("errors").executes(c -> errors(c.getSource())))
			.then(Commands.literal("editor").executes(c -> editor(c.getSource())))
			.then(Commands.literal("data").then(Commands.argument("entity", EntityArgument.entity())
				.executes(c -> data(c.getSource(), EntityArgument.getEntity(c, "entity")))))
			.then(Commands.literal("goals").then(Commands.argument("entity", EntityArgument.entity())
				.executes(c -> goals(c.getSource(), EntityArgument.getEntity(c, "entity")))))
			.then(Commands.literal("native").then(Commands.argument("type", ResourceArgument.resource(context, Registries.ENTITY_TYPE))
				.suggests(SuggestionProviders.SUMMONABLE_ENTITIES)
				.executes(c -> nativeMoves(c.getSource(), ResourceArgument.getSummonableEntityType(c, "type").value())))));
	}

	private static int errors(CommandSourceStack source) {
		Scripts scripts = Scripts.current();
		List<ScriptEvent> failing = new ArrayList<>();
		for (Trigger trigger : Triggers.REGISTRY) {
			for (ScriptEvent event : scripts.events(trigger).all()) {
				if (event.failures() > 0) failing.add(event);
			}
		}
		List<GoalScript> failingGoals = scripts.goals().stream().filter(goal -> goal.failures() > 0).toList();
		source.sendSuccess(() -> Component.translatable("commands.ucm.errors", scripts.errors().size(), failing.size(), failingGoals.size()), false);
		List<Component> lines = new ArrayList<>();
		for (LoadError error : scripts.errors()) {
			lines.add(copyable(Component.literal(error.toString()), error.toString()));
		}
		for (ScriptEvent event : failing) {
			lines.add(copyable(Component.translatable("commands.ucm.errors.event", event.failures(), event.firstFailure()), event.firstFailure()));
		}
		for (GoalScript goal : failingGoals) {
			lines.add(copyable(Component.translatable("commands.ucm.errors.goal", goal.failures(), goal.firstFailure()), goal.firstFailure()));
		}
		for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
			Component line = lines.get(i);
			source.sendSuccess(() -> line, false);
		}
		if (lines.size() > MAX_LINES) source.sendSuccess(() -> Component.translatable("commands.ucm.errors.more", lines.size() - MAX_LINES), false);
		return lines.size();
	}

	private static int editor(CommandSourceStack source) throws CommandSyntaxException {
		PlatformHelper.getInstance().openEditor(source.getPlayerOrException(), EditorFiles.list(source.getServer()));
		return 1;
	}

	private static int data(CommandSourceStack source, Entity entity) {
		List<Component> lines = new ArrayList<>();
		DataStore store = PlatformHelper.getInstance().existingDataStore(entity);
		List<DataStore.Entry> entries = store == null ? List.of() : store.entries();
		for (DataStore.Entry entry : entries) {
			String key = entry.key().id().toString(), value = Text.format(entry.value());
			lines.add(entry.ticks() < 0
				? Component.translatable("commands.ucm.data.entry", key, value)
				: Component.translatable("commands.ucm.data.timed", key, value, Text.format(entry.ticks() / 20.0)));
		}
		Behaviors behaviors = PlatformHelper.getInstance().behaviors(entity);
		if (behaviors != null) {
			for (Behavior behavior : Behavior.values()) {
				Object value = behaviors.get(behavior);
				if (value == null) continue;
				lines.add(Component.translatable("commands.ucm.data.override", behavior.id(), behavior.type() == ValueType.STRING ? behavior.nameOf(value) : Text.format(value)));
			}
		}
		int overrides = lines.size() - entries.size();
		source.sendSuccess(() -> Component.translatable("commands.ucm.data", entity.getDisplayName(), entries.size(), overrides), false);
		lines.forEach(line -> source.sendSuccess(() -> line, false));
		return lines.size();
	}

	private static int goals(CommandSourceStack source, Entity entity) {
		if (!(entity instanceof Mob mob)) {
			source.sendFailure(Component.translatable("commands.ucm.goals.not_mob", entity.getDisplayName()));
			return 0;
		}
		List<Component> lines = new ArrayList<>();
		for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
			Component kind = selectorName(mob, selector);
			for (WrappedGoal wrapped : selector.getAvailableGoals()) {
				String flags = wrapped.getFlags().stream().map(flag -> flag.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
				lines.add(Component.translatable("commands.ucm.goals.entry", kind, wrapped.getPriority(), name(wrapped.getGoal()), flags,
					Component.translatable(wrapped.isRunning() ? "gui.yes" : "gui.no")));
			}
		}
		AiEdit.Originals originals = AiEdit.originals(mob);
		List<AiEdit.Saved> removed = originals == null ? List.of() : originals.removed();
		for (AiEdit.Saved saved : removed) {
			lines.add(Component.translatable("commands.ucm.goals.removed", selectorName(mob, saved.selector()), saved.priority(), name(saved.goal())));
		}
		source.sendSuccess(() -> Component.translatable("commands.ucm.goals", mob.getDisplayName(), lines.size() - removed.size(), removed.size()), false);
		lines.forEach(line -> source.sendSuccess(() -> line, false));
		return lines.size() + brain(source, mob);
	}

	private static int brain(CommandSourceStack source, Mob mob) {
		Brain<?> brain = mob.getBrain();
		Map<Integer, Map<Activity, Set<BehaviorControl<?>>>> byPriority = ((BrainAccessor) brain).ucm$behaviors();
		if (byPriority.isEmpty()) return 0;
		Map<Activity, List<Component>> byActivity = new LinkedHashMap<>();
		byPriority.forEach((priority, activities) -> activities.forEach((activity, behaviors) -> {
			List<Component> section = byActivity.computeIfAbsent(activity, key -> new ArrayList<>());
			behaviors.forEach(behavior -> behavior(section, mob, activity, priority, behavior, ""));
		}));
		List<Component> lines = new ArrayList<>();
		byActivity.values().forEach(lines::addAll);
		AiEdit.Originals originals = AiEdit.originals(mob);
		Activities edited = originals == null ? null : originals.activities();
		if (edited != null) {
			edited.removed().forEach(activity -> lines.add(Component.translatable("commands.ucm.goals.activity_removed", activity.getName())));
			edited.added().forEach(activity -> lines.add(Component.translatable("commands.ucm.goals.activity_added", activity.getName())));
		}
		brain.getMemories().forEach((type, value) -> value.ifPresent(memory ->
			lines.add(Component.translatable("commands.ucm.goals.memory", BuiltInRegistries.MEMORY_MODULE_TYPE.getKey(type).toString(), shortValue(memory.getValue())))));
		String active = brain.getActiveActivities().stream().map(Activity::getName).sorted().collect(Collectors.joining(", "));
		source.sendSuccess(() -> Component.translatable("commands.ucm.goals.brain", mob.getDisplayName(), active), false);
		lines.forEach(line -> source.sendSuccess(() -> line, false));
		return lines.size();
	}

	private static void behavior(List<Component> lines, Mob mob, Activity activity, int priority, BehaviorControl<?> behavior, String parent) {
		String name = parent + AiEdit.name(behavior);
		lines.add(AiEdit.removed(mob, behavior)
			? Component.translatable("commands.ucm.goals.behavior_removed", activity.getName(), priority, name)
			: Component.translatable("commands.ucm.goals.behavior", activity.getName(), priority, name, Component.translatable(behavior.getStatus() == Status.RUNNING ? "gui.yes" : "gui.no")));
		for (BehaviorControl<?> child : AiEdit.children(behavior)) behavior(lines, mob, activity, priority, child, name + " > ");
	}

	private static String shortValue(Object value) {
		String text = value instanceof Entity entity ? entity.getName().getString() : String.valueOf(value);
		return text.length() > 48 ? text.substring(0, 45) + "..." : text;
	}

	private static int nativeMoves(CommandSourceStack source, EntityType<?> type) {
		Entity entity = type.create(source.getLevel());
		if (entity == null) {
			source.sendFailure(Component.translatable("commands.ucm.native.failed", type.getDescription()));
			return 0;
		}
		List<NativeMoves.Move> moves = NativeMoves.list(entity);
		source.sendSuccess(() -> Component.translatable("commands.ucm.native", type.getDescription(), moves.size()), false);
		for (NativeMoves.Move move : moves) {
			String kind = move.kind().name().toLowerCase(Locale.ROOT);
			Component line = move.duration() < 0 ? Component.translatable("commands.ucm.native.entry", move.name(), kind)
				: Component.translatable("commands.ucm.native.timed", move.name(), kind, move.duration());
			source.sendSuccess(() -> line, false);
		}
		return moves.size();
	}

	private static Component selectorName(Mob mob, GoalSelector selector) {
		return Component.translatable(selector == mob.targetSelector ? "commands.ucm.goals.target" : "commands.ucm.goals.goal");
	}

	private static String name(Goal goal) {
		if (goal instanceof ScriptGoal script) return script.script().file().toString();
		return goal.getClass().getSimpleName().isEmpty() ? goal.getClass().getName() : goal.getClass().getSimpleName();
	}

	private static MutableComponent copyable(MutableComponent line, String text) {
		return line.withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, text))
			.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.copy.click"))));
	}

	private UCMCommand() {
	}
}
