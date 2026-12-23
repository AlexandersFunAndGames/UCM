package com.alexander.ucm.move;

import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import static com.alexander.ucm.move.Fields.*;

public final class MoveParser {
	private static final Set<String> MOVE_KEYS = Set.of("name", "phases", "cooldown", "length", "early_clicks");
	private static final Set<String> PHASE_KEYS = Set.of("name", "duration", "animation", "first_person", "movement", "hit", "combo", "carry", "land", "hit_again", "scripts", "sound", "branches");
	private static final Set<String> BRANCH_KEYS = Set.of("on", "move", "stop", "after", "before", "if");
	private static final Set<String> IF_KEYS = Set.of("ground", "sprinting", "sneaking", "falling", "held", "recent_hits", "within");
	private static final Set<String> SOUND_KEYS = Set.of("id", "volume", "pitch");
	private static final Set<String> MOVEMENT_KEYS = Set.of("impulse", "keyframes", "reset", "relative", "input", "turn");
	private static final Set<String> SPOT_KEYS = Set.of("to", "easing");
	private static final Set<String> HIT_KEYS = Set.of("shape", "hand", "range", "angle", "size", "damage", "cleave", "knockback", "hitstun", "ignore_iframes", "crit", "offset", "yaw", "keyframes", "interrupt", "after", "before", "from", "to", "sound", "particle", "freeze", "shake",
		"speed", "width", "pierce", "returns", "recall", "spin", "tilt");
	private static final Set<String> INTERRUPT_KEYS = Set.of("damage", "hitstun", "sound", "particle", "freeze", "shake");
	private static final Move.Sound INTERRUPT_SOUND = new Move.Sound(Holder.direct(SoundEvent.createVariableRangeEvent(ResourceLocation.withDefaultNamespace("item.shield.break"))), 1, 1);
	private static final ResourceLocation INTERRUPT_PARTICLE = ResourceLocation.withDefaultNamespace("enchanted_hit");
	private static final Set<String> AREA_KEYS = Set.of("range", "angle", "size", "offset", "yaw");
	private static final Set<String> SCRIPT_KEYS = Set.of("start", "tick", "hit");
	public static final float MAX_RANGE = 64;
	public static final int MAX_FREEZE = 10;
	public static final float MAX_SHAKE = 5;
	private static final float MAX_IMPULSE = 4;
	public static final float MAX_DAMAGE = 100;

	@Nullable
	public static Move parse(ResourceLocation file, JsonElement json) {
		return parse(file, json, new ArrayList<>());
	}

	@Nullable
	public static Move parse(ResourceLocation file, JsonElement json, List<LoadError> errors) {
		return parse(file, json, id -> true, id -> Map.of(), errors);
	}

	static void targets(List<Move.Branch> branches, String at, Map<ResourceLocation, Move> moves, Set<ResourceLocation> files, Parser parser) {
		for (int i = 0; i < branches.size(); i++) {
			ResourceLocation id = branches.get(i).move();
			if (id == null || moves.containsKey(id)) continue;
			parser.fail(at + "branches[" + i + "].move", files.contains(id.withPrefix(Moves.MOVES)) ? "uses move " + id + ", which failed to load" : "unknown move '" + id + "'");
		}
	}

