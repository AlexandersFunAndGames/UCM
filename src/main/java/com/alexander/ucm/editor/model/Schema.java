package com.alexander.ucm.editor.model;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.event.Trigger;
import com.alexander.ucm.event.Triggers;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptRegistries;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Overrides;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.script.node.Nodes;
import com.alexander.ucm.store.DataKey;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.pathfinder.PathType;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

public record Schema(ResourceLocation file, IdSource ids, Map<String, ValueType> given) {
	private static final Shape CONDITION = new Value(ValueType.BOOLEAN, null);
	private static final Shape ANY = new Value(ValueType.ANY, null);
	private static final Shape ENTITIES = new Ids(IdKind.ENTITIES);
	private static final Shape TYPES = new Types(ValueType.names());
	private static final Shape STORABLE = new Types(DataKey.TYPES);

	private static final Obj EVENT = object(
		required("trigger", Simple.TRIGGER),
		field("entities", ENTITIES),
		field("priority", Simple.WHOLE, "0"),
		field("key", new Ids(IdKind.DATA_KEY)),
		required("actions", Simple.ACTIONS));
	private static final Obj FUNCTION = object(
		field("params", new Dict(null, TYPES)),
		field("returns", TYPES),
		field("body", Simple.ACTIONS),
		field("result", ANY),
		field("value", ANY));
	private static final Obj OVERRIDE = object(
		required("target", Simple.STRING),
		field("path", Simple.STRING),
		required("replace", Simple.EXPR),
		field("priority", Simple.WHOLE, "0"));
	private static final Obj PHASE = object(
		required("name", Simple.STRING),
		field("duration", Simple.NUMBER),
		field("windup", Simple.BOOLEAN, "false"),
		field("until", CONDITION),
		field("start", Simple.ACTIONS),
		field("tick", Simple.ACTIONS));
	private static final Obj GOAL = object(
		required("entities", ENTITIES),
		field("selector", words("goal", "target", "brain"), "goal"),
		field("activity", new Ids(IdKind.ACTIVITY)),
		required("priority", Simple.WHOLE),
		field("flags", new ListOf(words("move", "look", "jump", "target"))),
		field("replaceable", Simple.BOOLEAN, "true"),
		field("pause_brain", Simple.BOOLEAN),
		field("cooldown", new Value(ValueType.NUMBER, null), "0"),
		field("state", new Dict(null, TYPES)),
		required("can_start", CONDITION),
		field("can_continue", CONDITION),
		field("start", Simple.ACTIONS),
		field("tick", Simple.ACTIONS),
		field("stop", Simple.ACTIONS),
		field("phases", new ListOf(PHASE)));
	private static final Obj ATTACK = object(
		field("name", Simple.TEXT),
		field("description", Simple.TEXT),
		field("input", new WordsOr(Move.Trigger.BUILT_IN.stream().map(Move.Trigger::name).toList(), IdKind.KEY)),
		field("holding", new ListOf(new Ids(IdKind.ITEM))),
		field("offhand", new ListOf(new Ids(IdKind.ITEM))),
		field("after", new ListOf(new Ids(IdKind.ATTACK))),
		field("can_start", CONDITION),
		field("vanilla_attack", Simple.BOOLEAN, "false"),
		field("charging", object(required("animation", new Ids(IdKind.ANIMATION)), field("after", Simple.WHOLE, "4"),
			field("first_person", new WordsOr(List.of("vanilla", "model"), IdKind.ANIMATION), "vanilla"))),
		required("start", Simple.ACTIONS),
		field("priority", Simple.WHOLE, "0"),
		field("cooldown", Simple.WHOLE, "0"));
	private static final Obj ROW = object(
		required("actions", Simple.ACTIONS));
	private static final Obj FORMULA = object(
		field("value", new Value(ValueType.NUMBER, null)),
		field("statements", Simple.ACTIONS));
	private static final Obj DATA = object(
		required("type", STORABLE),
		field("default", Simple.STRING),
		field("save", Simple.BOOLEAN, "true"),
		field("sync", words("none", "self", "all"), "none"),
		field("keep_on_death", Simple.BOOLEAN, "false"));
	private static final Obj TABLE = object(
		field("keys", words("entity", "item", "text")),
		field("type", STORABLE),
		field("default", Simple.STRING),
		field("replace", Simple.BOOLEAN, "false"),
		field("entries", new Dict(null, Simple.STRING)));
	private static final Obj TYPE_FIELD = object(
		required("type", STORABLE),
		field("default", Simple.STRING));
	private static final Obj TYPE = object(
		required("fields", new Dict(null, TYPE_FIELD)));
	private static final Obj QUERY = object(
		required("value", ANY));
	private static final Shape FORMULAS = new ListOf(Simple.FORMULA);
	private static final Obj PARTICLE = object(
		required("texture", new Ids(IdKind.PARTICLE_SPRITE)),
		field("size", Simple.FORMULA, "0.2"),
		field("size_end", Simple.FORMULA),
		field("color", FORMULAS),
		field("color_end", FORMULAS),
		field("opacity", Simple.FORMULA, "1"),
		field("opacity_end", Simple.FORMULA),
		field("glow", Simple.BOOLEAN, "false"),
		field("spin", Simple.FORMULA, "0"),
		field("face", words("camera", "motion", "ground"), "camera"),
		field("frame_time", Simple.FORMULA, "0.1"),
		field("lifetime", Simple.FORMULA, "1"),
		field("lifetime_spread", Simple.FORMULA, "0"),
		field("motion", FORMULAS),
		field("speed_spread", Simple.FORMULA, "0"),
		field("gravity", Simple.FORMULA, "0"),
		field("drag", Simple.FORMULA, "0"),
		field("acceleration", FORMULAS),
		field("path", FORMULAS),
		field("collide", words("none", "stop", "bounce", "vanish"), "none"),
		field("bounciness", Simple.FORMULA, "0.5"),
		field("trail", object(required("particle", new Ids(IdKind.CUSTOM_PARTICLE)), field("every", Simple.FORMULA, "0.1"))),
		field("on_end", object(required("particle", new Ids(IdKind.CUSTOM_PARTICLE)), field("count", Simple.FORMULA, "1"))),
		field("values", new Dict(null, new Stored(ValueType.ANY))));
	// sound and particle layers in one, the loader sorts them out
	private static final Obj LAYER = object(
		required("type", words("sound", "particle")),
		field("time", Simple.NUMBER, "0"),
		field("sound", new Stored(ValueType.ANY)),
		field("volume", Simple.FORMULA, "1"),
		field("pitch", Simple.FORMULA, "1"),
		field("pitch_spread", Simple.NUMBER, "0"),
		field("source", new Ids(IdKind.SOUND_SOURCE)),
		field("loop", Simple.BOOLEAN, "false"),
		field("fade_in", Simple.NUMBER, "0"),
		field("fade_out", Simple.NUMBER, "0"),
		field("particle", new Ids(IdKind.CUSTOM_PARTICLE)),
		field("count", Simple.FORMULA, "1"),
		field("offset", FORMULAS),
		field("spread", FORMULAS),
		field("motion", FORMULAS),
		field("follow", Simple.BOOLEAN, "false"),
		field("every", Simple.NUMBER, "0"),
		field("until", Simple.NUMBER, "0"),
		field("values", new Dict(null, new Stored(ValueType.ANY))));
	private static final Obj EFFECT = object(
		field("values", new Dict(null, new Stored(ValueType.ANY))),
		required("layers", new ListOf(LAYER)));
	private static final Obj BOOST = object(
		required("attribute", new Ids(IdKind.ATTRIBUTE)),
		required("amount", Simple.NUMBER),
		required("operation", new Ids(IdKind.OPERATION)));
	private static final Obj STATE = object(
		field("length", Simple.NUMBER),
		field("effects", new ListOf(new Ids(IdKind.CUSTOM_EFFECT))),
		field("modifiers", new ListOf(BOOST)),
		field("prevents", new ListOf(words("attack", "use_item"))),
		field("keep_on_death", Simple.BOOLEAN, "false"),
		field("on_start", Simple.ACTIONS),
		field("on_tick", Simple.ACTIONS),
		field("on_end", Simple.ACTIONS));
	private static final Obj ACTIVITY = object(
		field("remove", Simple.BOOLEAN),
		field("before", new Ids(IdKind.ACTIVITY)),
		field("after", new Ids(IdKind.ACTIVITY)),
		field("requires", new Dict(new Ids(IdKind.MEMORY), words("present", "absent", "registered"))));
	private static final Obj AI = object(
		required("entities", ENTITIES),
		field("remove", new ListOf(Simple.STRING)),
		field("brain", object(field("remove", new ListOf(Simple.STRING)), field("activities", new Dict(new Ids(IdKind.ACTIVITY), ACTIVITY)))),
		field("set_priority", new Dict(null, Simple.WHOLE)),
		field("path_malus", new Dict(
			words(Arrays.stream(PathType.values()).map(t -> t.name().toLowerCase(Locale.ROOT)).toArray(String[]::new)), Simple.NUMBER)),
		field("can_open_doors", Simple.BOOLEAN),
		field("can_pass_doors", Simple.BOOLEAN),
		field("can_float", Simple.BOOLEAN));
	private static final Obj KEY = object(
		required("name", Simple.TEXT),
		field("default", Simple.STRING));

