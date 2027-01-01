package com.alexander.ucm.data;

import com.alexander.ucm.Constants;
import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationEvent;
import com.alexander.ucm.anim.AnimationHitbox;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.AnimationTicks;
import com.alexander.ucm.anim.SkipCondition;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.CustomQuery;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.editor.model.Schema;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.particle.ParticleFile;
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
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.DataTypes;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

final class ScriptLoader {
	private static final String DATA = "data/";
	private static final String AI = "ai/";
	private static final String ANIMATIONS = "animations/";
	private static final ResourceLocation PLAY_ANIMATION = Constants.id("play_animation");

	private final Map<ResourceLocation, JsonElement> files;
	@Nullable
	private final Scripts loaded;
	private final Set<ResourceLocation> savedDamageTypes;
	private final Side side;
	@Nullable
	private final HolderLookup.Provider registries;
	@Nullable
	private final Materials.Known materials;
	private final List<LoadError> errors = new ArrayList<>();
	private final List<LoadError> warnings = new ArrayList<>();
	private final Overrides overrides;
	private final Map<ResourceLocation, FunctionSource> sources = new TreeMap<>();
	private final Map<ResourceLocation, EventSource> eventSources = new TreeMap<>();
	private final Map<ResourceLocation, GoalSource> goalSources = new TreeMap<>();
	private final Map<ResourceLocation, AiEdit> ai = new TreeMap<>();
	private final Map<ResourceLocation, JsonElement> animationFiles = new HashMap<>();
	private final Map<ResourceLocation, JsonElement> weaponFiles = new HashMap<>();
	private final Map<ResourceLocation, JsonElement> attackFiles = new HashMap<>();
	private final Map<ResourceLocation, ValueType> types;
	private final Map<ResourceLocation, DataKey> keys = new HashMap<>();
	private final Map<ResourceLocation, List<Table.Copy>> tableFiles;
	private final Map<ResourceLocation, PackKey> packKeys;
	private final Map<ResourceLocation, Table> tables;
	private final Map<ResourceLocation, ScriptFunction> functions = new HashMap<>();
	private final Map<ResourceLocation, JsonElement> particleFiles = new HashMap<>();
	private Map<ResourceLocation, ParticleFile> particles;
	private final Map<ResourceLocation, JsonElement> effectFiles = new HashMap<>();
	private Map<ResourceLocation, EffectFile> effects;
	private final Map<ResourceLocation, JsonElement> stateFiles = new HashMap<>();
	private final Map<ResourceLocation, JsonElement> queryFiles = new HashMap<>();
	private final Map<ResourceLocation, CustomQuery> queries = new HashMap<>();
	private final Set<ScriptFunction> failed = new HashSet<>();
	private Map<ResourceLocation, Animation> animations;
	private AnimationRows rows;
	private final Map<ResourceLocation, List<AnimationEvent>> animationEvents = new HashMap<>();
	private final Map<ResourceLocation, List<AnimationTicks>> animationTicks = new HashMap<>();
	private final Map<ResourceLocation, List<SkipCondition>> skipConditions = new HashMap<>();
	private final Map<ResourceLocation, List<AnimationHitbox>> animationHitboxes = new HashMap<>();
	private final Map<ResourceLocation, PlayRows.Script> playRows = new HashMap<>();
	private final Map<ResourceLocation, List<CustomQuery>> animationQueries = new HashMap<>();

	ScriptLoader(Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, List<Table.Copy>> copies,
		@Nullable Scripts loaded, Set<ResourceLocation> savedDamageTypes, Side side, @Nullable HolderLookup.Provider registries,
		@Nullable Materials.Known materials) {
		this.files = files;
		this.savedDamageTypes = savedDamageTypes;
		this.loaded = loaded;
		this.side = side;
		this.registries = registries;
		this.materials = materials;
		tableFiles = new TreeMap<>(copies);
		packKeys = loaded == null ? new HashMap<>() : new HashMap<>(loaded.packKeys());
		tables = loaded == null ? new HashMap<>() : new HashMap<>(loaded.tables());
		overrides = new Overrides(files, errors);
		types = DataTypes.load(overrides.files(), errors);
	}

