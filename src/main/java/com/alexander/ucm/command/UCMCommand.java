package com.alexander.ucm.command;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.Activities;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.ai.ScriptBehavior;
import com.alexander.ucm.ai.ScriptGoal;
import com.alexander.ucm.anim.AnimationEvent;
import com.alexander.ucm.anim.AnimationHitbox;
import com.alexander.ucm.anim.AnimationTicks;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.CanStart;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.node.Text;
import com.alexander.ucm.store.Behavior;
import com.alexander.ucm.store.Behaviors;
import com.alexander.ucm.store.DataStore;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.alexander.ucm.state.StateFile;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.synchronization.SuggestionProviders;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior.Status;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public final class UCMCommand {
	private static final int MAX_LINES = 50;

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
		dispatcher.register(Commands.literal(Constants.MOD_ID)
			.requires(source -> source.hasPermission(2) || source.getPlayer() != null && EditorFiles.allowed(source.getPlayer()))
			.then(Commands.literal("errors").executes(c -> errors(c.getSource())))
			.then(Commands.literal("editor").executes(c -> editor(c.getSource()))
				.then(Commands.literal("animations").executes(c -> animationEditor(c.getSource()))))
			.then(Commands.literal("attacks").executes(c -> attacks(c.getSource()))
				.then(Commands.literal("held").executes(c -> heldAttacks(c.getSource()))))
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
		scripts.states().values().stream().flatMap(StateFile::actions).filter(event -> event.failures() > 0).forEach(failing::add);
		List<AnimationEvent> failingKeyframes = scripts.animationEvents().values().stream().flatMap(List::stream)
			.filter(event -> event.failures() > 0).toList();
		List<AnimationTicks> failingTicks = scripts.animationTicks().values().stream().flatMap(List::stream).filter(row -> row.failures() > 0).toList();
		List<AnimationHitbox> failingHitboxes = scripts.animationHitboxes().values().stream().flatMap(List::stream)
			.filter(hitbox -> hitbox.failures() > 0).toList();
		List<GoalScript> failingGoals = scripts.goals().stream().filter(goal -> goal.failures() > 0).toList();
		List<Attack> failingAttacks = scripts.attacks().attacks().values().stream()
			.filter(attack -> attack.start().failures() > 0 || attack.canStart() != null && attack.canStart().failures() > 0).toList();
		List<LoadError> errors = scripts.errorsWithoutTies(), warnings = scripts.warnings();
		int rows = failing.size() + failingKeyframes.size() + failingTicks.size() + failingHitboxes.size();
		List<Component> lines = new ArrayList<>();
		for (LoadError error : errors) {
			lines.add(copyable(Component.literal(error.toString()), error.toString()));
		}
		for (ScriptEvent event : failing) {
			lines.add(eventFailure(event.failures(), event.firstFailure()));
		}
		for (AnimationEvent event : failingKeyframes) {
			lines.add(eventFailure(event.failures(), event.firstFailure()));
		}
		for (AnimationTicks row : failingTicks) {
			lines.add(eventFailure(row.failures(), row.firstFailure()));
		}
		for (AnimationHitbox hitbox : failingHitboxes) {
			lines.add(eventFailure(hitbox.failures(), hitbox.firstFailure()));
		}
		for (GoalScript goal : failingGoals) {
			lines.add(copyable(Component.translatable("commands.ucm.errors.goal", goal.failures(), goal.firstFailure()), goal.firstFailure()));
		}
		for (Attack attack : failingAttacks) {
			Attack.Start start = attack.start();
			if (start.failures() > 0) lines.add(attackFailure(attack, start.failures(), start.firstFailure()));
			CanStart check = attack.canStart();
			if (check != null && check.failures() > 0) lines.add(attackFailure(attack, check.failures(), check.firstFailure()));
		}
		for (LoadError warning : warnings) {
			lines.add(copyable(Component.literal(warning.toString()).withStyle(ChatFormatting.YELLOW), warning.toString()));
		}
		if (lines.isEmpty()) {
			source.sendSuccess(() -> Component.translatable("commands.ucm.errors.none"), false);
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.ucm.errors",
			counted("commands.ucm.errors.load_count", errors.size()), counted("commands.ucm.errors.event_count", rows),
			counted("commands.ucm.errors.goal_count", failingGoals.size()), counted("commands.ucm.errors.attack_count", failingAttacks.size()),
			counted("commands.ucm.errors.warning_count", warnings.size())), false);
		for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
			Component line = lines.get(i);
			source.sendSuccess(() -> line, false);
		}
		if (lines.size() > MAX_LINES) source.sendSuccess(() -> Component.translatable("commands.ucm.errors.more", lines.size() - MAX_LINES), false);
		return lines.size();
	}

	private static Component eventFailure(int failures, String first) {
		return copyable(Component.translatable("commands.ucm.errors.event", failures, first), first);
	}

	private static Component attackFailure(Attack attack, int failures, String first) {
		return copyable(Component.translatable("commands.ucm.errors.attack", attack.id().toString(), failures, first), first);
	}

	private static int editor(CommandSourceStack source) throws CommandSyntaxException {
		PlatformHelper.getInstance().openEditor(source.getPlayerOrException(), EditorFiles.list(source.getServer()));
		return 1;
	}

	private static int animationEditor(CommandSourceStack source) throws CommandSyntaxException {
		PlatformHelper.getInstance().openAnimationEditor(source.getPlayerOrException());
		return 1;
	}

	private static List<Component> weaponLines(Weapon weapon) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("commands.ucm.moves.weapon", weapon.id().toString(), weapon.priority(), itemNames(weapon.items())));
		if (weapon.offhand() != null) lines.add(Component.translatable("commands.ucm.moves.combo", "offhand", itemNames(weapon.offhand())));
		if (weapon.twoHanded()) lines.add(Component.translatable("commands.ucm.moves.combo", "two_handed", "true"));
		return lines;
	}

	private static String itemNames(Weapon.Items list) {
		List<String> names = new ArrayList<>();
		list.ids().forEach(item -> names.add(BuiltInRegistries.ITEM.getKey(item).toString()));
		list.tags().forEach(tag -> names.add("#" + tag.location()));
		var ops = Scripts.current().moves().ops();
		list.special().forEach(each -> names.add(itemNames(each.of()) + " " + DataComponentPatch.CODEC.encodeStart(ops, each.components()).getOrThrow()));
		list.missing().forEach(id -> names.add(id.toString()));
		return String.join(", ", names);
	}

	private static int attacks(CommandSourceStack source) {
		Map<ResourceLocation, Attack> attacks = Scripts.current().attacks().attacks();
		source.sendSuccess(() -> counted("commands.ucm.attacks", attacks.size()), false);
		for (Attack attack : attacks.values()) {
			Component input = attack.input() == null ? Component.translatable("commands.ucm.attacks.script") : Component.literal(attack.input().name());
			source.sendSuccess(() -> Component.translatable("commands.ucm.attacks.attack", attack.id().toString(), attack.priority(), input), false);
		}
		return attacks.size();
	}

	private static int heldAttacks(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ItemStack stack = player.getMainHandItem();
		List<Component> lines = new ArrayList<>();
		List<Move.Trigger> inputs = new ArrayList<>(Move.Trigger.BUILT_IN);
		Scripts.current().packKeys().keySet().stream().sorted().map(Move.Trigger::new).forEach(inputs::add);
		for (Move.Trigger input : inputs) {
			List<Attack> fitting = Scripts.current().attacks().fitting(player, input);
			if (fitting.isEmpty()) continue;
			String ids = fitting.stream().map(attack -> attack.id().toString()).collect(Collectors.joining(", "));
			lines.add(Component.translatable("commands.ucm.moves.combo", input.name(), ids));
		}
		Component item = stack.isEmpty() ? Component.translatable("commands.ucm.attacks.held.empty")
			: Component.literal(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
		if (lines.isEmpty()) {
			source.sendSuccess(() -> Component.translatable("commands.ucm.attacks.held.none", item), false);
		} else {
			source.sendSuccess(() -> Component.translatable("commands.ucm.attacks.held", item), false);
			lines.forEach(line -> source.sendSuccess(() -> line, false));
		}
		Weapon weapon = Scripts.current().moves().weapon(stack, player.getOffhandItem());
		if (weapon != null) {
			source.sendSuccess(() -> Component.translatable("commands.ucm.moves.held", item, weapon.file().toString()), false);
			weaponLines(weapon).forEach(line -> source.sendSuccess(() -> line, false));
		}
		return lines.size();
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
				String shown = behavior.type() == ValueType.STRING ? behavior.nameOf(value) : Text.format(value);
				lines.add(Component.translatable("commands.ucm.data.override", behavior.id(), shown));
			}
		}
		int overrides = lines.size() - entries.size();
		source.sendSuccess(() -> Component.translatable("commands.ucm.data", entity.getDisplayName(),
			counted("commands.ucm.data.stored", entries.size()), counted("commands.ucm.data.overrides", overrides)), false);
		lines.forEach(line -> source.sendSuccess(() -> line, false));
		return lines.size();
	}

	private static int goals(CommandSourceStack source, Entity entity) {
		if (!(entity instanceof Mob mob)) {
			source.sendFailure(Component.translatable("commands.ucm.goals.not_mob", entity.getDisplayName()));
			return 0;
		}
		List<Component> lines = new ArrayList<>();
		AiEdit.Originals originals = AiEdit.originals(mob);
		for (GoalSelector selector : List.of(mob.goalSelector, mob.targetSelector)) {
			Component kind = selectorName(mob, selector);
			for (WrappedGoal wrapped : selector.getAvailableGoals().stream().sorted(Comparator.comparingInt(WrappedGoal::getPriority)).toList()) {
				String flags = wrapped.getFlags().stream().map(flag -> flag.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
				MutableComponent line = Component.translatable("commands.ucm.goals.entry", kind,
					wrapped.getPriority(), AiEdit.name(wrapped.getGoal()), flags,
					Component.translatable(wrapped.isRunning() ? "gui.yes" : "gui.no"));
				if (wrapped.isRunning()) line.withStyle(ChatFormatting.GREEN);
				if (originals != null) {
					for (AiEdit.Saved saved : originals.moved()) {
						if (saved.goal() == wrapped.getGoal()) line.append(Component.translatable("commands.ucm.goals.moved", saved.priority()));
					}
				}
				if (wrapped.getGoal() instanceof ScriptGoal goal) state(line, goal, wrapped.isRunning());
				lines.add(copyable(line, AiEdit.name(wrapped.getGoal())));
			}
		}
		List<AiEdit.Saved> removed = originals == null ? List.of() : originals.removed();
		for (AiEdit.Saved saved : removed) {
			String name = AiEdit.name(saved.goal());
			lines.add(copyable(Component.translatable("commands.ucm.goals.removed",
				selectorName(mob, saved.selector()), saved.priority(), name), name));
		}
		int count = lines.size() - removed.size();
		source.sendSuccess(() -> Component.translatable(count == 1 ? "commands.ucm.goals.one" : "commands.ucm.goals",
			mob.getDisplayName(), count, removed.size()), false);
		lines.forEach(line -> source.sendSuccess(() -> line, false));
		return lines.size() + brain(source, mob);
	}

	private static int brain(CommandSourceStack source, Mob mob) {
		Brain<?> brain = mob.getBrain();
		List<AiEdit.Listed> behaviors = AiEdit.behaviors(mob);
		if (behaviors.isEmpty()) return 0;
		List<Component> lines = new ArrayList<>();
		behaviors.forEach(listed -> lines.add(behavior(mob, listed)));
		AiEdit.Originals originals = AiEdit.originals(mob);
		Activities edited = originals == null ? null : originals.activities();
		if (edited != null) {
			edited.removed().forEach(activity -> lines.add(Component.translatable("commands.ucm.goals.activity_removed", activity.getName())));
			edited.added().forEach(activity -> lines.add(Component.translatable("commands.ucm.goals.activity_added", activity.getName())));
		}
		brain.getMemories().forEach((type, value) -> value.ifPresent(memory -> {
			String id = BuiltInRegistries.MEMORY_MODULE_TYPE.getKey(type).toString();
			lines.add(Component.translatable("commands.ucm.goals.memory", id, shortValue(memory.getValue())));
		}));
		String active = brain.getActiveActivities().stream().map(Activity::getName).sorted().collect(Collectors.joining(", "));
		lines.forEach(line -> source.sendSuccess(() -> line, false));
		source.sendSuccess(() -> Component.translatable("commands.ucm.goals.brain", mob.getDisplayName(), active), false);
		return lines.size();
	}

	private static Component behavior(Mob mob, AiEdit.Listed listed) {
		BehaviorControl<?> behavior = listed.behavior();
		String activity = listed.activity().getName();
		boolean running = behavior.getStatus() == Status.RUNNING;
		MutableComponent line;
		if (AiEdit.removed(mob, behavior)) {
			line = Component.translatable("commands.ucm.goals.behavior_removed", activity, listed.priority(), listed.shown());
		} else {
			line = Component.translatable("commands.ucm.goals.behavior", activity, listed.priority(), listed.shown(),
				Component.translatable(running ? "gui.yes" : "gui.no"));
			if (running) line.withStyle(ChatFormatting.GREEN);
			if (behavior instanceof ScriptBehavior script) state(line, script.goal(), running);
		}
		return copyable(line, AiEdit.name(behavior));
	}

	private static void state(MutableComponent line, ScriptGoal goal, boolean running) {
		if (running) {
			String seconds = Text.format(goal.phaseSeconds());
			line.append(goal.phaseName().isEmpty()
				? Component.translatable("commands.ucm.goals.active", seconds)
				: Component.translatable("commands.ucm.goals.phase", goal.phaseName(), seconds));
		} else if (goal.inactiveActivity() != null) {
			line.append(Component.translatable("commands.ucm.goals.inactive", goal.inactiveActivity().getName()));
		} else if (goal.cooldownSeconds() > 0) {
			line.append(Component.translatable("commands.ucm.goals.cooldown", Text.format(goal.cooldownSeconds())));
		} else {
			WrappedGoal blocker = goal.blocker();
			if (blocker != null) {
				line.append(Component.translatable("commands.ucm.goals.blocked", blocker.getPriority(), AiEdit.name(blocker.getGoal())));
			} else if (goal.refused()) line.append(Component.translatable("commands.ucm.goals.refused"));
		}
		int failures = goal.script().failures();
		if (failures > 0) line.append(Component.translatable("commands.ucm.goals.failures", failures));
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
		source.sendSuccess(() -> Component.translatable(moves.size() == 1 ? "commands.ucm.native.one" : "commands.ucm.native",
			type.getDescription(), moves.size()), false);
		for (NativeMoves.Move move : moves) {
			String kind = move.kind().name().toLowerCase(Locale.ROOT);
			Component line = move.duration() < 0 ? Component.translatable("commands.ucm.native.entry", move.name(), kind)
				: Component.translatable(move.duration() == 1 ? "commands.ucm.native.timed.one" : "commands.ucm.native.timed",
					move.name(), kind, move.duration());
			source.sendSuccess(() -> line, false);
		}
		return moves.size();
	}

	private static Component selectorName(Mob mob, GoalSelector selector) {
		return Component.translatable(selector == mob.targetSelector ? "commands.ucm.goals.target" : "commands.ucm.goals.goal");
	}

	private static Component counted(String key, int count) {
		return count == 1 ? Component.translatable(key + ".one") : Component.translatable(key, count);
	}

	private static MutableComponent copyable(MutableComponent line, String text) {
		return line.withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, text))
			.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.copy.click"))));
	}

	private UCMCommand() {
	}
}