	private static final Obj DAMAGE_TYPE = object(
		required("message_id", Simple.STRING),
		required("scaling", words("never", "when_caused_by_living_non_player", "always")),
		required("exhaustion", Simple.NUMBER),
		field("effects", words("hurt", "thorns", "drowning", "burning", "poking", "freezing"), "hurt"),
		field("death_message_type", words("default", "fall_variants", "intentional_game_design"), "default"));

	private static final Obj ENTITY_TAG = tag(IdKind.ENTITIES);
	private static final Obj ITEM_TAG = tag(IdKind.ITEM);
	private static final Obj DAMAGE_TAG = tag(IdKind.DAMAGE_TYPE);
	private static final Dict LANG = new Dict(null, Simple.STRING);

	public Schema(ResourceLocation file, IdSource ids) {
		this(file, ids, Map.of());
	}

	public List<Completion> complete(Cursor cursor) {
		String typed = cursor.prefix().toLowerCase(Locale.ROOT);
		return all(cursor).stream()
			.map(c -> Map.entry(Completion.rank(typed, "", c.name(), c.label().getString()), c))
			.filter(e -> e.getKey() < 4)
			.sorted(Comparator.comparingInt(Map.Entry<Integer, Completion>::getKey))
			.map(Map.Entry::getValue)
			.toList();
	}

