package com.alexander.ucm.data;

import com.alexander.ucm.ai.AiEdit;
import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationCarry;
import com.alexander.ucm.anim.AnimationEvent;
import com.alexander.ucm.anim.AnimationHitbox;
import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.AnimationSkip;
import com.alexander.ucm.anim.AnimationStop;
import com.alexander.ucm.anim.AnimationTicks;
import com.alexander.ucm.anim.SkipCondition;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.CustomQuery;
import com.alexander.ucm.anim.PlayRows;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.event.EventIndex;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.input.HeldKeys;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.ScriptFunction;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.store.DataKey;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonElement;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class Scripts {
	public static final String FUNCTIONS = "functions/";
	public static final String OVERRIDES = "overrides/";
	public static final String EVENTS = "events/";
	public static final String GOALS = "goals/";
	public static final int MAX_SECONDS = 86400;
	private static Scripts current;

	private final Map<ResourceLocation, ScriptFunction> functions;
	private final Map<ResourceLocation, ScriptFunction> declared;
	private final Map<Trigger, EventIndex> events;
	private final Map<ResourceLocation, ValueType> types;
	private final Map<ResourceLocation, DataKey> keys;
	private final Map<ResourceLocation, Table> tables;
	private final Map<ResourceLocation, PackKey> packKeys;
	private final Map<ResourceLocation, ParticleFile> particles;
	private final Map<ResourceLocation, EffectFile> effects;
	private final Set<ResourceLocation> effectFiles;
	private final Map<ResourceLocation, StateFile> states;
	private final Set<ResourceLocation> stateFiles;
	private final List<GoalScript> goals;
	private final Map<EntityType<?>, List<GoalScript>> goalsByType = new IdentityHashMap<>();
	private final List<AiEdit> ai;
	private final Map<EntityType<?>, List<AiEdit>> aiByType = new IdentityHashMap<>();
	private final Animated animations;
	private final Moves moves;
	private final Attacks attacks;
	private final Set<ResourceLocation> savedDamageTypes;
	private final List<LoadError> errors;
	private final List<LoadError> warnings;

	Scripts(Map<ResourceLocation, ScriptFunction> functions, Map<ResourceLocation, ScriptFunction> declared, Map<Trigger, EventIndex> events,
		Map<ResourceLocation, ValueType> types, Map<ResourceLocation, DataKey> keys, Map<ResourceLocation, Table> tables,
		Map<ResourceLocation, PackKey> packKeys, Map<ResourceLocation, ParticleFile> particles,
		Map<ResourceLocation, EffectFile> effects, Set<ResourceLocation> effectFiles, Map<ResourceLocation, StateFile> states,
		Set<ResourceLocation> stateFiles, List<GoalScript> goals, List<AiEdit> ai, Animated animations,
		Moves moves, Attacks attacks, Set<ResourceLocation> savedDamageTypes, List<LoadError> errors, List<LoadError> warnings) {
		this.functions = functions;
		this.declared = declared;
		this.events = events;
		this.types = types;
		this.keys = keys;
		this.tables = tables;
		this.packKeys = packKeys;
		this.particles = particles;
		this.effects = effects;
		this.effectFiles = effectFiles;
		this.states = states;
		this.stateFiles = stateFiles;
		this.goals = goals;
		this.ai = ai;
		this.animations = animations;
		this.moves = moves;
		this.attacks = attacks;
		this.savedDamageTypes = savedDamageTypes;
		this.errors = errors;
		this.warnings = warnings;
	}

	public static Scripts current() {
		return current;
	}

	public void install() {
		current = this;
		Failures.clear();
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

	public Map<ResourceLocation, ValueType> types() {
		return types;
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

	public Map<ResourceLocation, ParticleFile> particles() {
		return particles;
	}

	public Map<ResourceLocation, EffectFile> effects() {
		return effects;
	}

	// also the ones that failed to load
	public Set<ResourceLocation> effectFiles() {
		return effectFiles;
	}

	public Map<ResourceLocation, StateFile> states() {
		return states;
	}

	// also the ones that failed to load
	public Set<ResourceLocation> stateFiles() {
		return stateFiles;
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
		return animations.byId().get(id);
	}

	public Map<ResourceLocation, List<AnimationEvent>> animationEvents() {
		return animations.events();
	}

	public Map<ResourceLocation, List<AnimationTicks>> animationTicks() {
		return animations.ticks();
	}

	public Map<ResourceLocation, List<AnimationHitbox>> animationHitboxes() {
		return animations.hitboxes();
	}

	public Map<ResourceLocation, List<AnimationMovement>> animationMovements() {
		return animations.movements();
	}

	public Map<ResourceLocation, List<AnimationWindow>> animationWindows() {
		return animations.windows();
	}

	public Map<ResourceLocation, List<AnimationStop>> animationStops() {
		return animations.stops();
	}

	public Map<ResourceLocation, List<AnimationSkip>> animationSkips() {
		return animations.skips();
	}

	public Map<ResourceLocation, List<SkipCondition>> skipConditions() {
		return animations.conditions();
	}

	public Map<ResourceLocation, List<AnimationCarry>> animationCarries() {
		return animations.carries();
	}

	public Map<ResourceLocation, AnimationValues> animationValues() {
		return animations.values();
	}

	public Map<ResourceLocation, PlayRows.Script> playRows() {
		return animations.playRows();
	}

	public Map<ResourceLocation, CustomQuery> queries() {
		return animations.queries();
	}

	// only animations that read one
	public Map<ResourceLocation, List<CustomQuery>> animationQueries() {
		return animations.queriesOf();
	}

	public Map<ResourceLocation, JsonElement> animationFiles() {
		return animations.files();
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
		return load(files, copies, loaded, loaded == null ? Set.of() : loaded.savedDamageTypes, side, registries,
			registries == null ? null : Materials.known(registries));
	}

	static Scripts load(Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, List<Table.Copy>> copies,
		@Nullable Scripts loaded, Set<ResourceLocation> savedDamageTypes, Side side, @Nullable HolderLookup.Provider registries,
		@Nullable Materials.Known materials) {
		return new ScriptLoader(files, copies, loaded, savedDamageTypes, side, registries, materials).load();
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
		Set<ResourceLocation> broken = this.errors.stream().map(LoadError::file).collect(Collectors.toSet());
		Compiler compiler = new Compiler(file, Side.SERVER, registries, declared, types, keys, tables, packKeys.keySet(), particles, broken,
			effects, broken, stateFiles, savedDamageTypes, errors);
		variables.forEach((name, type) -> {
			// ANY was already reported by the load
			if (type == ValueType.ANY) compiler.broken(name);
			else compiler.declareContext(name, type);
		});
		Set<ScriptFunction> failed = new HashSet<>(declared.values());
		failed.removeAll(functions.values());
		compile.accept(compiler, parsed);
		ScriptFunction callee = compiler.failed() ? null : ScriptLoader.brokenCallee(compiler.calls(), failed);
		if (callee != null) errors.add(new LoadError(where, "calls " + callee.id() + ", which failed to load"));
		return errors;
	}

	// the animation files and everything their rows turned into
	record Animated(Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, Animation> byId,
		Map<ResourceLocation, List<AnimationEvent>> events, Map<ResourceLocation, List<AnimationTicks>> ticks,
		Map<ResourceLocation, List<AnimationHitbox>> hitboxes, Map<ResourceLocation, List<AnimationMovement>> movements,
		Map<ResourceLocation, List<AnimationWindow>> windows, Map<ResourceLocation, List<AnimationStop>> stops,
		Map<ResourceLocation, List<AnimationSkip>> skips, Map<ResourceLocation, List<SkipCondition>> conditions, Map<ResourceLocation, List<AnimationCarry>> carries,
		Map<ResourceLocation, AnimationValues> values, Map<ResourceLocation, PlayRows.Script> playRows,
		Map<ResourceLocation, CustomQuery> queries, Map<ResourceLocation, List<CustomQuery>> queriesOf) {
	}
}
