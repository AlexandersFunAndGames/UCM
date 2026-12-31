package com.alexander.ucm.state;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.event.ScriptEvent;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Modifiers;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;

// length is in ticks, -1 runs until stopped
public record StateFile(ResourceLocation id, int length, List<ResourceLocation> effects, List<Boost> modifiers, EnumSet<Prevents> prevents, boolean keepOnDeath,
		@Nullable ScriptEvent onStart, @Nullable ScriptEvent onTick, @Nullable ScriptEvent onEnd) {
	public static final String STATES = "states/";
	private static final int MAX_EFFECTS = 8, MAX_MODIFIERS = 16;
	private static final Set<String> KEYS = Set.of("length", "effects", "modifiers", "prevents", "keep_on_death", "on_start", "on_tick", "on_end");
	private static final Set<String> MODIFIER_KEYS = Set.of("attribute", "amount", "operation");

	public enum Prevents {
		ATTACK, USE_ITEM
	}

	public record Boost(Holder<Attribute> attribute, AttributeModifier modifier) {
	}

	// compile gives null when the actions have an error
	@Nullable
	public static StateFile parse(ResourceLocation file, JsonElement json, Set<ResourceLocation> effects, Set<ResourceLocation> effectFiles,
		BiFunction<Expr, Trigger, ScriptEvent> compile, Parser parser) {
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		checkKeys(object, "", KEYS, parser);
		ResourceLocation id = file.withPath(file.getPath().substring(STATES.length()));
		int length = object.has("length") ? length(object.get("length"), parser) : -1;
		List<ResourceLocation> held = object.has("effects") ? effects(object.get("effects"), effects, effectFiles, parser) : List.of();
		List<Boost> modifiers = object.has("modifiers") ? modifiers(object.get("modifiers"), id, parser) : List.of();
		EnumSet<Prevents> prevents = object.has("prevents") ? prevents(object.get("prevents"), parser) : EnumSet.noneOf(Prevents.class);
		boolean keep = object.get("keep_on_death") instanceof JsonPrimitive p && p.getAsBoolean();
		if (object.has("keep_on_death") && !(object.get("keep_on_death") instanceof JsonPrimitive p && p.isBoolean())) {
			parser.fail("keep_on_death", "expected true or false");
		}
		Expr start = actions(object, "on_start", parser), tick = actions(object, "on_tick", parser), end = actions(object, "on_end", parser);
		if (parser.failed()) return null;

		ScriptEvent onStart = start == null ? null : compile.apply(start, Triggers.STATE_START);
		ScriptEvent onTick = tick == null ? null : compile.apply(tick, Triggers.STATE_START);
		ScriptEvent onEnd = end == null ? null : compile.apply(end, Triggers.STATE_END);
		if (start != null && onStart == null || tick != null && onTick == null || end != null && onEnd == null) return null;
		return new StateFile(id, length, held, modifiers, prevents, keep, onStart, onTick, onEnd);
	}

	private static void checkKeys(JsonObject json, String at, Set<String> known, Parser parser) {
		for (String key : json.keySet()) {
			if (!known.contains(key)) parser.fail(at + key, "unknown key '" + key + "'");
		}
	}

	private static int length(JsonElement json, Parser parser) {
		double seconds = json instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : 0;
		if (seconds < 0.05 || seconds > Scripts.MAX_SECONDS) parser.fail("length", "expected a number of seconds from 0.05 to " + Scripts.MAX_SECONDS);
		return (int) Math.round(seconds * 20);
	}

	private static List<ResourceLocation> effects(JsonElement json, Set<ResourceLocation> known, Set<ResourceLocation> files, Parser parser) {
		List<ResourceLocation> effects = new ArrayList<>();
		if (!(json instanceof JsonArray list) || list.size() > MAX_EFFECTS) {
			parser.fail("effects", "expected a list of up to " + MAX_EFFECTS + " effect files");
			return effects;
		}
		for (int i = 0; i < list.size(); i++) {
			String at = "effects[" + i + "]";
			ResourceLocation effect = parser.id(list.get(i), at, parser.namespace());
			if (effect != null && !known.contains(effect)) parser.fail(at, EffectFile.unknown(effect, files));
			effects.add(effect);
		}
		return effects;
	}

	private static List<Boost> modifiers(JsonElement json, ResourceLocation id, Parser parser) {
		List<Boost> modifiers = new ArrayList<>();
		if (!(json instanceof JsonArray list) || list.size() > MAX_MODIFIERS) {
			parser.fail("modifiers", "expected a list of up to " + MAX_MODIFIERS + " modifiers");
			return modifiers;
		}
		for (int i = 0; i < list.size(); i++) {
			String at = "modifiers[" + i + "]";
			if (!(list.get(i) instanceof JsonObject modifier)) {
				parser.fail(at, "expected an object with an attribute, an amount and an operation");
				continue;
			}
			checkKeys(modifier, at + ".", MODIFIER_KEYS, parser);
			String name = text(modifier, "attribute"), operationName = text(modifier, "operation");
			Holder<Attribute> attribute = Modifiers.attribute(name);
			if (attribute == null) parser.fail(at + ".attribute", "unknown attribute '" + name + "'");
			AttributeModifier.Operation operation = Modifiers.operation(operationName);
			if (operation == null) parser.fail(at + ".operation", Modifiers.unknownOperation(operationName));
			double amount = modifier.get("amount") instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : Double.NaN;
			if (!Double.isFinite(amount)) parser.fail(at + ".amount", "expected a number");
			if (attribute == null || operation == null) continue;
			modifiers.add(new Boost(attribute, new AttributeModifier(id.withPath(path -> STATES + path + "/" + modifiers.size()), amount, operation)));
		}
		return modifiers;
	}

	private static EnumSet<Prevents> prevents(JsonElement json, Parser parser) {
		EnumSet<Prevents> prevents = EnumSet.noneOf(Prevents.class);
		if (!(json instanceof JsonArray list)) {
			parser.fail("prevents", "expected a list with \"attack\", \"use_item\" or both");
			return prevents;
		}
		for (int i = 0; i < list.size(); i++) {
			switch (list.get(i) instanceof JsonPrimitive p ? p.getAsString() : "") {
				case "attack" -> prevents.add(Prevents.ATTACK);
				case "use_item" -> prevents.add(Prevents.USE_ITEM);
				default -> parser.fail("prevents[" + i + "]", "expected \"attack\" or \"use_item\"");
			}
		}
		return prevents;
	}

	private static String text(JsonObject json, String key) {
		return json.get(key) instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
	}

	@Nullable
	private static Expr actions(JsonObject json, String key, Parser parser) {
		return json.has(key) ? parser.expr(json.get(key), key) : null;
	}

	// why a state isn't there, files are the ones that exist
	public static String unknown(ResourceLocation id, Set<ResourceLocation> files) {
		if (files.contains(id.withPrefix(STATES))) return "state " + id + " failed to load";
		return "unknown state '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/states/" + id.getPath() + ".json";
	}

	public Stream<ScriptEvent> actions() {
		return Stream.of(onStart, onTick, onEnd).filter(Objects::nonNull);
	}

	// transient, so a deleted file can't leave them in a save
	void addModifiers(LivingEntity entity) {
		for (Boost boost : modifiers) {
			AttributeInstance instance = entity.getAttribute(boost.attribute);
			if (instance != null) instance.addOrUpdateTransientModifier(boost.modifier);
		}
	}

	void removeModifiers(LivingEntity entity) {
		for (Boost boost : modifiers) {
			AttributeInstance instance = entity.getAttribute(boost.attribute);
			if (instance != null) instance.removeModifier(boost.modifier.id());
		}
	}
}