	private List<Completion> all(Cursor cursor) {
		if (cursor.stack().isEmpty()) return List.of();
		Shape shape = shape(cursor, cursor.path().size());
		if (!cursor.inKey()) return values(cursor, shape);
		Cursor.Tree tree = cursor.stack().getLast();
		return keys(cursor, shape, tree).stream()
			.filter(c -> !tree.has(c.name()) && !hidden(shape, c.name(), tree))
			.sorted(Comparator.comparing(c -> !c.required()))
			.toList();
	}

	@Nullable
	public Completion describe(Cursor cursor) {
		if (cursor.stack().isEmpty()) return null;
		if (cursor.inKey()) return find(keys(cursor, shape(cursor, cursor.path().size()), cursor.stack().getLast()), cursor.word());
		Completion value = find(values(cursor, shape(cursor, cursor.path().size())), cursor.word());
		if (value != null) return value;
		// can_start doesn't suggest some types, but one can still be there
		if (!cursor.path().isEmpty() && cursor.path().getLast().equals("type")) {
			NodeType type = nodeType(cursor.stack().getLast());
			if (type != null && !allows(cursor.path().getFirst().toString(), type))
				return node(Parser.id(cursor.stack().getLast().string("type")), type, CONDITION, false);
		}
		for (int i = cursor.path().size() - 1; i >= 0; i--) {
			if (cursor.path().get(i) instanceof String key) return find(keys(cursor, shape(cursor, i), cursor.stack().get(i)), key);
		}
		return null;
	}

	@Nullable
	private static Completion find(List<Completion> completions, String name) {
		return completions.stream().filter(c -> c.name().equals(name)).findFirst().orElse(null);
	}

	public List<LoadError> check(JsonElement json) {
		List<LoadError> errors = new ArrayList<>();
		check(top(), json, "", errors);
		return errors;
	}

	private void check(@Nullable Shape shape, JsonElement json, String path, List<LoadError> errors) {
		if (shape == null || json.isJsonNull()) return;
		if (ScriptFile.Kind.of(file) == ScriptFile.Kind.OVERRIDE && json.equals(Overrides.ORIGINAL)) return;
		String wanted = wanted(shape, json);
		if (wanted != null) {
			String given = json.isJsonArray() ? "a list" : json.isJsonObject() ? "an object"
				: json.getAsJsonPrimitive().isString() ? "text" : json.getAsJsonPrimitive().isNumber() ? "a number" : "true or false";
			errors.add(new LoadError(file, path, "needs " + wanted + ", but " + StringUtils.abbreviate(json.toString(), 40) + " is " + given));
			return;
		}
		if (shape instanceof Stored) return;
		if (json instanceof JsonArray list) {
			for (int i = 0; i < list.size(); i++) check(child(shape, null, i), list.get(i), path + "[" + i + "]", errors);
		} else if (json instanceof JsonObject object) {
			Cursor.Tree tree = Cursor.Tree.of(object);
			object.entrySet().forEach(entry -> {
				String inside = path.isEmpty() ? entry.getKey() : path + "." + entry.getKey();
				check(child(shape, tree, entry.getKey()), entry.getValue(), inside, errors);
			});
		}
	}

	@Nullable
	private String wanted(Shape shape, JsonElement json) {
		JsonPrimitive p = json instanceof JsonPrimitive primitive ? primitive : null;
		boolean text = p != null && p.isString();
		return switch (shape) {
			case Obj object -> json.isJsonObject() ? null : "an object";
			case Dict dict -> json.isJsonObject() ? null : "an object";
			case ListOf list -> p == null ? null : wanted(list.item(), json);
			case Words words -> text ? null : "text";
			case Types types -> text ? null : "text";
			case WordsOr or -> p == null || text ? null : "text";
			// tag entries can be objects
			case Ids ids -> p == null || text ? null : "an id";
			case Stored stored -> stored.type() == ValueType.ANY || DataKey.accepts(stored.type(), json) ? null : stored.type().words();
			case Value value -> takes(value, json) ? null : value.type().words();
			case Simple simple -> switch (simple) {
				case BOOLEAN -> p != null && p.isBoolean() ? null : "true or false";
				case NUMBER -> p != null && p.isNumber() ? null : "a number";
				case WHOLE -> p != null && Parser.whole(p) ? null : "a whole number";
				case FORMULA -> text || p != null && p.isNumber() ? null : "a number or a formula";
				case STRING -> text ? null : "text";
				case TEXT -> p == null || text ? null : "text";
				case TRIGGER -> text ? null : "a trigger";
				case ACTIONS -> p == null ? null : "an action";
				case EXPR -> null;
			};
		};
	}

	private boolean takes(Value value, JsonElement json) {
		ValueType type = value.type();
		if (json instanceof JsonArray) return type == ValueType.ANY || type.isList();
		if (json instanceof JsonObject object) {
			NodeType node = nodeType(Cursor.Tree.of(object));
			return node == null || fits(value, node);
		}
		JsonPrimitive p = json.getAsJsonPrimitive();
		if (type == ValueType.ANY || p.isString() && p.getAsString().startsWith("$") && !p.getAsString().startsWith("$$")) return true;
		if (p.isNumber()) return type == ValueType.NUMBER;
		return p.isBoolean() ? type == ValueType.BOOLEAN : type == ValueType.STRING || type == ValueType.TEXT || type == ValueType.ENTITY_ID;
	}

	private String folder() {
		return file.getPath().substring(0, Math.max(file.getPath().indexOf('/'), 0));
	}