	Scripts load() {
		sortFiles();
		mergeTables();
		particles = ParticleFile.load(particleFiles, file -> overrides.parser(file, errors));
		effects = EffectFile.load(effectFiles, particles, particleFiles.keySet(), materials, file -> overrides.parser(file, errors));
		compileFunctions();
		Map<Trigger, EventIndex> events = compileEvents();
		List<GoalScript> goals = compileGoals();
		Map<ResourceLocation, StateFile> states = loadStates();
		compileQueries();
		compileAnimations();
		Attacks attacks = loadAttacks();

		Map<ResourceLocation, ScriptFunction> declared = Map.copyOf(functions);
		failed.forEach(function -> functions.remove(function.id()));
		Moves moves = Moves.load(weaponFiles, id -> effects.containsKey(id) ? null : EffectFile.unknown(id, effectFiles.keySet()),
			id -> animations.containsKey(id) || loaded != null && loaded.animation(id) != null ? null : "unknown animation " + id,
			registries == null ? JsonOps.INSTANCE : registries.createSerializationContext(JsonOps.INSTANCE), errors);
		files.forEach((file, json) -> new Schema(file, IdSource.COMMON).check(json).stream()
			.filter(error -> errors.stream().noneMatch(known -> known.file().equals(file) && known.path().equals(error.path()))).forEach(errors::add));
		var animated = new Scripts.Animated(Map.copyOf(animationFiles), Map.copyOf(animations), Map.copyOf(animationEvents), Map.copyOf(animationTicks),
			Map.copyOf(animationHitboxes), Map.copyOf(rows.movements()), Map.copyOf(rows.windows()), Map.copyOf(rows.stops()),
			Map.copyOf(rows.skips()), Map.copyOf(skipConditions), Map.copyOf(rows.carries()), Map.copyOf(rows.values()), Map.copyOf(playRows),
			Map.copyOf(queries), Map.copyOf(animationQueries));
		return new Scripts(Map.copyOf(functions), declared, Map.copyOf(events), Map.copyOf(types), Map.copyOf(keys), Map.copyOf(tables), Map.copyOf(packKeys),
			Map.copyOf(particles), Map.copyOf(effects), Set.copyOf(effectFiles.keySet()), Map.copyOf(states), Set.copyOf(stateFiles.keySet()),
			List.copyOf(goals), List.copyOf(ai.values()), animated, moves, attacks, savedDamageTypes,
			List.copyOf(errors), warnings);
	}