	@Nullable
	static Move parse(ResourceLocation file, JsonElement json, Predicate<ResourceLocation> animations, Function<ResourceLocation, Map<String, ValueType>> functions, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		unknownKeys(object, MOVE_KEYS, "", parser);

		int cooldown = whole(object, "cooldown", 0, Moves.MAX_TICKS, "", parser);
		boolean earlyClicks = flag(object, "early_clicks", false, "", parser);
		Component name = object.has("name") ? name(object.get("name"), parser) : null;
		int length = 0;
		if (object.get("length") instanceof JsonPrimitive p && p.isString() && p.getAsString().equals("attack_speed")) length = Move.ATTACK_SPEED;
		else if (object.get("length") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() > 0 && p.getAsInt() <= Moves.MAX_TICKS) length = p.getAsInt();
		else if (object.has("length")) parser.fail("length", "expected ticks, 1 to " + Moves.MAX_TICKS + ", or \"attack_speed\"");

		List<Move.Phase> phases = new ArrayList<>();
		if (object.get("phases") instanceof JsonArray list && !list.isEmpty()) {
			Set<String> names = new HashSet<>();
			int lastHit = list.size() - 1;
			while (lastHit >= 0 && !(list.get(lastHit) instanceof JsonObject phase && phase.has("hit"))) lastHit--;
			for (int i = 0; i < list.size(); i++) {
				Move.Phase phase = phase(list.get(i), "phases[" + i + "]", length != 0, lastHit >= 0 && i > lastHit, names, animations, functions, parser);
				if (phase != null) phases.add(phase);
			}
		} else {
			parser.fail("phases", object.has("phases") ? "needs a list of at least one phase" : "missing \"phases\"");
		}
		if (parser.failed()) return null;
		Move move = new Move(file.withPath(file.getPath().substring(Moves.MOVES.length())), List.copyOf(phases), cooldown, length, earlyClicks, name);
		JsonArray list = object.getAsJsonArray("phases");
		boolean thrown = false;
		for (int i = 0; i < phases.size(); i++) {
			List<Move.Hit> hits = phases.get(i).hits();
			boolean listed = list.get(i).getAsJsonObject().get("hit") instanceof JsonArray;
			for (int j = 0; j < hits.size(); j++) {
				String at = "phases[" + i + "].hit" + (listed ? "[" + j + "]" : "") + ".shape";
				if (hits.get(j).area().shape() == Move.Shape.BLADE && move.swing(i) < 0) parser.fail(at, "\"blade\" needs an \"animation\" on this phase or one before it");
				if (hits.get(j).thrown() == null) continue;
				if (thrown) parser.fail(at, "a move can only throw the weapon once");
				thrown = true;
			}
		}
		return parser.failed() ? null : move;
	}