	@Nullable
	private Shape top() {
		return switch (folder()) {
			case "events" -> EVENT;
			case "functions" -> FUNCTION;
			case "overrides" -> OVERRIDE;
			case "goals" -> GOAL;
			case "attacks" -> ATTACK;
			case "data" -> DATA;
			case "tables" -> TABLE;
			case "types" -> TYPE;
			case "queries" -> QUERY;
			case "particles" -> PARTICLE;
			case "effects" -> EFFECT;
			case "states" -> STATE;
			case "ai" -> AI;
			case "rows" -> ROW;
			case "molang" -> FORMULA;
			case "keys" -> KEY;
			case "damage_type" -> DAMAGE_TYPE;
			case "tags" -> file.getPath().startsWith(TagFiles.ITEMS) ? ITEM_TAG
				: file.getPath().startsWith(TagFiles.DAMAGE_TYPES) ? DAMAGE_TAG : ENTITY_TAG;
			case "lang" -> LANG;
			default -> null;
		};
	}

	@Nullable
	private Shape shape(Cursor cursor, int steps) {
		Shape shape = top();
		for (int i = 0; i < steps && shape != null; i++) {
			shape = child(shape, cursor.stack().get(i), cursor.path().get(i));
		}
		return shape;
	}

	@Nullable
	private Shape child(Shape shape, @Nullable Cursor.Tree tree, Object step) {
		if (!(step instanceof String key)) {
			return switch (shape) {
				case ListOf list -> list.item();
				case Value value -> new Value(value.type().element(), value.hints());
				case Stored stored -> new Stored(stored.type().element());
				default -> shape;
			};
		}
		if (shape == FUNCTION && (key.equals("result") || key.equals("value"))) {
			String returns = tree.string("returns");
			ValueType type = type(returns);
			return type == null ? ANY : new Value(type, null);
		}
		if (shape == EVENT && key.equals("key")) {
			Trigger trigger = trigger(tree);
			if (trigger != null && trigger.key() != null) return new Ids(trigger.key());
		}
		if ((shape == DATA || shape == TABLE || shape == TYPE_FIELD) && key.equals("default")) return stored(tree);
		if (shape == TABLE && key.equals("entries")) {
			String keys = tree.string("keys");
			return new Dict("entity".equals(keys) ? ENTITIES : "item".equals(keys) ? new Ids(IdKind.ITEM) : null, stored(tree));
		}
		return switch (shape) {
			case Obj object -> object.fields().containsKey(key) ? object.fields().get(key).shape() : null;
			case Dict dict -> dict.value();
			case Stored stored -> stored.type().inside(key) == null ? null : new Stored(stored.type().inside(key));
			case Value value -> nodeInput(tree, key);
			case Simple simple when simple == Simple.ACTIONS || simple == Simple.EXPR -> nodeInput(tree, key);
			default -> null;
		};
	}

	// a table file can leave its type to another pack
	private Shape stored(Cursor.Tree tree) {
		ValueType type = type(tree.string("type"));
		return new Stored(type != null && DataKey.stores(type) ? type : ValueType.ANY);
	}

	@Nullable
	public ValueType type(@Nullable String name) {
		return name == null ? null : ValueType.parse(name, file.getNamespace(), ids.types());
	}

	@Nullable
	private Shape nodeInput(Cursor.Tree tree, String key) {
		NodeType type = nodeType(tree);
		// the loader already reports a non-string type
		if (type == null) return key.equals("type") ? null : ANY;
		NodeType.Input input = type.input(key);
		if (input == null) return key.equals("meta") ? null : Simple.STRING;
		return switch (input.kind()) {
			case ACTIONS -> Simple.ACTIONS;
			case NAME -> Simple.STRING;
			case ARGS -> new Dict(null, ANY);
			case ID -> input.ids() == null ? Simple.STRING : new Ids(input.ids());
			case VALUE -> valueShape(tree, input);
		};
	}

	private static Shape valueShape(Cursor.Tree tree, NodeType.Input input) {
		String name = tree.string("property");
		ResourceLocation id = name == null ? null : Parser.id(name);
		Property property = id == null ? null : ScriptRegistries.PROPERTIES.get(id);
		if (property != null && input.name().equals("of")) return new Value(property.owner(), null);
		if (property != null && input.name().equals("value")) {
			return new Value(property.type(), property.names() == null ? null : new Words(property.names()));
		}
		return new Value(input.type(), input.ids() == null ? null : new Ids(input.ids()));
	}

	@Nullable
	private NodeType nodeType(Cursor.Tree tree) {
		String name = tree.string("type");
		ResourceLocation id = name == null ? null : Parser.id(name);
		if (id == null) return null;
		return ScriptFile.Kind.of(file) == ScriptFile.Kind.FORMULA ? Nodes.formulas().get(id) : ScriptRegistries.NODE_TYPES.get(id);
	}

	private static boolean hidden(Shape shape, String key, Cursor.Tree tree) {
		if (shape == EVENT) {
			Trigger trigger = trigger(tree);
			if (trigger == null) return false;
			return key.equals("entities") && trigger.self() == ValueType.WORLD || key.equals("key") && trigger.key() == null;
		}
		if (shape == GOAL) {
			boolean brain = "brain".equals(tree.string("selector"));
			return switch (key) {
				case "activity" -> !brain;
				case "flags", "replaceable", "pause_brain" -> brain;
				case "start", "tick" -> tree.has("phases");
				case "phases" -> tree.has("start") || tree.has("tick");
				default -> false;
			};
		}
		if (shape == FUNCTION) {
			if (key.equals("value")) return tree.has("body") || tree.has("result");
			return (key.equals("body") || key.equals("result")) && tree.has("value");
		}
		return false;
	}

