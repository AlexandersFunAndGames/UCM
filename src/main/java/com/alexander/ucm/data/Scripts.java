package com.alexander.ucm.data;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.Activities;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCarry;
import com.alexander.ucm.anim.AnimationEvent;
import com.alexander.ucm.anim.AnimationHitbox;
import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.AnimationStop;
import com.alexander.ucm.anim.AnimationTicks;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.event.EntityFilter;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.input.HeldKeys;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeSpec;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Overrides;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.pathfinder.PathType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class Scripts {
	public static final String FUNCTIONS = "functions/";
	public static final String OVERRIDES = "overrides/";
	public static final String EVENTS = "events/";
	private static final String DATA = "data/";
	public static final String GOALS = "goals/";
	private static final String AI = "ai/";
	private static final String ANIMATIONS = "animations/";
	private static final ResourceLocation PLAY_ANIMATION = Constants.id("play_animation");
	private static final Set<String> EVENT_KEYS = Set.of("trigger", "entities", "key", "priority", "actions");
	private static final Set<String> GOAL_KEYS = Set.of("entities", "selector", "activity", "priority", "flags", "replaceable", "pause_brain", "cooldown", "state",
		"can_start", "can_continue", "phases", "start", "tick", "stop");
	private static final Set<String> PHASE_KEYS = Set.of("name", "duration", "windup", "until", "start", "tick");
	private static final Map<String, Goal.Flag> FLAGS = Map.of("move", Goal.Flag.MOVE, "look", Goal.Flag.LOOK, "jump", Goal.Flag.JUMP, "target", Goal.Flag.TARGET);
	public static final int MAX_SECONDS = 86400;
	private static final Set<String> AI_KEYS = Set.of("entities", "remove", "brain", "set_priority", "path_malus", "can_open_doors", "can_pass_doors", "can_float");
	private static final Set<String> ACTIVITY_KEYS = Set.of("remove", "before", "after", "requires");
	private static final Map<String, MemoryStatus> MEMORY_STATUSES = Map.of("present", MemoryStatus.VALUE_PRESENT,
		"absent", MemoryStatus.VALUE_ABSENT, "registered", MemoryStatus.REGISTERED);
	private static final Map<String, PathType> PATH_TYPES = Arrays.stream(PathType.values())
		.collect(Collectors.toMap(type -> type.name().toLowerCase(Locale.ROOT), Function.identity()));
	private static final Set<String> GOAL_CONTEXT = Set.of("this", "level", "target", "time", "phase", "interrupted");
	private static Scripts current;

	private final Map<ResourceLocation, ScriptFunction> functions;
	private final Map<ResourceLocation, ScriptFunction> declared;
	private final Map<Trigger, EventIndex> events;
	private final Map<ResourceLocation, DataKey> keys;
	private final Map<ResourceLocation, Table> tables;
	private final Map<ResourceLocation, PackKey> packKeys;
	private final List<GoalScript> goals;
	private final Map<EntityType<?>, List<GoalScript>> goalsByType = new IdentityHashMap<>();
	private final List<AiEdit> ai;
	private final Map<EntityType<?>, List<AiEdit>> aiByType = new IdentityHashMap<>();
	private final Map<ResourceLocation, Animation> animations;
	private final Map<ResourceLocation, List<AnimationEvent>> animationEvents;
	private final Map<ResourceLocation, List<AnimationTicks>> animationTicks;
	private final Map<ResourceLocation, List<AnimationHitbox>> animationHitboxes;
	private final Map<ResourceLocation, List<AnimationMovement>> animationMovements;
	private final Map<ResourceLocation, List<AnimationWindow>> animationWindows;
	private final Map<ResourceLocation, List<AnimationStop>> animationStops;
	private final Map<ResourceLocation, List<AnimationSkip>> animationSkips;
	private final Map<ResourceLocation, List<AnimationCarry>> animationCarries;
	private final Map<ResourceLocation, AnimationValues> animationValues;
	private final Map<ResourceLocation, PlayRows.Script> playRows;
	private final Map<ResourceLocation, JsonElement> animationFiles;
	private final Moves moves;
	private final Attacks attacks;
	private final List<LoadError> errors;
	private final List<LoadError> warnings;

	private Scripts(Map<ResourceLocation, ScriptFunction> functions, Map<ResourceLocation, ScriptFunction> declared, Map<Trigger, EventIndex> events,
		Map<ResourceLocation, DataKey> keys, Map<ResourceLocation, Table> tables, Map<ResourceLocation, PackKey> packKeys, List<GoalScript> goals,
		List<AiEdit> ai, Map<ResourceLocation, Animation> animations, Map<ResourceLocation, List<AnimationEvent>> animationEvents,
		Map<ResourceLocation, List<AnimationTicks>> animationTicks, Map<ResourceLocation, List<AnimationHitbox>> animationHitboxes,
		Map<ResourceLocation, List<AnimationMovement>> animationMovements, Map<ResourceLocation, List<AnimationWindow>> animationWindows,
		Map<ResourceLocation, List<AnimationStop>> animationStops, Map<ResourceLocation, List<AnimationSkip>> animationSkips,
		Map<ResourceLocation, List<AnimationCarry>> animationCarries, Map<ResourceLocation, AnimationValues> animationValues,
		Map<ResourceLocation, PlayRows.Script> playRows, Map<ResourceLocation, JsonElement> animationFiles, Moves moves, Attacks attacks,
		List<LoadError> errors, List<LoadError> warnings) {
		this.functions = functions;
		this.declared = declared;
		this.events = events;
		this.keys = keys;
		this.tables = tables;
		this.packKeys = packKeys;
		this.goals = goals;
		this.ai = ai;
		this.animations = animations;
		this.animationEvents = animationEvents;
		this.animationTicks = animationTicks;
		this.animationHitboxes = animationHitboxes;
		this.animationMovements = animationMovements;
		this.animationWindows = animationWindows;
		this.animationStops = animationStops;
		this.animationSkips = animationSkips;
		this.animationCarries = animationCarries;
		this.animationValues = animationValues;
		this.playRows = playRows;
		this.animationFiles = animationFiles;
		this.moves = moves;
		this.attacks = attacks;
		this.errors = errors;
		this.warnings = warnings;
	}

	public static Scripts current() {
		return current;
	}

	public void install() {
		current = this;
		DataKey.use(keys);
		HeldKeys.keep(packKeys.keySet());
		events.forEach(Trigger::use);
		moves.checkTies();
		attacks.checkTies();
	}

	@Nullable
	public ScriptFunction function(ResourceLocation id) {
		return functions.get(id);
	}

	public EventIndex events(Trigger trigger) {
		return events.get(trigger);
	}

	@Nullable
	public DataKey key(ResourceLocation id) {
		return keys.get(id);
	}

	public Map<ResourceLocation, Table> tables() {
		return tables;
	}

	public Map<ResourceLocation, PackKey> packKeys() {
		return packKeys;
	}

	public List<GoalScript> goals() {
		return goals;
	}

	public List<GoalScript> goals(EntityType<?> type) {
		return goalsByType.computeIfAbsent(type, t -> goals.stream().filter(goal -> goal.matches(t)).toList());
	}

	public List<AiEdit> ai(EntityType<?> type) {
		return aiByType.computeIfAbsent(type, t -> ai.stream().filter(edit -> edit.matches(t)).toList());
	}

	@Nullable
	public Animation animation(ResourceLocation id) {
		return animations.get(id);
	}

	public Map<ResourceLocation, List<AnimationEvent>> animationEvents() {
		return animationEvents;
	}

	public Map<ResourceLocation, List<AnimationTicks>> animationTicks() {
		return animationTicks;
	}

	public Map<ResourceLocation, List<AnimationHitbox>> animationHitboxes() {
		return animationHitboxes;
	}

	public Map<ResourceLocation, List<AnimationMovement>> animationMovements() {
		return animationMovements;
	}

	public Map<ResourceLocation, List<AnimationWindow>> animationWindows() {
		return animationWindows;
	}

	public Map<ResourceLocation, List<AnimationStop>> animationStops() {
		return animationStops;
	}

	public Map<ResourceLocation, List<AnimationSkip>> animationSkips() {
		return animationSkips;
	}

	public Map<ResourceLocation, List<AnimationCarry>> animationCarries() {
		return animationCarries;
	}

	public Map<ResourceLocation, AnimationValues> animationValues() {
		return animationValues;
	}

	public Map<ResourceLocation, PlayRows.Script> playRows() {
		return playRows;
	}

	public Map<ResourceLocation, JsonElement> animationFiles() {
		return animationFiles;
	}

	public Moves moves() {
		return moves;
	}

	public Attacks attacks() {
		return attacks;
	}

	public List<LoadError> errors() {
		return Stream.of(errors, moves.ties(), attacks.ties()).flatMap(Collection::stream).toList();
	}

	public List<LoadError> errorsWithoutTies() {
		return errors;
	}

	public List<LoadError> warnings() {
		return Stream.of(moves.ties(), attacks.ties(), warnings).flatMap(Collection::stream).toList();
	}

	public static Scripts load(Map<ResourceLocation, JsonElement> files, Side side, @Nullable HolderLookup.Provider registries) {
		return load(files, Map.of(), null, side, registries);
	}

	public static Scripts load(Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, List<Table.Copy>> copies,
		@Nullable Scripts loaded, Side side, @Nullable HolderLookup.Provider registries) {
		List<LoadError> errors = new ArrayList<>();
		List<LoadError> warnings = new ArrayList<>();
		Map<ResourceLocation, Source> sources = new TreeMap<>();
		Map<ResourceLocation, EventSource> eventSources = new TreeMap<>();
		Map<ResourceLocation, GoalSource> goalSources = new TreeMap<>();
		Map<ResourceLocation, AiEdit> ai = new TreeMap<>();
		Map<ResourceLocation, JsonElement> animationFiles = new HashMap<>();
		Map<ResourceLocation, JsonElement> weaponFiles = new HashMap<>();
		Map<ResourceLocation, JsonElement> attackFiles = new HashMap<>();
		Map<ResourceLocation, DataKey> keys = new HashMap<>();
		Map<ResourceLocation, List<Table.Copy>> tableFiles = new TreeMap<>(copies);
		Map<ResourceLocation, PackKey> packKeys = loaded == null ? new HashMap<>() : new HashMap<>(loaded.packKeys);
		Overrides overrides = new Overrides(files, errors);
		overrides.files().forEach((file, json) -> {
			int firstError = errors.size();
			if (file.getPath().startsWith(FUNCTIONS)) {
				Source source = Source.parse(file, json, overrides.parser(file, errors));
				if (source == null) overrides.blame(file, errors, firstError);
				else sources.put(file, source);
			} else if (file.getPath().startsWith(EVENTS)) {
				EventSource source = EventSource.parse(file, json, overrides.parser(file, errors));
				if (source == null) overrides.blame(file, errors, firstError);
				else eventSources.put(file, source);
			} else if (file.getPath().startsWith(GOALS)) {
				GoalSource source = GoalSource.parse(file, json, overrides.parser(file, errors));
				if (source == null) overrides.blame(file, errors, firstError);
				else goalSources.put(file, source);
			} else if (file.getPath().startsWith(AI)) {
				AiEdit edit = aiEdit(file, json, errors, warnings);
				if (edit != null) ai.put(file, edit);
			} else if (file.getPath().startsWith(ANIMATIONS)) {
				animationFiles.put(file, json);
			} else if (file.getPath().startsWith(Moves.WEAPONS)) {
				weaponFiles.put(file, json);
			} else if (file.getPath().startsWith(Attacks.ATTACKS)) {
				attackFiles.put(file, json);
			} else if (file.getPath().startsWith(DATA)) {
				ResourceLocation id = file.withPath(file.getPath().substring(DATA.length()));
				DataKey key = DataKey.parse(file, id, json, errors);
				if (key != null) keys.put(id, key);
			} else if (file.getPath().startsWith(Table.TABLES)) {
				tableFiles.putIfAbsent(file, List.of(new Table.Copy("", json)));
			} else if (file.getPath().startsWith(PackKey.KEYS)) {
				PackKey key = PackKey.parse(file, json, errors);
				if (key != null) packKeys.put(key.id(), key);
			} else if (!file.getPath().startsWith(OVERRIDES) && !file.getPath().startsWith("moves/")) {
				// old move files are ignored on purpose
				errors.add(new LoadError(file, "", "not in a known folder, use ucm/functions/, ucm/events/, ucm/goals/, ucm/ai/, "
					+ "ucm/animations/, ucm/weapons/, ucm/attacks/, ucm/overrides/, ucm/data/, ucm/tables/ or ucm/keys/"));
			}
		});
		Map<ResourceLocation, Table> tables = loaded == null ? new HashMap<>() : new HashMap<>(loaded.tables);
		tableFiles.forEach((file, packs) -> {
			Table table = Table.merge(file, packs, errors);
			if (table != null) tables.put(table.id(), table);
		});

		Map<ResourceLocation, ScriptFunction> functions = new HashMap<>();
		Map<ScriptFunction, Source> functionSources = new LinkedHashMap<>();
		sources.forEach((file, source) -> {
			ResourceLocation id = file.withPath(file.getPath().substring(FUNCTIONS.length()));
			ScriptFunction function = new ScriptFunction(id, source.params(), source.returns());
			functions.put(id, function);
			functionSources.put(function, source);
		});

		Map<ScriptFunction, Set<ScriptFunction>> calls = new LinkedHashMap<>();
		Set<ScriptFunction> failed = new HashSet<>();
		functionSources.forEach((function, source) -> {
			int firstError = errors.size();
			Compiler compiler = new Compiler(source.file(), side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int[] slots = new int[source.params().size()];
			int i = 0;
			for (Map.Entry<String, ValueType> param : source.params().entrySet()) {
				slots[i++] = compiler.declareLocal(param.getKey(), param.getValue());
			}
			Expr bodyExpr = source.roots().get("body");
			ActionNode body = bodyExpr == null ? c -> {} : compiler.actions(bodyExpr);
			Expr resultExpr = source.roots().containsKey("value") ? source.roots().get("value") : source.roots().get("result");
			Node result = resultExpr == null ? null : compiler.value(resultExpr, source.returns());
			if (compiler.failed()) {
				failed.add(function);
				overrides.blame(source.file(), errors, firstError);
			} else {
				function.define(slots, compiler.frameSize(), body, result);
			}
			calls.put(function, compiler.calls());
		});

		boolean changed = true;
		while (changed) {
			changed = false;
			for (Map.Entry<ScriptFunction, Set<ScriptFunction>> entry : calls.entrySet()) {
				ScriptFunction caller = entry.getKey();
				if (failed.contains(caller)) continue;
				ScriptFunction callee = brokenCallee(entry.getValue(), failed);
				if (callee == null) continue;
				ResourceLocation file = functionSources.get(caller).file();
				errors.add(new LoadError(file, "", "calls " + callee.id() + ", which failed to load"));
				overrides.blame(file, errors, errors.size() - 1);
				failed.add(caller);
				changed = true;
			}
		}

		Map<Trigger, List<ScriptEvent>> byTrigger = new HashMap<>();
		eventSources.forEach((file, source) -> {
			int firstError = errors.size();
			boolean pressed = source.trigger().key() == IdKind.KEY;
			if (source.key() != null && !(pressed ? packKeys : keys).containsKey(source.key())) {
				overrides.parser(file, errors).fail("key", pressed ? PackKey.unknown(source.key()) : "unknown data key '" + source.key() + "'");
				overrides.blame(file, errors, firstError);
				return;
			}
			Compiler compiler = new Compiler(file, side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int self = compiler.declareContext("this", source.trigger().self());
			int level = compiler.declareContext("level", ValueType.LEVEL);
			int keySlot = -1, flagSlot = -1;
			if (source.trigger().key() != null) keySlot = compiler.declareContext("key", ValueType.STRING);
			if (source.trigger().flag() != null) flagSlot = compiler.declareContext(source.trigger().flag(), ValueType.BOOLEAN);
			for (Trigger.Var var : source.trigger().vars()) {
				if (var.writable()) compiler.declareLocal(var.name(), var.type());
				else compiler.declareContext(var.name(), var.type());
			}
			if (source.trigger().canCancel()) compiler.allowCancel();
			ActionNode body = compiler.actions(source.roots().get("actions"));
			if (compiler.failed()) {
				overrides.blame(file, errors, firstError);
				return;
			}
			ScriptFunction callee = brokenCallee(compiler.calls(), failed);
			if (callee != null) {
				errors.add(new LoadError(file, "", "calls " + callee.id() + ", which failed to load"));
				overrides.blame(file, errors, firstError);
				return;
			}
			byTrigger.computeIfAbsent(source.trigger(), t -> new ArrayList<>())
				.add(new ScriptEvent(file, source.trigger(), source.priority(), source.filter(), source.key(), body, compiler.frameSize(),
					self, level, keySlot, flagSlot));
		});
		Map<Trigger, EventIndex> events = new HashMap<>();
		for (Trigger trigger : Triggers.REGISTRY) {
			events.put(trigger, new EventIndex(byTrigger.getOrDefault(trigger, List.of())));
		}

		List<GoalScript> goals = new ArrayList<>();
		goalSources.forEach((file, source) -> {
			int firstError = errors.size();
			Compiler compiler = new Compiler(file, side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int self = compiler.declareContext("this", ValueType.MOB);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			int target = compiler.declareContext("target", ValueType.LIVING);
			int time = compiler.declareContext("time", ValueType.NUMBER);
			int phaseName = compiler.declareContext("phase", ValueType.STRING);
			int interrupted = compiler.declareContext("interrupted", ValueType.BOOLEAN);
			int[] state = new int[source.state().size()];
			ValueType[] stateTypes = source.state().values().toArray(ValueType[]::new);
			int i = 0;
			for (Map.Entry<String, ValueType> var : source.state().entrySet()) {
				state[i++] = compiler.declareLocal(var.getKey(), var.getValue());
			}
			Map<String, Expr> parts = source.roots();
			BoolNode canStart = (BoolNode) compiler.value(parts.get("can_start"), ValueType.BOOLEAN);
			BoolNode canContinue = parts.containsKey("can_continue") ? (BoolNode) compiler.value(parts.get("can_continue"), ValueType.BOOLEAN) : null;
			NumberNode cooldownBlock = parts.containsKey("cooldown") ? (NumberNode) compiler.value(parts.get("cooldown"), ValueType.NUMBER) : null;
			if (canContinue == null && source.phases().isEmpty()) canContinue = canStart;
			List<GoalScript.Phase> phases = new ArrayList<>();
			if (source.phases().isEmpty()) {
				Expr start = parts.get("start");
				phases.add(new GoalScript.Phase("", -1, false, null, actions(compiler, start), actions(compiler, parts.get("tick")),
					played(start, node -> true), playedOnSelf(start)));
			}
			for (int p = 0; p < source.phases().size(); p++) {
				PhaseSource phase = source.phases().get(p);
				String at = "phases[" + p + "].";
				BoolNode until = parts.containsKey(at + "until") ? (BoolNode) compiler.value(parts.get(at + "until"), ValueType.BOOLEAN) : null;
				Expr start = parts.get(at + "start");
				phases.add(new GoalScript.Phase(phase.name(), phase.duration(), phase.windup(), until, actions(compiler, start),
					actions(compiler, parts.get(at + "tick")), played(start, node -> true), playedOnSelf(start)));
			}
			ActionNode stop = actions(compiler, parts.get("stop"));
			if (compiler.failed()) {
				overrides.blame(file, errors, firstError);
				return;
			}
			ScriptFunction callee = brokenCallee(compiler.calls(), failed);
			if (callee != null) {
				errors.add(new LoadError(file, "", "calls " + callee.id() + ", which failed to load"));
				overrides.blame(file, errors, firstError);
				return;
			}
			goals.add(new GoalScript(file, overrides.files().get(file), source.filter(), source.target(), source.activity(), source.priority(),
				source.flags(), source.replaceable(), source.pauseBrain(), source.cooldown(), cooldownBlock, compiler.frameSize(), self, level,
				target, time, phaseName, interrupted, state, stateTypes, canStart, canContinue, phases.toArray(GoalScript.Phase[]::new), stop, warnings));
		});

		Map<Where, Animation> spots = new HashMap<>();
		Map<ResourceLocation, Animation> animations = Animations.load(animationFiles, errors, new HashMap<>(), spots);
		Map<ResourceLocation, List<AnimationEvent>> animationEvents = new HashMap<>();
		AnimationRows rows = AnimationRows.parse(animationFiles, spots, packKeys.keySet(), errors);
		for (AnimationEvent.Source source : rows.events()) {
			Compiler compiler = new Compiler(source.where().file(), side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			Map<String, Integer> values = rows.values().getOrDefault(source.animation(), AnimationValues.NONE).declare(compiler);
			ActionNode body = rowActions(compiler, source.actions(), source.where(), failed, errors);
			if (body == null) continue;
			animationEvents.computeIfAbsent(source.animation(), id -> new ArrayList<>())
				.add(new AnimationEvent(source, body, compiler.frameSize(), self, level, values));
		}
		Map<ResourceLocation, List<AnimationTicks>> animationTicks = new HashMap<>();
		for (AnimationTicks.Source source : rows.ticks()) {
			Compiler compiler = new Compiler(source.where().file(), side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			Map<String, Integer> values = rows.values().getOrDefault(source.animation(), AnimationValues.NONE).declare(compiler);
			ActionNode body = rowActions(compiler, source.actions(), source.where(), failed, errors);
			if (body == null) continue;
			animationTicks.computeIfAbsent(source.animation(), id -> new ArrayList<>())
				.add(new AnimationTicks(source, body, compiler.frameSize(), self, level, values));
		}
		Map<ResourceLocation, List<AnimationHitbox>> animationHitboxes = new HashMap<>();
		for (AnimationHitbox.Source source : rows.hitboxes()) {
			Compiler compiler = new Compiler(source.where().file(), side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			int target = compiler.declareContext(source.target(), ValueType.LIVING);
			Map<String, Integer> values = rows.values().getOrDefault(source.animation(), AnimationValues.NONE).declare(compiler);
			ActionNode body = rowActions(compiler, source.actions(), source.where(), failed, errors);
			if (body == null) continue;
			animationHitboxes.computeIfAbsent(source.animation(), id -> new ArrayList<>())
				.add(new AnimationHitbox(source, body, compiler.frameSize(), self, level, target, values));
		}

		Map<ResourceLocation, PlayRows.Script> playRows = new HashMap<>();
		rows.perPlay().forEach((id, source) -> {
			Compiler compiler = new Compiler(source.where().file(), side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			Map<String, Integer> values = rows.values().getOrDefault(id, AnimationValues.NONE).declare(compiler);
			List<Node> fields = source.compile(compiler, errors);
			ScriptFunction callee = brokenCallee(compiler.calls(), failed);
			if (callee != null) {
				errors.add(new LoadError(source.where(), "calls " + callee.id() + ", which failed to load"));
				fields = List.of();
			}
			playRows.put(id, new PlayRows.Script(source, fields, compiler.frameSize(), self, level, values));
		});

		Map<ResourceLocation, List<AnimationWindow>> attackWindows = new HashMap<>();
		if (loaded != null) attackWindows.putAll(loaded.animationWindows);
		attackWindows.putAll(rows.windows());
		Attacks attacks = Attacks.load(attackFiles, registries, actions -> {
			Compiler compiler = new Compiler(actions.where().file(), side, registries, functions, keys, tables, packKeys.keySet(), errors);
			int self = compiler.declareContext("this", ValueType.PLAYER);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			ActionNode body = rowActions(compiler, actions, actions.where(), failed, errors);
			return body == null ? null : new Attack.Start(actions.where(), body, compiler.frameSize(), self, level);
		}, id -> animations.containsKey(id) || loaded != null && loaded.animations.containsKey(id), attackWindows, packKeys.keySet(), errors);

		Map<ResourceLocation, ScriptFunction> declared = Map.copyOf(functions);
		failed.forEach(function -> functions.remove(function.id()));
		Moves moves = Moves.load(weaponFiles,
			registries == null ? JsonOps.INSTANCE : registries.createSerializationContext(JsonOps.INSTANCE), errors);
		files.forEach((file, json) -> new Schema(file, IdSource.COMMON).check(json).stream()
			.filter(error -> errors.stream().noneMatch(known -> known.file().equals(file) && known.path().equals(error.path()))).forEach(errors::add));
		return new Scripts(Map.copyOf(functions), declared, Map.copyOf(events), Map.copyOf(keys), Map.copyOf(tables), Map.copyOf(packKeys),
			List.copyOf(goals), List.copyOf(ai.values()), Map.copyOf(animations), Map.copyOf(animationEvents), Map.copyOf(animationTicks),
			Map.copyOf(animationHitboxes), Map.copyOf(rows.movements()), Map.copyOf(rows.windows()), Map.copyOf(rows.stops()),
			Map.copyOf(rows.skips()), Map.copyOf(rows.carries()), Map.copyOf(rows.values()), Map.copyOf(playRows), Map.copyOf(animationFiles),
			moves, attacks, List.copyOf(errors), warnings);
	}

	public List<LoadError> checkRow(ResourceLocation file, JsonElement actions, Map<String, ValueType> variables, HolderLookup.Provider registries) {
		return check(file, actions, "actions", variables, registries, Compiler::actions);
	}

	public List<LoadError> checkField(ResourceLocation file, JsonElement value, ValueType type,
		Map<String, ValueType> variables, HolderLookup.Provider registries) {
		return check(file, value, "value", variables, registries, (compiler, parsed) -> compiler.value(parsed, type));
	}

	private List<LoadError> check(ResourceLocation file, JsonElement json, String at, Map<String, ValueType> variables,
		HolderLookup.Provider registries, BiConsumer<Compiler, Expr> compile) {
		List<LoadError> errors = new ArrayList<>();
		Where where = new Where(file, at);
		Expr parsed = new Parser(file, errors).expr(json, where);
		if (!errors.isEmpty()) return errors;
		Compiler compiler = new Compiler(file, Side.SERVER, registries, declared, keys, tables, packKeys.keySet(), errors);
		variables.forEach((name, type) -> {
			// ANY was already reported by the load
			if (type == ValueType.ANY) compiler.broken(name);
			else compiler.declareContext(name, type);
		});
		Set<ScriptFunction> failed = new HashSet<>(declared.values());
		failed.removeAll(functions.values());
		compile.accept(compiler, parsed);
		ScriptFunction callee = compiler.failed() ? null : brokenCallee(compiler.calls(), failed);
		if (callee != null) errors.add(new LoadError(where, "calls " + callee.id() + ", which failed to load"));
		return errors;
	}

	@Nullable
	private static ActionNode rowActions(Compiler compiler, Expr actions, Where where, Set<ScriptFunction> failed, List<LoadError> errors) {
		ActionNode body = compiler.actions(actions);
		if (compiler.failed()) return null;
		ScriptFunction callee = brokenCallee(compiler.calls(), failed);
		if (callee == null) return body;
		errors.add(new LoadError(where, "calls " + callee.id() + ", which failed to load"));
		return null;
	}

	@Nullable
	private static AiEdit aiEdit(ResourceLocation file, JsonElement json, List<LoadError> errors, List<LoadError> warnings) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!AI_KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
		}
		EntityFilter filter = object.has("entities") ? EventSource.filter(object.get("entities"), parser) : parser.fail("entities", "missing \"entities\"");

		List<String> remove = new ArrayList<>();
		if (object.get("remove") instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) {
				if (list.get(i) instanceof JsonPrimitive p && p.isString() && !p.getAsString().isEmpty()) remove.add(p.getAsString());
				else parser.fail("remove[" + i + "]", "expected a goal class name like \"MoveThroughVillageGoal\"");
			}
		} else if (object.has("remove")) {
			parser.fail("remove", "expected a list of goal class names");
		}

		List<String> brain = new ArrayList<>();
		Map<Activity, Activities.Edit> activities = new LinkedHashMap<>();
		if (object.get("brain") instanceof JsonObject declared) {
			for (String key : declared.keySet()) {
				if (!key.equals("remove") && !key.equals("activities")) parser.fail("brain." + key, "unknown key '" + key + "'");
			}
			if (declared.get("remove") instanceof JsonArray list) {
				for (int i = 0; i < list.size(); i++) {
					if (list.get(i) instanceof JsonPrimitive p && p.isString() && !p.getAsString().isEmpty()) brain.add(p.getAsString());
					else parser.fail("brain.remove[" + i + "]", "expected a behavior name like \"MeleeAttack\" or \"fight/MeleeAttack\"");
				}
			} else if (declared.has("remove")) {
				parser.fail("brain.remove", "expected a list of behavior names");
			}
			if (declared.get("activities") instanceof JsonObject edits) {
				edits.entrySet().forEach(entry -> activityEdit(entry.getKey(), entry.getValue(), parser, activities));
			} else if (declared.has("activities")) {
				parser.fail("brain.activities", "expected an object like {\"minecraft:fight\": {\"remove\": true}}");
			}
		} else if (object.has("brain")) {
			parser.fail("brain", "expected an object like {\"remove\": [\"MeleeAttack\"]}");
		}

		Map<String, Integer> priorities = new LinkedHashMap<>();
		if (object.get("set_priority") instanceof JsonObject declared) {
			declared.entrySet().forEach(entry -> {
				if (entry.getValue() instanceof JsonPrimitive p && Parser.whole(p)) priorities.put(entry.getKey(), p.getAsInt());
				else parser.fail("set_priority." + entry.getKey(), "expected a whole number");
			});
		} else if (object.has("set_priority")) {
			parser.fail("set_priority", "expected an object like {\"ZombieAttackGoal\": 3}");
		}

		Map<PathType, Float> malus = new EnumMap<>(PathType.class);
		if (object.get("path_malus") instanceof JsonObject declared) {
			declared.entrySet().forEach(entry -> {
				PathType type = PATH_TYPES.get(entry.getKey());
				if (type == null) parser.fail("path_malus." + entry.getKey(), "unknown path type '" + entry.getKey() + "'");
				else if (entry.getValue() instanceof JsonPrimitive p && p.isNumber() && Float.isFinite(p.getAsFloat())) malus.put(type, p.getAsFloat());
				else parser.fail("path_malus." + entry.getKey(), "expected a number, -1 blocks it");
			});
		} else if (object.has("path_malus")) {
			parser.fail("path_malus", "expected an object like {\"water\": 8}");
		}

		Boolean openDoors = flag(object, "can_open_doors", parser);
		Boolean passDoors = flag(object, "can_pass_doors", parser);
		Boolean canFloat = flag(object, "can_float", parser);
		return parser.failed() ? null : new AiEdit(file, filter, List.copyOf(remove), List.copyOf(brain), activities,
			priorities, malus, openDoors, passDoors, canFloat, warnings);
	}

	private static void activityEdit(String key, JsonElement json, Parser parser, Map<Activity, Activities.Edit> activities) {
		String at = "brain.activities." + key;
		ResourceLocation id = ResourceLocation.tryParse(key);
		if (id == null) {
			parser.fail(at, "expected an activity id like \"minecraft:fight\"");
			return;
		}
		if (!(json instanceof JsonObject declared)) {
			parser.fail(at, "expected an object like {\"remove\": true} or {\"before\": \"minecraft:fight\"}");
			return;
		}
		for (String field : declared.keySet()) {
			if (!ACTIVITY_KEYS.contains(field)) parser.fail(at + "." + field, "unknown key '" + field + "'");
		}
		boolean added = !BuiltInRegistries.ACTIVITY.containsKey(id);
		if (declared.has("remove")) {
			if (declared.size() > 1) parser.fail(at + ".remove", "remove can't be combined with before, after or requires");
			if (added) parser.fail(at + ".remove", "there's no activity " + id + " to remove");
			if (!(declared.get("remove") instanceof JsonPrimitive p && p.isBoolean())) parser.fail(at + ".remove", "expected true or false");
			else activities.put(Activities.of(id), new Activities.Edit(p.getAsBoolean(), null, false, null, false));
			return;
		}
		if (declared.has("before") && declared.has("after")) {
			parser.fail(at, "use before or after, not both");
			return;
		}
		String side = declared.has("after") ? "after" : "before";
		Activity anchor = null;
		if (declared.has(side)) {
			ResourceLocation anchorId = declared.get(side) instanceof JsonPrimitive p && p.isString() ? ResourceLocation.tryParse(p.getAsString()) : null;
			if (anchorId == null) parser.fail(at + "." + side, "expected an activity id like \"minecraft:fight\"");
			else if (anchorId.equals(id)) parser.fail(at + "." + side, "an activity can't go " + side + " itself");
			else anchor = Activities.of(anchorId);
		} else if (added) {
			parser.fail(at, "new activity " + id + " needs \"before\" or \"after\" to know where it goes");
		}
		List<Pair<MemoryModuleType<?>, MemoryStatus>> requires = null;
		if (declared.get("requires") instanceof JsonObject memories) {
			requires = new ArrayList<>();
			for (Map.Entry<String, JsonElement> entry : memories.entrySet()) {
				String memoryAt = at + ".requires." + entry.getKey();
				ResourceLocation memoryId = ResourceLocation.tryParse(entry.getKey());
				MemoryModuleType<?> memory = memoryId == null ? null : BuiltInRegistries.MEMORY_MODULE_TYPE.getOptional(memoryId).orElse(null);
				MemoryStatus status = entry.getValue() instanceof JsonPrimitive p && p.isString() ? MEMORY_STATUSES.get(p.getAsString()) : null;
				if (memory == null) parser.fail(memoryAt, "unknown memory '" + entry.getKey() + "'");
				else if (status == null) parser.fail(memoryAt, "expected \"present\", \"absent\" or \"registered\"");
				else requires.add(Pair.of(memory, status));
			}
		} else if (declared.has("requires")) {
			parser.fail(at + ".requires", "expected an object like {\"minecraft:attack_target\": \"present\"}");
		}
		activities.put(Activities.of(id), new Activities.Edit(false, anchor, side.equals("after"), requires == null ? null : List.copyOf(requires), added));
	}

	@Nullable
	private static Boolean flag(JsonObject object, String key, Parser parser) {
		if (object.get(key) instanceof JsonPrimitive p && p.isBoolean()) return p.getAsBoolean();
		return object.has(key) ? parser.fail(key, "expected true or false") : null;
	}

	private static ActionNode actions(Compiler compiler, @Nullable Expr expr) {
		return expr == null ? c -> {} : compiler.actions(expr);
	}

	private static List<ResourceLocation> played(@Nullable Expr start, Predicate<NodeSpec> counts) {
		List<ResourceLocation> played = new ArrayList<>();
		if (start == null) return played;
		start.map(expr -> {
			if (expr instanceof NodeSpec node && node.type().equals(PLAY_ANIMATION)
				&& node.args().get("animation") instanceof Expr.Literal name && counts.test(node)) {
				ResourceLocation id = Parser.id(name.value().getAsString());
				if (id != null && !played.contains(id)) played.add(id);
			}
			return expr;
		});
		return played;
	}

	private static List<ResourceLocation> playedOnSelf(@Nullable Expr start) {
		return played(start, node -> node.args().get("of") instanceof Expr.Var of && of.name().equals("this"));
	}

	@Nullable
	private static ScriptFunction brokenCallee(Set<ScriptFunction> calls, Set<ScriptFunction> failed) {
		for (ScriptFunction callee : calls) {
			if (failed.contains(callee)) return callee;
		}
		return null;
	}

	private record Source(ResourceLocation file, Map<String, ValueType> params, @Nullable ValueType returns, Map<String, Expr> roots) {
		@Nullable
		static Source parse(ResourceLocation file, JsonElement json, Parser parser) {
			if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");

			Map<String, ValueType> params = new LinkedHashMap<>();
			if (object.get("params") instanceof JsonObject declared) {
				declared.entrySet().forEach(entry -> {
					ValueType type = type(entry.getValue());
					if (!Parser.isName(entry.getKey())) parser.fail("params." + entry.getKey(), "expected a name like \"my_var\"");
					else if (type == null) parser.fail("params." + entry.getKey(), "unknown type " + entry.getValue());
					else params.put(entry.getKey(), type);
				});
			} else if (object.has("params")) {
				parser.fail("params", "expected an object like {\"amount\": \"number\"}");
			}

			ValueType returns = null;
			if (object.has("returns")) {
				returns = type(object.get("returns"));
				if (returns == null) parser.fail("returns", "unknown type " + object.get("returns"));
			}

			Map<String, Expr> roots = new LinkedHashMap<>();
			for (String key : List.of("body", "result", "value")) {
				if (object.has(key)) roots.put(key, parser.expr(object.get(key), key));
			}
			boolean gives = roots.containsKey("result") || roots.containsKey("value");
			if (roots.containsKey("value") && roots.size() > 1) parser.fail("value", "use either \"value\" or \"body\" with \"result\"");
			if (object.has("returns") && !gives) parser.fail("", "returns " + returns + " but has no \"result\"");
			if (!object.has("returns") && gives) parser.fail("", "has a result but no \"returns\" type");
			return parser.failed() ? null : new Source(file, params, returns, roots);
		}

		@Nullable
		private static ValueType type(JsonElement json) {
			return json instanceof JsonPrimitive p && p.isString() ? ValueType.parse(p.getAsString()) : null;
		}
	}

	private record EventSource(Trigger trigger, int priority, @Nullable EntityFilter filter, @Nullable ResourceLocation key, Map<String, Expr> roots) {
		@Nullable
		static EventSource parse(ResourceLocation file, JsonElement json, Parser parser) {
			if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
			for (String key : object.keySet()) {
				if (!EVENT_KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
			}

			ResourceLocation triggerId = object.get("trigger") instanceof JsonPrimitive p && p.isString() ? Parser.id(p.getAsString()) : null;
			Trigger trigger = triggerId == null ? null : Triggers.REGISTRY.get(triggerId);
			if (trigger == null) parser.fail("trigger", object.has("trigger") ? "unknown trigger " + object.get("trigger") : "missing \"trigger\"");

			int priority = 0;
			if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
			else if (object.has("priority")) parser.fail("priority", "expected a whole number");

			EntityFilter filter = object.has("entities") ? filter(object.get("entities"), parser) : null;
			if (filter != null && trigger != null && trigger.self() == ValueType.LEVEL) {
				parser.fail("entities", "this trigger runs on the world, not on entities");
			}

			ResourceLocation key = null;
			if (object.has("key")) {
				String name = object.get("key") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
				key = name.indexOf(':') < 0 ? ResourceLocation.tryBuild(file.getNamespace(), name) : ResourceLocation.tryParse(name);
				if (key == null || key.getPath().isEmpty()) parser.fail("key", "expected an id like \"mana\"");
				else if (trigger != null && trigger.key() == null) parser.fail("key", "only data and key triggers take a key");
			}
			Map<String, Expr> roots = new LinkedHashMap<>();
			if (object.has("actions")) roots.put("actions", parser.expr(object.get("actions"), "actions"));
			else parser.fail("", "missing \"actions\"");
			return parser.failed() ? null : new EventSource(trigger, priority, filter, key, roots);
		}

		private static EntityFilter filter(JsonElement json, Parser parser) {
			Set<EntityType<?>> types = new HashSet<>();
			List<TagKey<EntityType<?>>> tags = new ArrayList<>();
			JsonArray list = json instanceof JsonArray array ? array : null;
			int count = list == null ? 1 : list.size();
			for (int i = 0; i < count; i++) {
				JsonElement entry = list == null ? json : list.get(i);
				String path = list == null ? "entities" : "entities[" + i + "]";
				String name = entry instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
				boolean tag = name.startsWith("#");
				ResourceLocation id = ResourceLocation.tryParse(tag ? name.substring(1) : name);
				if (id == null || id.getPath().isEmpty()) {
					parser.fail(path, "expected an entity id or tag, like \"minecraft:zombie\" or \"#minecraft:undead\"");
				} else if (tag) tags.add(TagKey.create(Registries.ENTITY_TYPE, id));
				else if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) types.add(BuiltInRegistries.ENTITY_TYPE.get(id));
				else parser.fail(path, "unknown entity '" + id + "'");
			}
			return new EntityFilter(Set.copyOf(types), List.copyOf(tags));
		}
	}

	private record PhaseSource(String name, int duration, boolean windup) {
	}

	private record GoalSource(EntityFilter filter, boolean target, @Nullable Activity activity, int priority, EnumSet<Goal.Flag> flags, boolean replaceable,
		boolean pauseBrain, int cooldown, Map<String, ValueType> state, List<PhaseSource> phases, Map<String, Expr> roots) {
		@Nullable
		static GoalSource parse(ResourceLocation file, JsonElement json, Parser parser) {
			if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
			for (String key : object.keySet()) {
				if (!GOAL_KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'" + Parser.renamed(key, GOAL_KEYS));
			}

			EntityFilter filter = object.has("entities") ? EventSource.filter(object.get("entities"), parser) : parser.fail("entities", "missing \"entities\"");

			boolean target = false;
			boolean brain = false;
			if (object.has("selector")) {
				String selector = object.get("selector") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
				if (selector.equals("target")) target = true;
				else if (selector.equals("brain")) brain = true;
				else if (!selector.equals("goal")) parser.fail("selector", "expected \"goal\", \"target\" or \"brain\"");
			}

			Activity activity = null;
			if (brain) {
				ResourceLocation id = object.get("activity") instanceof JsonPrimitive p && p.isString() ? ResourceLocation.tryParse(p.getAsString()) : null;
				if (id != null) activity = Activities.of(id);
				else parser.fail("activity", object.has("activity") ? "expected an activity id like \"minecraft:fight\"" : "missing \"activity\"");
				for (String key : List.of("flags", "replaceable", "pause_brain")) {
					if (object.has(key)) parser.fail(key, "brain behaviors don't use " + key);
				}
			} else if (object.has("activity")) {
				parser.fail("activity", "only brain behaviors have an activity, use \"selector\": \"brain\"");
			}

			int priority = 0;
			if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
			else parser.fail("priority", object.has("priority") ? "expected a whole number" : "missing \"priority\"");

			EnumSet<Goal.Flag> flags = EnumSet.noneOf(Goal.Flag.class);
			if (object.get("flags") instanceof JsonArray list) {
				for (int i = 0; i < list.size(); i++) {
					Goal.Flag flag = list.get(i) instanceof JsonPrimitive p && p.isString() ? FLAGS.get(p.getAsString()) : null;
					if (flag == null) parser.fail("flags[" + i + "]", "unknown flag " + list.get(i) + ", use move, look, jump or target");
					else flags.add(flag);
				}
			} else if (object.has("flags")) {
				parser.fail("flags", "expected a list like [\"move\", \"look\"]");
			}

			boolean replaceable = true;
			if (object.get("replaceable") instanceof JsonPrimitive p && p.isBoolean()) replaceable = p.getAsBoolean();
			else if (object.has("replaceable")) parser.fail("replaceable", "expected true or false");

			boolean pauseBrain = flags.contains(Goal.Flag.MOVE) || flags.contains(Goal.Flag.LOOK) || flags.contains(Goal.Flag.JUMP);
			if (object.get("pause_brain") instanceof JsonPrimitive p && p.isBoolean()) pauseBrain = p.getAsBoolean();
			else if (object.has("pause_brain")) parser.fail("pause_brain", "expected true or false");

			Map<String, Expr> roots = new LinkedHashMap<>();
			int cooldown = 0;
			JsonElement wait = object.get("cooldown");
			boolean variable = wait instanceof JsonPrimitive p && p.getAsString().startsWith("$");
			if (wait instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() >= 0 && p.getAsDouble() <= MAX_SECONDS) {
				cooldown = (int) Math.round(p.getAsDouble() * 20);
			} else if (wait instanceof JsonObject || variable) {
				roots.put("cooldown", parser.expr(wait, "cooldown"));
			} else if (wait != null) {
				parser.fail("cooldown", "expected seconds, 0 to " + MAX_SECONDS + ", or a block that gives a number");
			}

			Map<String, ValueType> state = new LinkedHashMap<>();
			if (object.get("state") instanceof JsonObject declared) {
				declared.entrySet().forEach(entry -> {
					ValueType type = Source.type(entry.getValue());
					if (!Parser.isName(entry.getKey())) parser.fail("state." + entry.getKey(), "expected a name like \"my_var\"");
					else if (GOAL_CONTEXT.contains(entry.getKey())) {
						parser.fail("state." + entry.getKey(), "$" + entry.getKey() + " is already given to every goal");
					} else if (type == null) parser.fail("state." + entry.getKey(), "unknown type " + entry.getValue());
					else state.put(entry.getKey(), type);
				});
			} else if (object.has("state")) {
				parser.fail("state", "expected an object like {\"hit\": \"boolean\"}");
			}

			if (object.has("can_start")) roots.put("can_start", parser.expr(object.get("can_start"), "can_start"));
			else parser.fail("can_start", "missing \"can_start\"");
			for (String key : List.of("can_continue", "start", "tick", "stop")) {
				if (object.has(key)) roots.put(key, parser.expr(object.get(key), key));
			}

			List<PhaseSource> phases = new ArrayList<>();
			if (object.get("phases") instanceof JsonArray list) {
				if (object.has("start") || object.has("tick")) parser.fail("phases", "use either \"phases\" or top-level \"start\" and \"tick\"");
				if (list.isEmpty()) parser.fail("phases", "needs at least one phase");
				Set<String> names = new HashSet<>();
				for (int i = 0; i < list.size(); i++) {
					PhaseSource phase = phase(list.get(i), "phases[" + i + "]", i == list.size() - 1, names, roots, parser);
					if (phase != null) phases.add(phase);
				}
			} else if (object.has("phases")) {
				parser.fail("phases", "expected a list of phases");
			}
			return parser.failed() ? null : new GoalSource(filter, target, activity, priority,
				flags, replaceable, pauseBrain, cooldown, state, phases, roots);
		}

		@Nullable
		private static PhaseSource phase(JsonElement json, String path, boolean last, Set<String> names, Map<String, Expr> roots, Parser parser) {
			if (!(json instanceof JsonObject object)) return parser.fail(path, "expected an object");
			for (String key : object.keySet()) {
				if (!PHASE_KEYS.contains(key)) parser.fail(path + "." + key, "unknown key '" + key + "'");
			}
			String name = object.get("name") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (name.isEmpty()) parser.fail(path + ".name", "expected a phase name");
			else if (!names.add(name)) parser.fail(path + ".name", "there's already a phase named '" + name + "'");

			int duration = -1;
			if (object.get("duration") instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() > 0 && p.getAsDouble() <= MAX_SECONDS) {
				duration = Math.max(1, (int) Math.round(p.getAsDouble() * 20));
			} else if (object.has("duration")) {
				parser.fail(path + ".duration", "expected seconds, more than 0 and up to " + MAX_SECONDS);
			}
			if (!object.has("duration") && !object.has("until") && !last) {
				parser.fail(path, "needs a \"duration\" or \"until\", only the last phase can run open ended");
			}

			boolean windup = false;
			if (object.get("windup") instanceof JsonPrimitive p && p.isBoolean()) windup = p.getAsBoolean();
			else if (object.has("windup")) parser.fail(path + ".windup", "expected true or false");

			for (String key : List.of("until", "start", "tick")) {
				if (object.has(key)) roots.put(path + "." + key, parser.expr(object.get(key), path + "." + key));
			}
			return new PhaseSource(name, duration, windup);
		}
	}
}