	@Nullable
	public static Component name(JsonElement json, Parser parser) {
		if (json instanceof JsonPrimitive p && p.isString() && !p.getAsString().isBlank()) return Component.translatable(p.getAsString());
		Optional<Component> text = json instanceof JsonObject ? ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, json).result() : Optional.empty();
		return text.isPresent() ? text.get() : parser.fail("name", "expected a lang key, plain text or a text component");
	}

	@Nullable
	private static Move.Phase phase(JsonElement json, String path, boolean weights, boolean afterHits, Set<String> names, Predicate<ResourceLocation> animations, Function<ResourceLocation, Map<String, ValueType>> functions,
		Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail(path, "expected an object");
		String at = path + ".";
		unknownKeys(object, PHASE_KEYS, at, parser);
		String name = object.get("name") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (name.isEmpty()) parser.fail(at + "name", "expected a phase name");
		else if (!names.add(name)) parser.fail(at + "name", "there's already a phase named '" + name + "'");

		float duration = 0;
		if (object.get("duration") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsDouble(), 0, Moves.MAX_TICKS, false) && (weights || Parser.whole(p))) {
			duration = p.getAsFloat();
		} else {
			parser.fail(at + "duration", !object.has("duration") ? "missing \"duration\"" : weights ? "expected a weight above 0, the move has a length" : "expected whole ticks, 1 to " + Moves.MAX_TICKS);
		}

		ResourceLocation animation = object.has("animation") ? id(object.get("animation"), at + "animation", parser) : null;
		if (animation != null && !animations.test(animation)) parser.fail(at + "animation", "unknown animation '" + animation + "'");

		ResourceLocation firstPerson = null;
		boolean model = animation != null && !object.has("first_person");
		if (object.has("first_person")) {
			JsonElement view = object.get("first_person");
			if (view instanceof JsonObject body) unknownKeys(body, Set.of("model"), at + "first_person.", parser);
			Moves.View parsed = Moves.view(view);
			if (parsed == null) {
				parser.fail(at + "first_person", "expected an id like \"mypack:name\"");
			} else {
				model = parsed.model();
				firstPerson = parsed.animation();
				if (firstPerson != null && !animations.test(firstPerson)) parser.fail(at + "first_person", "unknown animation '" + firstPerson + "'");
				else if (firstPerson != null && firstPerson.equals(animation)) parser.fail(at + "first_person", "same as \"animation\", first person needs its own one");
			}
			if (model && animation == null) parser.fail(at + "first_person", "\"model\" shows the body, it needs an \"animation\"");
		}

		Move.Movement movement = null;
		if (object.get("movement") instanceof JsonObject movementJson) {
			unknownKeys(movementJson, MOVEMENT_KEYS, at + "movement.", parser);
			movement = movement(movementJson, 0, 1, "how far into the phase it is, above 0 up to 1", at + "movement.", parser);
		} else if (object.has("movement")) {
			parser.fail(at + "movement", "expected an object");
		}

		List<Move.Hit> hits = new ArrayList<>();
		if (object.get("hit") instanceof JsonObject hitJson) {
			hits.add(hit(hitJson, at + "hit.", parser));
		} else if (object.get("hit") instanceof JsonArray list && !list.isEmpty()) {
			for (int i = 0; i < list.size(); i++) {
				if (list.get(i) instanceof JsonObject hitJson) hits.add(hit(hitJson, at + "hit[" + i + "].", parser));
				else parser.fail(at + "hit[" + i + "]", "expected an object");
			}
		} else if (object.get("hit") instanceof JsonArray) {
			parser.fail(at + "hit", "needs at least one hitbox");
		} else if (object.has("hit")) {
			parser.fail(at + "hit", "expected an object or a list of them");
		}

		boolean combo = flag(object, "combo", afterHits, at, parser);
		boolean carry = flag(object, "carry", false, at, parser);
		boolean land = flag(object, "land", false, at, parser);
		boolean hitAgain = flag(object, "hit_again", false, at, parser);

		ResourceLocation[] scripts = new ResourceLocation[3];
		if (object.get("scripts") instanceof JsonObject scriptsJson) {
			unknownKeys(scriptsJson, SCRIPT_KEYS, at + "scripts.", parser);
			scripts[0] = script(scriptsJson, "start", at + "scripts.", functions, parser);
			scripts[1] = script(scriptsJson, "tick", at + "scripts.", functions, parser);
			scripts[2] = script(scriptsJson, "hit", at + "scripts.", functions, parser);
		} else if (object.has("scripts")) {
			parser.fail(at + "scripts", "expected an object like {\"start\": \"mypack:dash\"}");
		}
		Move.Sound sound = object.has("sound") ? sound(object.get("sound"), at + "sound", parser) : null;
		List<Move.Branch> branches = branches(object, at, false, parser);
		return new Move.Phase(name, duration, animation, firstPerson, model, movement, List.copyOf(hits), combo, carry, land, hitAgain, scripts[0], scripts[1], scripts[2], sound, branches);
	}

	static List<Move.Branch> branches(JsonObject object, String at, boolean weapon, Parser parser) {
		if (!object.has("branches")) return List.of();
		if (!(object.get("branches") instanceof JsonArray list)) return parser.fail(at + "branches", "expected a list like [{\"on\": \"click\", \"move\": \"mypack:kick\"}]");
		List<Move.Branch> branches = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			Move.Branch branch = branch(list.get(i), at + "branches[" + i + "]", weapon, parser);
			if (branch != null) branches.add(branch);
		}
		return List.copyOf(branches);
	}

	@Nullable
	private static Move.Branch branch(JsonElement json, String path, boolean weapon, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail(path, "expected an object like {\"on\": \"click\", \"move\": \"mypack:kick\"}");
		String at = path + ".";
		unknownKeys(object, BRANCH_KEYS, at, parser);
		Move.Trigger on = object.get("on") instanceof JsonPrimitive p && p.isString() ? enumOf(Move.Trigger.class, p.getAsString()) : null;
		if (on == null) parser.fail(at + "on", object.has("on") ? "expected click, hold, release, use, key_1 to key_4, hit or land" : "missing \"on\"");
		else if (weapon && on != Move.Trigger.CLICK && !on.name().startsWith("KEY_")) parser.fail(at + "on", "weapon branches only start on click or key_1 to key_4");

		boolean stop = flag(object, "stop", false, at, parser);
		ResourceLocation move = object.has("move") ? id(object.get("move"), at + "move", parser) : null;
		if (stop && object.has("move")) parser.fail(at + "stop", "use move or stop, not both");
		else if (!stop && !object.has("move")) parser.fail(path, "needs a \"move\" or \"stop\": true");
		else if (stop && weapon) parser.fail(at + "stop", "weapon branches can't stop, there's no move running");

		if (weapon) {
			for (String key : List.of("after", "before")) {
				if (object.has(key)) parser.fail(at + key, "weapon branches have no phase to time");
			}
		}
		float after = number(object, "after", 0, 1, at, parser);
		float before = number(object, "before", 1, 1, at, parser);
		if (after >= before) parser.fail(at + "before", "has to come after \"after\"");

		Move.Conditions conditions = Move.Conditions.NONE;
		if (object.get("if") instanceof JsonObject check) conditions = conditions(check, at + "if.", parser);
		else if (object.has("if")) parser.fail(at + "if", "expected an object like {\"ground\": false}");
		return new Move.Branch(on, move, after, before, conditions);
	}

	private static Move.Conditions conditions(JsonObject object, String at, Parser parser) {
		unknownKeys(object, IF_KEYS, at, parser);
		int held = whole(object, "held", 0, Moves.MAX_TICKS, at, parser);
		int recentHits = 0;
		if (object.get("recent_hits") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() > 0) recentHits = p.getAsInt();
		else if (object.has("recent_hits")) parser.fail(at + "recent_hits", "expected a whole number above 0");
		int within = whole(object, "within", 100, Moves.MAX_TICKS, at, parser);
		if (object.has("within") && !object.has("recent_hits")) parser.fail(at + "within", "only goes with \"recent_hits\"");
		else if (within == 0) parser.fail(at + "within", "expected whole ticks, 1 to " + Moves.MAX_TICKS);
		return new Move.Conditions(state(object, "ground", at, parser), state(object, "sprinting", at, parser), state(object, "sneaking", at, parser), state(object, "falling", at, parser), held, recentHits,
			within);
	}

	@Nullable
	private static Move.Sound sound(JsonElement json, String path, Parser parser) {
		ResourceLocation id;
		float volume = 1, pitch = 1;
		if (json instanceof JsonPrimitive) {
			id = id(json, path, parser);
		} else if (json instanceof JsonObject object) {
			String at = path + ".";
			unknownKeys(object, SOUND_KEYS, at, parser);
			id = object.has("id") ? id(object.get("id"), at + "id", parser) : parser.fail(at + "id", "missing \"id\"");
			volume = number(object, "volume", 1, 10, at, parser);
			pitch = number(object, "pitch", 1, 2, at, parser);
			if (pitch < 0.5F) parser.fail(at + "pitch", "expected a number, 0.5 to 2");
		} else {
			return parser.fail(path, "expected a sound id, or {\"id\": \"mypack:swing\", \"volume\": 1, \"pitch\": 1}");
		}
		return id == null ? null : new Move.Sound(Holder.direct(SoundEvent.createVariableRangeEvent(id)), volume, pitch);
	}

	@Nullable
	private static ResourceLocation particle(JsonElement json, String path, Parser parser) {
		ResourceLocation id = id(json, path, parser);
		if (id != null && !(BuiltInRegistries.PARTICLE_TYPE.get(id) instanceof SimpleParticleType)) return parser.fail(path, "unknown particle '" + id + "', or one that needs settings like dust");
		return id;
	}

	@Nullable
	private static ResourceLocation script(JsonObject object, String key, String at, Function<ResourceLocation, Map<String, ValueType>> functions, Parser parser) {
		if (!object.has(key)) return null;
		ResourceLocation id = id(object.get(key), at + key, parser);
		if (id == null) return null;
		Map<String, ValueType> params = functions.apply(id);
		if (params == null) return parser.fail(at + key, "unknown function '" + id + "', or it failed to load");
		params.forEach((name, type) -> {
			ValueType given = name.equals("this") ? ValueType.PLAYER : name.equals("target") && key.equals("hit") ? ValueType.LIVING : null;
			if (given == null) parser.fail(at + key, id + " takes $" + name + ", " + key + " scripts only get $this" + (key.equals("hit") ? " and $target" : ""));
			else if (!type.accepts(given)) parser.fail(at + key, id + " takes $" + name + " as " + type + ", it gets a " + given);
		});
		return id;
	}

	public static Move.Movement movement(JsonObject object, float start, float end, String times, String at, Parser parser) {
		Vec3 impulse = object.has("impulse") ? vector(object.get("impulse"), at + "impulse", MAX_IMPULSE, false, parser) : Vec3.ZERO;
		boolean body = false;
		if (object.has("relative")) {
			String relative = object.get("relative") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
			if (relative.equals("body")) body = true;
			else if (!relative.equals("look")) parser.fail(at + "relative", "expected \"look\" or \"body\"");
		}
		float input = number(object, "input", 1, MAX_IMPULSE, at, parser);
		boolean turn = flag(object, "turn", true, at, parser);
		List<Move.Spot> keys = new ArrayList<>();
		if (object.get("keyframes") instanceof JsonObject list && list.size() > 0) {
			if (object.has("impulse")) parser.fail(at + "keyframes", "use impulse or keyframes, not both");
			list.entrySet().forEach(entry -> spot(entry.getKey(), entry.getValue(), start, end, times, keys, at + "keyframes." + entry.getKey(), parser));
			keys.sort(Comparator.comparingDouble(Move.Spot::at));
		} else if (object.has("keyframes")) {
			parser.fail(at + "keyframes", "expected keyframes by time, like {\"" + end + "\": [2, 3, 0]}");
		}
		return new Move.Movement(impulse, List.copyOf(keys), flag(object, "reset", false, at, parser), body, input, turn);
	}

	private static void spot(String name, JsonElement json, float start, float end, String times, List<Move.Spot> keys, String path, Parser parser) {
		float time = Animations.isNumber(name) ? (Float.parseFloat(name) - start) / (end - start) : 0;
		if (time <= 0 || time > 1) {
			parser.fail(path, "expected " + times);
			return;
		}
		if (keys.stream().anyMatch(key -> key.at() == time)) {
			parser.fail(path, "there's already a keyframe at that time");
			return;
		}
		Easing easing = Easing.LINEAR;
		if (json instanceof JsonObject key) {
			unknownKeys(key, SPOT_KEYS, path + ".", parser);
			if (key.has("easing")) easing = key.get("easing") instanceof JsonPrimitive p && p.isString() ? Easing.byName(p.getAsString()) : null;
			if (easing == null || easing == Easing.STEP || easing == Easing.CATMULLROM) parser.fail(path + ".easing", "expected an easing like \"easeOutQuad\"");
			json = key.get("to");
			path += ".to";
		}
		keys.add(new Move.Spot(time, vector(json, path, MAX_RANGE, false, parser), easing));
	}

	private static Move.Hit hit(JsonObject object, String at, Parser parser) {
		unknownKeys(object, HIT_KEYS, at, parser);
		Move.Shape shape = object.get("shape") instanceof JsonPrimitive p && p.isString() ? enumOf(Move.Shape.class, p.getAsString()) : null;
		if (shape == null) parser.fail(at + "shape", object.has("shape") ? "expected \"arc\", \"box\", \"sphere\", \"blade\" or \"thrown\"" : "missing \"shape\"");

		InteractionHand hand = hand(object, at, parser);
		Move.Area area = area(object, shape, at, parser);
		if (shape == Move.Shape.BLADE) {
			bladeKeys(object, at, parser);
		} else if (shape == Move.Shape.THROWN) {
			thrownKeys(object, "before", area, at, parser);
		}
		List<Move.Key> keys = keys(object, area, 0, 1, "how far into the phase it is, 0 to 1", at, parser);
		float damage = number(object, "damage", 1, MAX_DAMAGE, at, parser);
		float cleave = number(object, "cleave", shape == Move.Shape.BLADE ? 0.5F : 1, MAX_DAMAGE, at, parser);
		float knockback = number(object, "knockback", 1, MAX_DAMAGE, at, parser);
		int hitstun = whole(object, "hitstun", 0, Moves.MAX_TICKS, at, parser);
		boolean ignoreIframes = flag(object, "ignore_iframes", false, at, parser);
		Boolean crit = state(object, "crit", at, parser);
		Move.Interrupt interrupt = null;
		if (object.get("interrupt") instanceof JsonObject block) {
			String path = at + "interrupt.";
			unknownKeys(block, INTERRUPT_KEYS, path, parser);
			Move.Sound sound = block.has("sound") ? sound(block.get("sound"), path + "sound", parser) : INTERRUPT_SOUND;
			ResourceLocation particle = block.has("particle") ? particle(block.get("particle"), path + "particle", parser) : INTERRUPT_PARTICLE;
			interrupt = new Move.Interrupt(number(block, "damage", 1, MAX_DAMAGE, path, parser), whole(block, "hitstun", 0, Moves.MAX_TICKS, path, parser), sound, particle,
				whole(block, "freeze", 4, MAX_FREEZE, path, parser), number(block, "shake", 2, MAX_SHAKE, path, parser));
		} else if (object.has("interrupt")) {
			parser.fail(at + "interrupt", "expected an object like {\"damage\": 1.5, \"hitstun\": 10}");
		}
		if (shape != Move.Shape.BLADE) {
			for (String key : List.of("from", "to")) {
				if (object.has(key)) parser.fail(at + key, "only blade hits use " + key);
			}
		}
		float after = number(object, "after", 0, 1, at, parser), before = number(object, "before", 1, 1, at, parser);
		float from = number(object, "from", 0, 1, at, parser), to = number(object, "to", 1, 1, at, parser);
		if (after >= before && shape != Move.Shape.THROWN) parser.fail(at + "before", "has to be above \"after\"");
		if (from >= to) parser.fail(at + "to", "has to be above \"from\"");
		Move.Sound sound = object.has("sound") ? sound(object.get("sound"), at + "sound", parser) : null;
		ResourceLocation particle = object.has("particle") ? particle(object.get("particle"), at + "particle", parser) : null;
		int freeze = whole(object, "freeze", 2, MAX_FREEZE, at, parser);
		float shake = number(object, "shake", 1, MAX_SHAKE, at, parser);
		return new Move.Hit(hand, area, keys, damage, cleave, knockback, hitstun, ignoreIframes, crit, interrupt, after, before, from, to, sound, particle, freeze, shake, thrown(object, shape, at, parser));
	}

	public static InteractionHand hand(JsonObject object, String at, Parser parser) {
		if (!object.has("hand")) return InteractionHand.MAIN_HAND;
		String name = object.get("hand") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		if (name.equals("off")) return InteractionHand.OFF_HAND;
		if (!name.equals("main")) parser.fail(at + "hand", "expected \"main\" or \"off\"");
		return InteractionHand.MAIN_HAND;
	}

	public static void bladeKeys(JsonObject object, String at, Parser parser) {
		for (String key : List.of("offset", "yaw", "keyframes")) {
			if (object.has(key)) parser.fail(at + key, "blade hits follow the animation, they don't use " + key);
		}
	}

	public static void thrownKeys(JsonObject object, String end, Move.Area area, String at, Parser parser) {
		for (String key : List.of("offset", "yaw", "keyframes", end)) {
			if (object.has(key)) parser.fail(at + key, "thrown hits fly where you look, they don't use " + key);
		}
		if (object.has("hand")) parser.fail(at + "hand", "thrown hits are always the main hand");
		if (area.range() > 0 && area.range() < 1) parser.fail(at + "range", "expected blocks, 1 to " + (int) MAX_RANGE);
	}

	@Nullable
	public static Move.Thrown thrown(JsonObject object, @Nullable Move.Shape shape, String at, Parser parser) {
		if (shape != Move.Shape.THROWN) {
			for (String key : List.of("speed", "width", "pierce", "returns", "recall", "spin", "tilt")) {
				if (object.has(key)) parser.fail(at + key, "only thrown hits use " + key);
			}
			return null;
		}
		int pierce = 0;
		if (object.get("pierce") instanceof JsonPrimitive p && Parser.whole(p) && p.getAsInt() >= 0) pierce = p.getAsInt();
		else if (object.has("pierce")) parser.fail(at + "pierce", "expected a whole number, 0 goes through everyone");
		return new Move.Thrown(number(object, "speed", 1.2F, 0.1F, 4, at, parser), number(object, "width", 0.8F, 0.1F, 4, at, parser), pierce, flag(object, "returns", true, at, parser),
			flag(object, "recall", false, at, parser), number(object, "spin", 40, -180, 180, at, parser), number(object, "tilt", 0, -180, 180, at, parser));
	}

	public static Move.Area area(JsonObject object, @Nullable Move.Shape shape, String at, Parser parser) {
		return area(object, new Move.Area(shape, 0, 90, Vec3.ZERO, Vec3.ZERO, 0), shape != Move.Shape.BLADE, at, parser);
	}

	public static List<Move.Key> keys(JsonObject object, Move.Area area, float start, float end, String times, String at, Parser parser) {
		List<Move.Key> keys = new ArrayList<>();
		if (object.get("keyframes") instanceof JsonObject list && list.size() > 0) {
			list.entrySet().forEach(entry -> {
				String path = at + "keyframes." + entry.getKey();
				float time = Animations.isNumber(entry.getKey()) ? (Float.parseFloat(entry.getKey()) - start) / (end - start) : -1;
				if (time < 0 || time > 1) {
					parser.fail(path, "expected " + times);
				} else if (keys.stream().anyMatch(key -> key.at() == time)) {
					parser.fail(path, "there's already a keyframe at that time");
				} else if (entry.getValue() instanceof JsonObject key) {
					unknownKeys(key, AREA_KEYS, path + ".", parser);
					keys.add(new Move.Key(time, area(key, area, false, path + ".", parser)));
				} else {
					parser.fail(path, "expected an object");
				}
			});
			keys.sort(Comparator.comparingDouble(Move.Key::at));
		} else if (object.has("keyframes")) {
			parser.fail(at + "keyframes", "expected keyframes by time, like {\"" + start + "\": {\"yaw\": -60}, \"" + end + "\": {\"yaw\": 60}}");
		}
		return List.copyOf(keys);
	}

	private static Move.Area area(JsonObject object, Move.Area base, boolean required, String at, Parser parser) {
		Move.Shape shape = base.shape();
		float range = base.range();
		Vec3 size = base.size();
		if (shape == Move.Shape.BOX) {
			if (object.has("range")) parser.fail(at + "range", "box hits use size, not range");
			if (object.has("size")) size = vector(object.get("size"), at + "size", MAX_RANGE, true, parser);
			else if (required) parser.fail(at + "size", "missing \"size\", like [2, 2, 3]");
		} else if (shape != null) {
			if (object.has("size")) parser.fail(at + "size", "only box hits use size");
			if (object.get("range") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, MAX_RANGE, false)) range = p.getAsFloat();
			else if (required || object.has("range")) parser.fail(at + "range", object.has("range") ? "expected blocks above 0, up to " + (int) MAX_RANGE : "missing \"range\"");
		}
		float angle = base.angle();
		if (shape == Move.Shape.ARC && object.has("angle")) {
			if (object.get("angle") instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsFloat(), 0, 360, false)) angle = p.getAsFloat();
			else parser.fail(at + "angle", "expected degrees, above 0 and up to 360");
		} else if (shape != null && shape != Move.Shape.ARC && object.has("angle")) {
			parser.fail(at + "angle", "only arc hits use angle");
		}
		Vec3 offset = object.has("offset") ? vector(object.get("offset"), at + "offset", MAX_RANGE, false, parser) : base.offset();
		float yaw = base.yaw();
		if (object.get("yaw") instanceof JsonPrimitive p && p.isNumber() && Math.abs(p.getAsFloat()) <= 360) yaw = p.getAsFloat();
		else if (object.has("yaw")) parser.fail(at + "yaw", "expected degrees, -360 to 360");
		return new Move.Area(shape, range, angle, size, offset, yaw);
	}

	private static Vec3 vector(JsonElement json, String path, float max, boolean positive, Parser parser) {
		if (json instanceof JsonArray array && array.size() == 3) {
			double[] values = new double[3];
			for (int i = 0; i < 3; i++) {
				if (array.get(i) instanceof JsonPrimitive p && p.isNumber() && inRange(p.getAsDouble(), positive ? 0 : -max, max, !positive)) values[i] = p.getAsDouble();
				else parser.fail(path + "[" + i + "]", (positive ? "expected a number above 0" : "expected a number from -" + (int) max) + ", up to " + (int) max);
			}
			return new Vec3(values[0], values[1], values[2]);
		}
		parser.fail(path, positive ? "expected [width, height, depth]" : "expected [forward, up, right]");
		return Vec3.ZERO;
	}

	private MoveParser() {
	}
}
