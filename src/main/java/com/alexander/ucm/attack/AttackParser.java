package com.alexander.ucm.attack;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationWindow;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.move.WeaponParser;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.NodeSpec;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import static com.alexander.ucm.move.Fields.*;

final class AttackParser {
	private static final Set<String> KEYS = Set.of("name", "description", "input", "holding", "offhand", "after", "can_start", "vanilla_attack", "priority", "cooldown", "charging", "start");
	private static final Set<String> CHARGING_KEYS = Set.of("animation", "after", "first_person");
	private static final Set<String> AFTER_KEYS = Set.of("attack", "window");
	private static final ResourceLocation PLAY_ANIMATION = Constants.id("play_animation");
	private static final Set<String> SENT = Set.of("type", "of", "animation", "speed", "swing_time", "hand", "first_person", "lean", "fade_in", "fade_out",
		"loop", "duration");

	@Nullable
	static Attack parse(ResourceLocation file, JsonElement json, @Nullable HolderLookup.Provider registries, DynamicOps<JsonElement> ops,
		@Nullable Function<Expr, Attack.Start> starts, @Nullable Set<ResourceLocation> stateFiles, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		unknownKeys(object, KEYS, "", parser);
		Component name = object.has("name") ? MoveParser.name(object.get("name"), parser) : null;
		Component description = object.has("description") ? MoveParser.text(object.get("description"), "description", parser) : null;

		Move.Trigger input = object.get("input") instanceof JsonPrimitive p && p.isString() ? Move.Trigger.parse(p.getAsString()) : null;
		if (input == null && object.has("input")) {
			parser.fail("input", "expected click, hold, release, use, key_1 to key_4, hit, land or the id of a key like \"mypack:dodge\"");
		} else if ((Move.Trigger.HIT.equals(input) || Move.Trigger.LAND.equals(input)) && !object.has("after")) {
			parser.fail("after", "missing \"after\", " + object.get("input").getAsString() + " only starts an attack out of another one");
		} else if (object.has("charging") && !Move.Trigger.HOLD.equals(input) && !Move.Trigger.RELEASE.equals(input)) {
			parser.fail("charging", "only an attack with input hold or release can charge");
		}

		Weapon.Items holding = object.has("holding") ? WeaponParser.items(object, "holding", ops, parser) : null;
		Weapon.Items offhand = object.has("offhand") ? WeaponParser.items(object, "offhand", ops, parser) : null;
		List<Attack.After> after = object.has("after") ? after(object.get("after"), parser) : List.of();

		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && Parser.whole(p)) priority = p.getAsInt();
		else if (object.has("priority")) parser.fail("priority", "expected a whole number");
		int cooldown = whole(object, "cooldown", 0, Moves.MAX_TICKS, "", parser);

		Attack.Charging charging = object.has("charging") ? charging(object.get("charging"), parser) : null;

		Expr check = object.has("can_start") ? parser.expr(object.get("can_start"), "can_start") : null;
		boolean vanillaAttack = false;
		if (object.get("vanilla_attack") instanceof JsonPrimitive p && p.isBoolean()) vanillaAttack = p.getAsBoolean();
		else if (object.has("vanilla_attack")) parser.fail("vanilla_attack", "expected true or false");
		Expr actions = object.has("start") ? parser.expr(object.get("start"), "start") : null;
		if (starts != null && !object.has("start")) parser.fail("start", "missing \"start\"");
		if (parser.failed()) return null;