	private void sortFiles() {
		overrides.files().forEach((file, json) -> {
			int firstError = errors.size();
			if (file.getPath().startsWith(Scripts.FUNCTIONS)) {
				FunctionSource source = FunctionSource.parse(file, json, types, overrides.parser(file, errors));
				if (source == null) overrides.blame(file, errors, firstError);
				else sources.put(file, source);
			} else if (file.getPath().startsWith(Scripts.EVENTS)) {
				EventSource source = EventSource.parse(file, json, overrides.parser(file, errors));
				if (source == null) overrides.blame(file, errors, firstError);
				else eventSources.put(file, source);
			} else if (file.getPath().startsWith(Scripts.GOALS)) {
				GoalSource source = GoalSource.parse(file, json, types, overrides.parser(file, errors));
				if (source == null) overrides.blame(file, errors, firstError);
				else goalSources.put(file, source);
			} else if (file.getPath().startsWith(AI)) {
				AiEdit edit = AiFile.parse(file, json, errors, warnings);
				if (edit != null) ai.put(file, edit);
			} else if (file.getPath().startsWith(ANIMATIONS)) {
				animationFiles.put(file, json);
			} else if (file.getPath().startsWith(CustomQuery.QUERIES)) {
				queryFiles.put(file, json);
			} else if (file.getPath().startsWith(ParticleFile.PARTICLES)) {
				particleFiles.put(file, json);
			} else if (file.getPath().startsWith(EffectFile.EFFECTS)) {
				effectFiles.put(file, json);
			} else if (file.getPath().startsWith(StateFile.STATES)) {
				stateFiles.put(file, json);
			} else if (file.getPath().startsWith(Moves.WEAPONS)) {
				weaponFiles.put(file, json);
			} else if (file.getPath().startsWith(Attacks.ATTACKS)) {
				attackFiles.put(file, json);
			} else if (file.getPath().startsWith(DATA)) {
				ResourceLocation id = file.withPath(file.getPath().substring(DATA.length()));
				DataKey key = DataKey.parse(file, id, json, types, errors);
				if (key != null) keys.put(id, key);
			} else if (file.getPath().startsWith(Table.TABLES)) {
				tableFiles.putIfAbsent(file, List.of(new Table.Copy("", json)));
			} else if (file.getPath().startsWith(PackKey.KEYS)) {
				PackKey key = PackKey.parse(file, json, errors);
				if (key != null) packKeys.put(key.id(), key);
			} else if (!file.getPath().startsWith(Scripts.OVERRIDES) && !file.getPath().startsWith(DataTypes.TYPES) && !file.getPath().startsWith("moves/")) {
				// old move files are ignored on purpose
				errors.add(new LoadError(file, "", "not in a known folder, use ucm/functions/, ucm/events/, ucm/goals/, ucm/ai/, "
					+ "ucm/animations/, ucm/weapons/, ucm/attacks/, ucm/overrides/, ucm/data/, ucm/tables/, ucm/types/, ucm/queries/, ucm/particles/, ucm/effects/, ucm/states/ or ucm/keys/"));
			}
		});
	}

	private void mergeTables() {
		tableFiles.forEach((file, packs) -> {
			Table table = Table.merge(file, packs, types, errors);
			if (table != null) tables.put(table.id(), table);
		});
	}