	@Nullable
	private static Trigger trigger(Cursor.Tree root) {
		String name = root.string("trigger");
		ResourceLocation id = name == null ? null : Parser.id(name);
		return id == null ? null : Triggers.REGISTRY.get(id);
	}

	private static boolean needed(Shape shape, String key, Cursor.Tree tree) {
		if (shape == GOAL) return key.equals("activity") && "brain".equals(tree.string("selector"));
		if (shape == FUNCTION) return key.equals("returns") && (tree.has("result") || tree.has("value"));
		return false;
	}

	private List<Completion> keys(Cursor cursor, @Nullable Shape shape, Cursor.Tree tree) {
		return switch (shape) {
			case Obj object -> object.fields().values().stream().map(f -> {
				Component desc = object == top() ? Component.translatable("ucm.editor.field." + folder() + "." + f.name()) : null;
				boolean typed = (object == DATA || object == TABLE || object == TYPE_FIELD) && f.name().equals("default") && tree.string("type") != null;
				String type = typed ? tree.string("type") : f.shape().label();
				return key(cursor, f.name(), Component.literal(f.name()), type, f.required() || needed(object, f.name(), tree), f.fallback(), desc);
			}).toList();
			case Dict dict when dict.keys() != null -> (dict.keys() instanceof Words words ? words.words() : ids.ids(((Ids) dict.keys()).kind())).stream()
				.map(word -> key(cursor, word, Component.literal(word), dict.value().label(), false, null, null))
				.toList();
			case Value value -> nodeKeys(cursor, tree);
			case Stored stored -> stored.type().fields().entrySet().stream()
				.map(field -> key(cursor, field.getKey(), Component.literal(field.getKey()), field.getValue().type().toString(), false, null, null))
				.toList();
			case Simple simple when simple == Simple.ACTIONS || simple == Simple.EXPR -> nodeKeys(cursor, tree);
			case null, default -> List.of();
		};
	}

	private List<Completion> nodeKeys(Cursor cursor, Cursor.Tree tree) {
		NodeType type = nodeType(tree);
		List<Completion> keys = new ArrayList<>();
		keys.add(key(cursor, "type", Component.literal("type"), "string", true, null, null));
		if (type == null) return keys;
		ResourceLocation id = Parser.id(tree.string("type"));
		for (NodeType.Input input : type.inputs()) {
			String kind = input.kind() == NodeType.InputKind.VALUE ? input.type().toString() : input.kind().name().toLowerCase(Locale.ROOT);
			String fallback = input.fallback() == null ? null : input.fallback().getAsString();
			keys.add(key(cursor, input.name(), inputName(id, input.name()), kind, input.required(), fallback, null));
		}
		keys.add(key(cursor, "id", Component.literal("id"), "string", false, null, null));
		keys.add(key(cursor, "meta", Component.literal("meta"), "object", false, null, null));
		return keys;
	}

	// many inputs have a blank lang entry to hide the label on blocks
	private static Component inputName(ResourceLocation type, String input) {
		String key = "ucm.node." + type.getNamespace() + "." + type.getPath() + "." + input;
		return Language.getInstance().getOrDefault(key, input).isEmpty() ? Component.literal(input) : Component.translatableWithFallback(key, input);
	}

	private static Completion key(Cursor cursor, String name, Component label, String type, boolean required, @Nullable String fallback, @Nullable Component desc) {
		String insert = cursor.colon() ? quote(name) : quote(name) + ": ";
		return new Completion(name, insert, label, type, required, fallback, desc);
	}

	private List<Completion> values(Cursor cursor, @Nullable Shape shape) {
		if (cursor.path().isEmpty()) return List.of();
		if ("type".equals(cursor.path().getLast())) {
			Shape node = shape(cursor, cursor.path().size() - 1);
			if (node instanceof Value || node == Simple.ACTIONS || node == Simple.EXPR) return nodes(cursor, node, false);
		}
		if (shape == null) return List.of();
		return switch (shape) {
			case Words words -> words.words().stream().map(word -> word(quote(word), word, "string")).toList();
			case WordsOr or -> Stream.concat(values(cursor, new Words(or.words())).stream(), ids(or.kind()).stream()).toList();
			case Types types -> Stream.concat(types.words().stream(), ids.types().keySet().stream().map(ResourceLocation::toString).sorted()
				.flatMap(id -> Stream.of(id, "list<" + id + ">", "map<" + id + ">"))).map(word -> word(quote(word), word, "string")).toList();
			case Ids idShape when idShape.kind() == IdKind.FIELD -> fields(cursor);
			case Ids idShape when idShape.kind() == IdKind.ANIMATION_VALUE -> animationValues(cursor);
			case Ids idShape -> ids(idShape.kind());
			case Stored stored -> stored.type() == ValueType.BOOLEAN ? booleans() : List.of();
			case Value value -> {
				List<Completion> list = new ArrayList<>(variables(cursor, value.type()));
				if (value.type() == ValueType.BOOLEAN || value.type() == ValueType.ANY) list.addAll(booleans());
				if (value.hints() != null) list.addAll(values(cursor, value.hints()));
				list.addAll(nodes(cursor, value, true));
				yield list;
			}
			case Simple simple -> switch (simple) {
				case BOOLEAN -> booleans();
				case TRIGGER -> Triggers.REGISTRY.keySet().stream().map(Schema::triggerValue).sorted(Comparator.comparing(Completion::name)).toList();
				case ACTIONS -> nodes(cursor, simple, true);
				case EXPR -> Stream.concat(variables(cursor, ValueType.ANY).stream(), nodes(cursor, simple, true).stream()).toList();
				case NUMBER, WHOLE, FORMULA, STRING, TEXT -> List.of();
			};
			default -> List.of();
		};
	}