		int before = errors.size();
		CanStart canStart = check == null ? null : CanStart.compile(check, registries, stateFiles, errors);
		Attack.Start start = starts == null ? null : starts.apply(actions);
		if (errors.size() > before) return null;
		return new Attack(file.withPath(file.getPath().substring(Attacks.ATTACKS.length())), name, description, input, holding, offhand,
			after, canStart, vanillaAttack, priority, cooldown, charging, play(actions), start);
	}

	@Nullable
	private static Attack.Charging charging(JsonElement json, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("charging", "expected an object like {\"animation\": \"mypack:charge\"}");
		unknownKeys(object, CHARGING_KEYS, "charging.", parser);
		Moves.View firstPerson = new Moves.View(null, false);
		if (object.has("first_person")) {
			JsonElement written = object.get("first_person");
			firstPerson = Moves.view(written);
			if (firstPerson == null || written instanceof JsonObject model && model.size() > 1) {
				parser.fail("charging.first_person", "expected \"vanilla\", \"model\", an animation id or {\"model\": id}");
			}
		}
		return new Attack.Charging(id(object.get("animation"), "charging.animation", parser),
			whole(object, "after", 4, Moves.MAX_TICKS, "charging.", parser), firstPerson);
	}

	private static List<Attack.After> after(JsonElement json, Parser parser) {
		if (json instanceof JsonArray list && list.isEmpty()) return parser.fail("after", "expected an attack id or a list of them");
		List<Attack.After> after = new ArrayList<>();
		List<JsonElement> entries = json instanceof JsonArray list ? list.asList() : List.of(json);
		for (int i = 0; i < entries.size(); i++) {
			String path = json instanceof JsonArray ? "after[" + i + "]" : "after";
			if (!(entries.get(i) instanceof JsonObject object)) {
				after.add(new Attack.After(id(entries.get(i), path, parser), Attack.COMBO));
				continue;
			}
			unknownKeys(object, AFTER_KEYS, path + ".", parser);
			String window = object.get("window") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : Attack.COMBO;
			if (object.has("window") && !(object.get("window") instanceof JsonPrimitive p && p.isString() && Parser.isName(window))) {
				parser.fail(path + ".window", "expected the name of a window, like \"combo\"");
			}
			after.add(new Attack.After(id(object.get("attack"), path + ".attack", parser), window));
		}
		return List.copyOf(after);
	}

	// separate step, a client has no list of pack keys when it loads
	static boolean checkKey(Attack attack, Set<ResourceLocation> keys, List<LoadError> errors) {
		ResourceLocation key = attack.input() == null ? null : attack.input().key();
		if (key == null || keys.contains(key)) return true;
		errors.add(new LoadError(attack.file(), "input", PackKey.unknown(key)));
		return false;
	}

	static boolean checkAnimations(Attack attack, JsonObject file, Predicate<ResourceLocation> animations, List<LoadError> errors) {
		Parser parser = new Parser(attack.file(), errors);
		if (attack.charging() != null) {
			ResourceLocation charge = attack.charging().animation(), firstPerson = attack.charging().firstPerson().animation();
			if (!animations.test(charge)) parser.fail("charging.animation", "unknown animation '" + charge + "'");
			if (charge.equals(firstPerson)) {
				parser.fail("charging.first_person", "first_person is the same as animation, first person needs its own file");
			} else if (firstPerson != null && !animations.test(firstPerson)) {
				parser.fail("charging.first_person", "unknown animation '" + firstPerson + "'");
			}
		}
		if (attack.animation() == null) return !parser.failed();
		ResourceLocation animation = attack.animation().animation(), firstPerson = attack.animation().firstPerson().animation();
		String at = file.get("start") instanceof JsonArray ? "start[0]." : "start.";
		if (attack.charging() != null && animation.equals(attack.charging().animation())) {
			parser.fail("charging.animation", "charging.animation is the same as the animation of the attack, it needs its own");
		}
		if (!animations.test(animation)) parser.fail(at + "animation", "unknown animation '" + animation + "'");
		if (animation.equals(firstPerson)) parser.fail(at + "first_person", "first_person is the same as animation, first person needs its own file");
		else if (firstPerson != null && !animations.test(firstPerson)) parser.fail(at + "first_person", "unknown animation '" + firstPerson + "'");
		return !parser.failed();
	}

	// needs every attack loaded first
	static boolean checkAfter(Attack attack, JsonObject file, Map<ResourceLocation, Attack> attacks, Set<ResourceLocation> files,
		Map<ResourceLocation, List<AnimationWindow>> windows, List<LoadError> errors) {
		Parser parser = new Parser(attack.file(), errors);
		for (int i = 0; i < attack.after().size(); i++) {
			Attack.After after = attack.after().get(i);
			String path = file.get("after") instanceof JsonArray ? "after[" + i + "]" : "after";
			Attack other = attacks.get(after.attack());
			if (other == null) {
				boolean failed = files.contains(after.attack().withPrefix(Attacks.ATTACKS));
				parser.fail(path, failed ? "uses attack " + after.attack() + ", which failed to load" : "unknown attack '" + after.attack() + "'");
			} else if (other.animation() == null) {
				parser.fail(path, after.attack() + " has no windows, its start has to begin with a play_animation for $this with fixed values");
			} else if (windows.getOrDefault(other.animation().animation(), List.of()).stream().noneMatch(window -> window.name().equals(after.window()))) {
				parser.fail(path, "the animation of " + after.attack() + ", " + other.animation().animation() +
					", has no window '" + after.window() + "'");
			}
		}
		return !parser.failed();
	}

	@Nullable
	private static Attack.Play play(@Nullable Expr start) {
		Expr first = start;
		if (start instanceof Expr.ListOf list) first = list.items().isEmpty() ? null : list.items().getFirst();
		if (!(first instanceof NodeSpec node) || !node.type().equals(PLAY_ANIMATION)) return null;
		if (!(node.args().get("of") instanceof Expr.Var of && of.name().equals("this"))) return null;
		Map<String, Expr> args = node.args();
		for (String key : List.of("animation", "speed", "swing_time", "hand", "lean", "fade_in", "fade_out", "loop", "duration")) {
			if (args.containsKey(key) && !(args.get(key) instanceof Expr.Literal)) return null;
		}
		ResourceLocation animation = Parser.id(literal(args, "animation", new JsonPrimitive("")).getAsString());
		Moves.View firstPerson = args.containsKey("first_person") ? Moves.view(args.get("first_person").encode()) : new Moves.View(null, false);
		float speed = literal(args, "speed", new JsonPrimitive(1)).getAsFloat();
		double fadeIn = literal(args, "fade_in", new JsonPrimitive(3)).getAsDouble();
		double fadeOut = literal(args, "fade_out", new JsonPrimitive(3)).getAsDouble();
		double duration = literal(args, "duration", new JsonPrimitive(Double.POSITIVE_INFINITY)).getAsDouble();
		// leave out values the server's play block would refuse at run time
		if (animation == null || animation.getPath().isEmpty() || firstPerson == null || speed <= 0 || speed > Playing.MAX_SPEED || fadeIn < 0 || fadeOut < 0
			|| duration <= 0 || args.containsKey("duration") && duration == Double.POSITIVE_INFINITY) {
			return null;
		}
		boolean swingTime = literal(args, "swing_time", new JsonPrimitive(false)).getAsBoolean();
		boolean lean = literal(args, "lean", new JsonPrimitive(true)).getAsBoolean();
		boolean off = literal(args, "hand", new JsonPrimitive("main")).getAsString().equals("off");
		InteractionHand hand = off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		Animation.Loop loop = args.containsKey("loop") ? Animation.Loop.of(literal(args, "loop", new JsonPrimitive(false)).getAsBoolean()) : null;
		return new Attack.Play(animation, speed, swingTime, hand, firstPerson, lean, (int) fadeIn, (int) fadeOut, loop, Playing.ticks(duration));
	}

	private static JsonPrimitive literal(Map<String, Expr> args, String key, JsonPrimitive fallback) {
		return args.get(key) instanceof Expr.Literal literal ? literal.value() : fallback;
	}

	static JsonElement forClients(Attack attack, JsonObject file) {
		JsonObject sent = file.deepCopy();
		JsonElement start = sent.remove("start");
		if (attack.animation() == null) return sent;
		JsonObject play = (start instanceof JsonArray list ? list.get(0) : start).getAsJsonObject();
		play.keySet().retainAll(SENT);
		sent.add("start", play);
		return sent;
	}

	private AttackParser() {
	}
}