	private void compileFunctions() {
		Map<ScriptFunction, FunctionSource> functionSources = new LinkedHashMap<>();
		sources.forEach((file, source) -> {
			ResourceLocation id = file.withPath(file.getPath().substring(Scripts.FUNCTIONS.length()));
			ScriptFunction function = new ScriptFunction(id, source.params(), source.returns());
			functions.put(id, function);
			functionSources.put(function, source);
		});

		Map<ScriptFunction, Set<ScriptFunction>> calls = new LinkedHashMap<>();
		functionSources.forEach((function, source) -> {
			int firstError = errors.size();
			Compiler compiler = compiler(source.file());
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
	}

	private Map<Trigger, EventIndex> compileEvents() {
		Map<Trigger, List<ScriptEvent>> byTrigger = new HashMap<>();
		eventSources.forEach((file, source) -> {
			int firstError = errors.size();
			String unknown = source.key() == null ? null : unknownKey(source.trigger().key(), source.key());
			if (unknown != null) {
				overrides.parser(file, errors).fail("key", unknown);
				overrides.blame(file, errors, firstError);
				return;
			}
			Compiler compiler = compiler(file);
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
			if (!compiled(compiler, file, firstError)) return;
			byTrigger.computeIfAbsent(source.trigger(), t -> new ArrayList<>())
				.add(new ScriptEvent(file, source.trigger(), source.priority(), source.filter(), source.key(), body, compiler.frameSize(),
					self, level, keySlot, flagSlot));
		});
		Map<Trigger, EventIndex> events = new HashMap<>();
		for (Trigger trigger : Triggers.REGISTRY) {
			events.put(trigger, new EventIndex(byTrigger.getOrDefault(trigger, List.of())));
		}
		return events;
	}

	private boolean compiled(Compiler compiler, ResourceLocation file, int firstError) {
		if (!compiler.failed()) {
			ScriptFunction callee = brokenCallee(compiler.calls(), failed);
			if (callee == null) return true;
			errors.add(new LoadError(file, "", "calls " + callee.id() + ", which failed to load"));
		}
		overrides.blame(file, errors, firstError);
		return false;
	}

	// null when it's there
	@Nullable
	private String unknownKey(IdKind kind, ResourceLocation key) {
		return switch (kind) {
			case KEY -> packKeys.containsKey(key) ? null : PackKey.unknown(key);
			case STATE -> stateFiles.containsKey(key.withPrefix(StateFile.STATES)) ? null : StateFile.unknown(key, stateFiles.keySet());
			default -> keys.containsKey(key) ? null : "unknown data key '" + key + "'";
		};
	}

	private List<GoalScript> compileGoals() {
		List<GoalScript> goals = new ArrayList<>();
		goalSources.forEach((file, source) -> {
			int firstError = errors.size();
			Compiler compiler = compiler(file);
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
			if (!compiled(compiler, file, firstError)) return;
			goals.add(new GoalScript(file, overrides.files().get(file), source.filter(), source.target(), source.activity(), source.priority(),
				source.flags(), source.replaceable(), source.pauseBrain(), source.cooldown(), cooldownBlock, compiler.frameSize(), self, level,
				target, time, phaseName, interrupted, state, stateTypes, canStart, canContinue, phases.toArray(GoalScript.Phase[]::new), stop, warnings));
		});
		return goals;
	}

	private Map<ResourceLocation, StateFile> loadStates() {
		Map<ResourceLocation, StateFile> states = new HashMap<>();
		stateFiles.forEach((file, json) -> {
			StateFile state = StateFile.parse(file, json, effects.keySet(), effectFiles.keySet(), (actions, trigger) -> {
				Compiler compiler = compiler(file);
				int self = compiler.declareContext("this", ValueType.LIVING);
				int level = compiler.declareContext("level", ValueType.LEVEL);
				int flag = trigger.flag() == null ? -1 : compiler.declareContext(trigger.flag(), ValueType.BOOLEAN);
				ActionNode body = rowActions(compiler, actions, actions.where());
				return body == null ? null : new ScriptEvent(file, trigger, 0, null, null, body, compiler.frameSize(), self, level, -1, flag);
			}, new Parser(file, errors));
			if (state != null) states.put(state.id(), state);
		});
		return states;
	}

	private void compileQueries() {
		queryFiles.forEach((file, json) -> {
			ResourceLocation id = file.withPath(file.getPath().substring(CustomQuery.QUERIES.length()));
			Expr value = CustomQuery.parse(id, json, overrides.parser(file, errors));
			if (value == null) return;
			Compiler compiler = compiler(file);
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			Node node = compiler.value(value, ValueType.ANY);
			if (compiler.failed()) return;
			ScriptFunction callee = brokenCallee(compiler.calls(), failed);
			if (callee != null) errors.add(new LoadError(file, "value", "calls " + callee.id() + ", which failed to load"));
			else if (node instanceof NumberNode || node instanceof BoolNode) queries.put(id, new CustomQuery(id, node, compiler.frameSize(), self, level));
			else errors.add(new LoadError(file, "value", "a query needs a number or true/false"));
		});
	}

	private void compileAnimations() {
		Map<Where, Animation> spots = new HashMap<>();
		animations = Animations.load(animationFiles, errors, new HashMap<>(), spots, queries.keySet());
		animations.forEach((id, animation) -> {
			List<CustomQuery> read = animation.customQueries().stream().map(queries::get).toList();
			if (!read.isEmpty()) animationQueries.put(id, read);
		});
		spots.forEach((where, animation) -> {
			ResourceLocation state = animation.state();
			if (state != null && !stateFiles.containsKey(state.withPrefix(StateFile.STATES)))
				errors.add(new LoadError(where.child("state"), StateFile.unknown(state, stateFiles.keySet())));
		});
		rows = AnimationRows.parse(animationFiles, spots, packKeys.keySet(), effects, effectFiles.keySet(), errors);
		for (AnimationEvent.Source source : rows.events()) {
			Compiler compiler = compiler(source.where().file());
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			Map<String, Integer> values = rows.values().getOrDefault(source.animation(), AnimationValues.NONE).declare(compiler);
			ActionNode body = rowActions(compiler, source.actions(), source.where());
			if (body == null) continue;
			animationEvents.computeIfAbsent(source.animation(), id -> new ArrayList<>())
				.add(new AnimationEvent(source, body, compiler.frameSize(), self, level, values));
		}
		for (AnimationTicks.Source source : rows.ticks()) {
			Compiler compiler = compiler(source.where().file());
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			Map<String, Integer> values = rows.values().getOrDefault(source.animation(), AnimationValues.NONE).declare(compiler);
			ActionNode body = rowActions(compiler, source.actions(), source.where());
			if (body == null) continue;
			animationTicks.computeIfAbsent(source.animation(), id -> new ArrayList<>())
				.add(new AnimationTicks(source, body, compiler.frameSize(), self, level, values));
		}
		for (SkipCondition.Source source : rows.conditions()) {
			Compiler compiler = compiler(source.where().file());
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			Map<String, Integer> values = rows.values().getOrDefault(source.animation(), AnimationValues.NONE).declare(compiler);
			Node value = compiler.value(source.value(), ValueType.BOOLEAN);
			if (compiler.failed()) continue;
			ScriptFunction callee = brokenCallee(compiler.calls(), failed);
			if (callee != null) errors.add(new LoadError(source.where(), "calls " + callee.id() + ", which failed to load"));
			else skipConditions.computeIfAbsent(source.animation(), id -> new ArrayList<>())
				.add(new SkipCondition(source, (BoolNode) value, compiler.frameSize(), self, level, values));
		}
		for (AnimationHitbox.Source source : rows.hitboxes()) {
			Compiler compiler = compiler(source.where().file());
			int self = compiler.declareContext("this", ValueType.LIVING);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			int target = compiler.declareContext(source.target(), ValueType.LIVING);
			Map<String, Integer> values = rows.values().getOrDefault(source.animation(), AnimationValues.NONE).declare(compiler);
			ActionNode body = rowActions(compiler, source.actions(), source.where());
			if (body == null) continue;
			animationHitboxes.computeIfAbsent(source.animation(), id -> new ArrayList<>())
				.add(new AnimationHitbox(source, body, compiler.frameSize(), self, level, target, values));
		}

		rows.perPlay().forEach((id, source) -> {
			Compiler compiler = compiler(source.where().file());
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
	}

	private Attacks loadAttacks() {
		Map<ResourceLocation, List<AnimationWindow>> attackWindows = new HashMap<>();
		if (loaded != null) attackWindows.putAll(loaded.animationWindows());
		attackWindows.putAll(rows.windows());
		return Attacks.load(attackFiles, registries, actions -> {
			Compiler compiler = compiler(actions.where().file());
			int self = compiler.declareContext("this", ValueType.PLAYER);
			int level = compiler.declareContext("level", ValueType.LEVEL);
			int held = compiler.declareContext("held", ValueType.NUMBER);
			ActionNode body = rowActions(compiler, actions, actions.where());
			return body == null ? null : new Attack.Start(actions.where(), body, compiler.frameSize(), self, level, held);
		}, id -> animations.containsKey(id) || loaded != null && loaded.animation(id) != null, attackWindows, packKeys.keySet(), stateFiles.keySet(), errors);
	}

	private Compiler compiler(ResourceLocation file) {
		return new Compiler(file, side, registries, functions, types, keys, tables, packKeys.keySet(), particles, particleFiles.keySet(),
			effects, effectFiles.keySet(), stateFiles.keySet(), savedDamageTypes, errors);
	}

	@Nullable
	private ActionNode rowActions(Compiler compiler, Expr actions, Where where) {
		ActionNode body = compiler.actions(actions);
		if (compiler.failed()) return null;
		ScriptFunction callee = brokenCallee(compiler.calls(), failed);
		if (callee == null) return body;
		errors.add(new LoadError(where, "calls " + callee.id() + ", which failed to load"));
		return null;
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
	static ScriptFunction brokenCallee(Set<ScriptFunction> calls, Set<ScriptFunction> failed) {
		for (ScriptFunction callee : calls) {
			if (failed.contains(callee)) return callee;
		}
		return null;
	}
}