	public List<String> fields(String text, String path) {
		return fields(Cursor.of(text, path)).stream().map(Completion::name).toList();
	}

	private List<Completion> fields(Cursor cursor) {
		Cursor.Tree block = cursor.stack().getLast();
		Map<String, String> vars = scope(cursor.stack().getFirst());
		vars.putAll(own(cursor));
		ValueType of = block.string("key") == null ? output(block.get("of"), vars) : keyType(block.string("key"));
		if (of == null || !of.isObject()) return ids(IdKind.FIELD);
		return of.fields().entrySet().stream().map(field -> word(quote(field.getKey()), field.getKey(), field.getValue().type().toString())).toList();
	}

	public List<String> animationValues(String text, String path) {
		return animationValues(Cursor.of(text, path)).stream().map(Completion::name).toList();
	}

	// every value there is while the animation is picked by a block
	private List<Completion> animationValues(Cursor cursor) {
		String name = cursor.stack().getLast().string("animation");
		ResourceLocation animation = name == null || name.startsWith("$") ? null : Parser.id(name);
		if (animation == null) return ids(IdKind.ANIMATION_VALUE);
		return ids.animationValues(animation).stream().map(value -> word(quote(value), value, "number")).toList();
	}

	@Nullable
	private ValueType keyType(String name) {
		ResourceLocation key = Parser.id(name, file.getNamespace());
		return key == null ? null : ids.keyType(key);
	}

	@Nullable
	private ValueType returnType(String name) {
		ResourceLocation function = Parser.id(name, file.getNamespace());
		return function == null ? null : ids.returns(function);
	}

	private static List<Completion> booleans() {
		return List.of(word("true", "true", "boolean"), word("false", "false", "boolean"));
	}

	private static Completion word(String insert, String name, String type) {
		return new Completion(name, insert, Component.literal(name), type, false, null, null);
	}

	private List<Completion> ids(IdKind kind) {
		return ids.ids(kind).stream().map(name -> {
			if (kind != IdKind.PROPERTY) return new Completion(name, quote(name), ids.label(kind, name), "id", false, null, null);
			ResourceLocation id = Parser.id(name);
			String key = "ucm.property." + id.getNamespace() + "." + id.getPath();
			return new Completion(name, quote(name), Component.translatableWithFallback(key, name), ScriptRegistries.PROPERTIES.get(id).type().toString(), false, null,
				desc(key, id));
		}).toList();
	}

	@Nullable
	private static Component desc(String key, ResourceLocation id) {
		Component from = Completion.from(id);
		if (!Language.getInstance().has(key + ".desc")) return from;
		MutableComponent desc = Component.translatable(key + ".desc");
		return from == null ? desc : desc.append("\n").append(from);
	}

	private static Completion triggerValue(ResourceLocation id) {
		String name = Parser.shortId(id);
		String key = "ucm.trigger." + id.getNamespace() + "." + id.getPath();
		return new Completion(name, quote(name), Component.translatableWithFallback(key, name), "trigger", false, null, desc(key, id));
	}

	private List<Completion> nodes(Cursor cursor, Shape shape, boolean wholeObject) {
		List<Completion> nodes = new ArrayList<>();
		Block.types(ScriptFile.Kind.of(file)).forEach((id, type) -> {
			if (fits(shape, type) && allows(cursor.path().getFirst().toString(), type)) nodes.add(node(id, type, shape, wholeObject));
		});
		return nodes;
	}

	private static Completion node(ResourceLocation id, NodeType type, Shape shape, boolean wholeObject) {
		String name = Parser.shortId(id);
		String key = "ucm.node." + id.getNamespace() + "." + id.getPath();
		String insert = wholeObject ? "{\"type\": " + quote(name) + "}" : quote(name);
		return new Completion(name, insert, Component.translatableWithFallback(key, name), type.isAction() || shape == Simple.ACTIONS ? "action" : type.declaredOutput().toString(),
			false, null, desc(key, id));
	}

	// can_start also runs on the client, which has no stored data or functions
	public boolean allows(String path, NodeType type) {
		return !inCanStart(path) || type.side() == Side.COMMON && type != ScriptRegistries.NODE_TYPES.get(Constants.id("call"));
	}

	@Nullable
	public Block refused(String path, Slot slot) {
		if (slot instanceof Block block && !allows(path, block.nodeType())) return block;
		Collection<Slot> inside = switch (slot) {
			case Block block -> block.inputs().values();
			case Slot.ListOf list -> list.items();
			case Slot.MapOf map -> map.entries().values();
			default -> List.of();
		};
		return inside.stream().map(inner -> refused(path, inner)).filter(Objects::nonNull).findFirst().orElse(null);
	}

	private boolean inCanStart(String path) {
		return ScriptFile.Kind.of(file) == ScriptFile.Kind.ATTACK && path.split("[.\\[]", 2)[0].equals("can_start");
	}

	private static boolean fits(Shape shape, NodeType type) {
		if (shape == Simple.EXPR) return true;
		if (shape == Simple.ACTIONS) return type.acts();
		if (type.isAction()) return false;
		return mightFit(((Value) shape).type(), type.declaredOutput());
	}

	// "any" outputs depend on their inputs, so they might fit
	private static boolean mightFit(ValueType expected, ValueType output) {
		if (output == ValueType.ANY || expected.accepts(output) || expected == ValueType.ENTITY_ID && output == ValueType.STRING || expected.isObject() && output == ValueType.OBJECT) return true;
		return (expected.isList() && output.isList() || expected.isMap() && output.isMap()) && output.element() == ValueType.ANY;
	}

	private List<Completion> variables(Cursor cursor, ValueType expected) {
		Cursor.Tree root = cursor.stack().getFirst();
		Map<String, String> own = own(cursor);
		Map<String, String> vars = scope(root);
		if (ScriptFile.Kind.of(file) == ScriptFile.Kind.STATE && !"on_end".equals(cursor.path().getFirst())) vars.remove("expired");
		vars.putAll(own);
		return vars.entrySet().stream()
			.filter(e -> {
				ValueType type = type(e.getValue());
				return type == null || mightFit(expected, type);
			})
			.map(e -> variable(e.getKey(), Objects.toString(type(e.getValue()), e.getValue()), !own.containsKey(e.getKey())))
			.toList();
	}

	public List<Completion> variables(String text, String path) {
		return variables(Cursor.of(text, path), ValueType.ANY);
	}

	public List<Completion> names(String text, String path) {
		return own(Cursor.of(text, path)).entrySet().stream().map(e -> word(e.getKey(), e.getKey(), e.getValue())).toList();
	}

	private Map<String, String> own(Cursor cursor) {
		Map<String, String> own = declared(cursor.stack().getFirst());
		locals(cursor, own);
		return own;
	}

	public List<Completion> variables(String text) {
		Cursor.Tree root = Cursor.tree(text);
		if (root == null) return List.of();
		Map<String, String> own = declared(root);
		Map<String, String> vars = scope(root);
		vars.putAll(own);
		return vars.entrySet().stream().map(e -> variable(e.getKey(), Objects.toString(type(e.getValue()), e.getValue()), !own.containsKey(e.getKey()))).toList();
	}

	private Map<String, String> scope(Cursor.Tree root) {
		Map<String, String> vars = new LinkedHashMap<>();
		switch (ScriptFile.Kind.of(file)) {
			case EVENT -> {
				Trigger trigger = trigger(root);
				vars.put("this", trigger == null ? "entity" : trigger.self().toString());
				vars.put("level", "level");
				if (trigger == null) break;
				if (trigger.key() != null) vars.put("key", "string");
				if (trigger.flag() != null) vars.put(trigger.flag(), "boolean");
				trigger.vars().forEach(var -> vars.put(var.name(), var.type().toString()));
			}
			case GOAL -> {
				vars.put("this", "mob");
				vars.put("level", "level");
				vars.put("target", "living");
				vars.put("time", "number");
				vars.put("phase", "string");
				vars.put("interrupted", "boolean");
			}
			case ATTACK -> {
				vars.put("this", "player");
				vars.put("level", "level");
				vars.put("held", "number");
			}
			case OVERRIDE -> {
				vars.put("original", "any");
				vars.put("this", "any");
				vars.put("level", "level");
			}
			case QUERY -> {
				vars.put("this", "living");
				vars.put("level", "level");
			}
			case STATE -> {
				vars.put("this", "living");
				vars.put("level", "level");
				vars.put("expired", "boolean");
			}
			case ROW -> given.forEach((name, type) -> vars.put(name, type.toString()));
			case FUNCTION, DATA, AI, KEY, DAMAGE_TYPE, PARTICLE, EFFECT, FORMULA, OTHER -> {
			}
		}
		return vars;
	}

	private Completion variable(String name, String type, boolean builtIn) {
		String desc = "ucm.trigger.var." + name;
		boolean known = builtIn && Language.getInstance().has(desc);
		return new Completion("$" + name, quote("$" + name), Component.literal("$" + name), type, false, null, known ? Component.translatable(desc) : null);
	}

	private Map<String, String> declared(Cursor.Tree root) {
		Map<String, String> vars = new LinkedHashMap<>();
		String key = switch (ScriptFile.Kind.of(file)) {
			case GOAL -> "state";
			case FUNCTION -> "params";
			default -> null;
		};
		if (key == null || !(root.get(key) instanceof Cursor.Tree types)) return vars;
		for (Object name : types.keys()) {
			if (name instanceof String var && types.string(var) != null) vars.put(var, types.string(var));
		}
		return vars;
	}

	private void locals(Cursor cursor, Map<String, String> vars) {
		for (int i = 0; i < cursor.path().size(); i++) {
			Cursor.Tree tree = cursor.stack().get(i);
			if (cursor.path().get(i) instanceof Integer index) {
				lets(tree, index, vars);
				continue;
			}
			NodeType type = nodeType(tree);
			if (type == null || !type.sees((String) cursor.path().get(i))) continue;
			// do_then's value also sees what its actions made
			if ("then".equals(cursor.path().get(i)) && tree.get("do") instanceof Cursor.Tree steps) lets(steps, steps.keys().size(), vars);
			type.locals().forEach((name, local) -> vars.put(name, local.toString()));
			for (NodeType.Input input : type.inputs()) {
				if (input.kind() != NodeType.InputKind.NAME) continue;
				String name = tree.string(input.name());
				if (name == null && input.fallback() != null) name = input.fallback().getAsString();
				if (name == null) continue;
				ValueType var = switch (input.name()) {
					case "index" -> ValueType.NUMBER;
					case "target" -> ValueType.LIVING;
					case "element" -> output(tree.get("list"), vars).element();
					default -> ValueType.ANY;
				};
				vars.put(name, var.toString());
			}
		}
	}

	private void lets(Cursor.Tree list, int end, Map<String, String> vars) {
		for (int i = 0; i < end; i++) {
			if (list.get(i) instanceof Cursor.Tree node && "let".equals(node.string("type")) && node.string("name") != null) {
				vars.put(node.string("name"), output(node.get("value"), vars).toString());
			}
		}
	}

	private ValueType output(@Nullable Object value, Map<String, String> vars) {
		if (value instanceof Cursor.Tree node && nodeType(node) != null && !nodeType(node).isAction()) {
			NodeType type = nodeType(node);
			ValueType known = switch (Parser.shortId(Parser.id(node.string("type")))) {
				case "map_get" -> output(node.get("map"), vars).element();
				case "list_get" -> output(node.get("list"), vars).element();
				case "new_object" -> type(node.string("data_type"));
				case "with_field" -> output(node.get("of"), vars);
				case "get_field" -> node.string("field") == null ? null : output(node.get("of"), vars).inside(node.string("field"));
				case "data" -> node.string("key") == null ? null : keyType(node.string("key"));
				case "call" -> node.string("function") == null ? null : returnType(node.string("function"));
				case "value" -> output(node.get("value"), vars);
				case "do_then" -> {
					Map<String, String> inner = new LinkedHashMap<>(vars);
					if (node.get("do") instanceof Cursor.Tree steps) lets(steps, steps.keys().size(), inner);
					yield output(node.get("then"), inner);
				}
				case "list_add", "list_set" -> {
					ValueType held = output(node.get("list"), vars).element(), added = output(node.get("value"), vars);
					// an empty list holds what gets added
					yield ValueType.list(held == ValueType.ANY ? added : ValueType.common(held, added));
				}
				case "list_remove", "list_remove_at", "list_filter", "list_sort" -> output(node.get("list"), vars);
				case "list_join" -> output(node.get("a"), vars);
				case "map_set", "map_remove" -> output(node.get("map"), vars);
				case "map_values" -> ValueType.list(output(node.get("map"), vars).element());
				case "select" -> ValueType.common(output(node.get("then"), vars), output(node.get("else"), vars));
				default -> null;
			};
			return known == null || known == ValueType.ANY ? type.declaredOutput() : known;
		}
		// a written out list is what its first entry is
		if (value instanceof Cursor.Tree list && list.string("type") == null && list.get(0) != null) return ValueType.list(output(list.get(0), vars));
		if (value instanceof String var && var.startsWith("$") && vars.containsKey(var.substring(1))) {
			ValueType type = type(vars.get(var.substring(1)));
			if (type != null) return type;
		}
		return ValueType.ANY;
	}

	private static String quote(String s) {
		return "\"" + s + "\"";
	}

	private static Words words(String... words) {
		return new Words(List.of(words));
	}

	private static Obj object(Field... fields) {
		Map<String, Field> map = new LinkedHashMap<>();
		for (Field field : fields) map.put(field.name(), field);
		return new Obj(map);
	}

	private static Obj tag(IdKind kind) {
		return object(
			required("values", new ListOf(new Ids(kind))),
			field("replace", Simple.BOOLEAN, "false"));
	}

	private static Field field(String name, Shape shape) {
		return new Field(name, shape, false, null);
	}

	private static Field field(String name, Shape shape, String fallback) {
		return new Field(name, shape, false, fallback);
	}

	private static Field required(String name, Shape shape) {
		return new Field(name, shape, true, null);
	}

	private record Field(String name, Shape shape, boolean required, @Nullable String fallback) {
	}

	private sealed interface Shape {
		default String label() {
			return switch (this) {
				case Obj o -> "object";
				case Dict d -> "object";
				case ListOf list -> "list";
				case Words w -> "string";
				case Types t -> "string";
				case WordsOr or -> "string";
				case Ids i -> "id";
				case Value value -> value.type().toString();
				case Stored stored -> stored.type().toString();
				case Simple simple -> simple == Simple.WHOLE ? "whole number" : simple.name().toLowerCase(Locale.ROOT);
			};
		}
	}

	private enum Simple implements Shape {
		BOOLEAN,
		NUMBER,
		WHOLE,
		FORMULA,
		STRING,
		TEXT,
		TRIGGER,
		ACTIONS,
		EXPR
	}

	private record Obj(Map<String, Field> fields) implements Shape {
	}

	private record Dict(@Nullable Shape keys, Shape value) implements Shape {
	}

	private record ListOf(Shape item) implements Shape {
	}

	private record Words(List<String> words) implements Shape {
	}

	// data types are offered next to these
	private record Types(List<String> words) implements Shape {
	}

	private record Ids(IdKind kind) implements Shape {
	}

	private record WordsOr(List<String> words, IdKind kind) implements Shape {
	}

	private record Value(ValueType type, @Nullable Shape hints) implements Shape {
	}

	private record Stored(ValueType type) implements Shape {
	}
}
