package com.alexander.ucm.editor.anim;

import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public final class Attack extends Draft {
	public static final JsonPrimitive BODY = new JsonPrimitive("model"), HANDS = new JsonPrimitive("vanilla");

	private Move move;

	public Attack(ResourceLocation file, JsonObject json) {
		super(file, json);
		compile();
	}

	public Move move() {
		return move;
	}

	public static Attack empty(ResourceLocation file, ResourceLocation animation) {
		JsonObject windup = new JsonObject();
		windup.addProperty("name", "windup");
		windup.addProperty("duration", 6);
		windup.addProperty("animation", animation.toString());
		JsonObject strike = new JsonObject();
		strike.addProperty("name", "strike");
		strike.addProperty("duration", 6);
		strike.add("hit", arc());
		JsonArray phases = new JsonArray();
		phases.add(windup);
		phases.add(strike);
		JsonObject json = new JsonObject();
		json.add("phases", phases);
		Attack made = new Attack(file, json);
		made.saved(JsonNull.INSTANCE);
		return made;
	}

	public Attack copy(String name, Predicate<ResourceLocation> copies) {
		String old = file().getPath().substring(Moves.MOVES.length());
		ResourceLocation id = move.id().withPath(name);
		JsonObject copied = json.deepCopy();
		copied.remove("name");
		JsonArray phases = copied.getAsJsonArray("phases");
		for (int i = 0; i < phases.size(); i++) {
			JsonObject phase = object(phases, i);
			Move.Phase from = move.phases().get(i);
			for (int b = 0; b < from.branches().size(); b++) {
				if (move.id().equals(from.branches().get(b).move())) phase.getAsJsonArray("branches").get(b).getAsJsonObject().addProperty("move", id.toString());
			}
			ResourceLocation animation = renamed(from.animation(), old, name, copies), view = renamed(from.firstPerson(), old, name, copies);
			if (!Objects.equals(animation, from.animation())) phase.addProperty("animation", animation.toString());
			if (Objects.equals(view, from.firstPerson())) continue;
			if (phase.get("first_person") instanceof JsonObject body) body.addProperty("model", view.toString());
			else phase.addProperty("first_person", view.toString());
		}
		Attack made = new Attack(id.withPrefix(Moves.MOVES), copied);
		made.saved(JsonNull.INSTANCE);
		return made;
	}

	@Nullable
	private ResourceLocation renamed(@Nullable ResourceLocation animation, String from, String to, Predicate<ResourceLocation> copies) {
		if (animation == null || !animation.getNamespace().equals(file().getNamespace()) || !copies.test(animation)) return animation;
		String path = animation.getPath();
		boolean own = path.equals(from) || path.startsWith(from + "_") || path.startsWith(from + ".");
		return animation.withPath(own ? to + path.substring(from.length()) : to + "_" + path);
	}

	public String name() {
		if (json.get("name") instanceof JsonPrimitive p) return p.getAsString();
		return move.name() == null ? "" : move.name().getString();
	}

	@Nullable
	public String name(String name) {
		return attemptAll(json -> {
			if (name.isBlank()) json.remove("name");
			else json.addProperty("name", name);
		});
	}

	public List<Integer> hits() {
		return IntStream.range(0, move.phases().size()).filter(i -> !move.phases().get(i).hits().isEmpty()).boxed().toList();
	}

	public Move.Hit hit(int phase, int box) {
		return move.phases().get(phase).hits().get(box);
	}

	public void set(int phase, int box, String field, float value) {
		edit(() -> {
			if (field.equals("freeze") && value == 2 || field.equals("shake") && value == 1) json(phase, box).remove(field);
			else json(phase, box).add(field, Clip.number(value, 3));
		});
	}

	public void set(int phase, int box, float at, String field, float value) {
		edit(() -> area(phase, box, at).add(field, Clip.number(value, 3)));
	}

	public void set(int phase, int box, float at, String field, Vec3 value) {
		edit(() -> area(phase, box, at).add(field, vector(value)));
	}

	@Nullable
	private String attempt(Consumer<JsonArray> change) {
		return attemptAll(json -> change.accept(json.getAsJsonArray("phases")));
	}

	@Nullable
	private String attemptAll(Consumer<JsonObject> change) {
		JsonObject changed = json.deepCopy();
		change.accept(changed);
		List<LoadError> errors = new ArrayList<>();
		Move parsed = MoveParser.parse(file(), changed, errors);
		if (parsed == null) return errors.getFirst().message();
		if (plays(move) && !plays(parsed)) return "the attack needs at least one animation";
		edit(() -> json = changed);
		return null;
	}

	private static boolean plays(Move move) {
		return move.phases().stream().anyMatch(phase -> phase.played() != null);
	}

	@Nullable
	public String rename(int phase, String name) {
		return attempt(phases -> object(phases, phase).addProperty("name", name));
	}

	@Nullable
	public String duration(int phase, float value) {
		return attempt(phases -> object(phases, phase).add("duration", Clip.number(move.length() == 0 ? Math.max(1, Math.round(value)) : value, 3)));
	}

	@Nullable
	public String animation(int phase, @Nullable ResourceLocation animation) {
		return attempt(phases -> {
			JsonObject json = object(phases, phase);
			String mode = json.get("first_person") instanceof JsonPrimitive view ? view.getAsString() : "";
			if (!mode.equals("vanilla") && (animation == null || !mode.equals("model"))) json.remove("first_person");
			if (animation == null) json.remove("animation");
			else json.addProperty("animation", animation.toString());
		});
	}

	public boolean plays(ResourceLocation animation) {
		return move.phases().stream().anyMatch(phase -> animation.equals(phase.animation()) || animation.equals(phase.firstPerson()));
	}

	public boolean lastAdded(ResourceLocation animation) {
		return plays(animation) && before() != null && !before().toString().contains("\"" + animation + "\"");
	}

	@Nullable
	public ResourceLocation nextAdded(int phase) {
		if (after() == null) return null;
		JsonArray phases = after().getAsJsonArray("phases");
		if (phases.size() != move.phases().size() || !(object(phases, phase).get("first_person") instanceof JsonObject view) || view.equals(firstPerson(phase))) return null;
		return ResourceLocation.parse(view.get("model").getAsString());
	}

	public JsonElement firstPerson(int phase) {
		JsonObject json = object(this.json.getAsJsonArray("phases"), phase);
		return json.has("first_person") ? json.get("first_person") : BODY;
	}

	@Nullable
	public String firstPerson(int phase, JsonElement view) {
		return attempt(phases -> {
			if (view.equals(BODY)) object(phases, phase).remove("first_person");
			else object(phases, phase).add("first_person", view);
		});
	}

	public static JsonObject ownBody(ResourceLocation animation) {
		JsonObject view = new JsonObject();
		view.addProperty("model", animation.toString());
		return view;
	}

	@Nullable
	public String push(int phase, Vec3 impulse) {
		return movement(phase, "impulse", impulse.equals(Vec3.ZERO) ? null : vector(impulse));
	}

	public List<Move.Spot> spots(int phase) {
		Move.Movement movement = move.phases().get(phase).movement();
		return movement == null ? List.of() : movement.keys();
	}

	@Nullable
	public String path(int phase, List<Move.Spot> spots) {
		return attempt(phases -> {
			JsonObject json = object(phases, phase);
			if (!json.has("movement")) json.add("movement", new JsonObject());
			JsonObject movement = json.getAsJsonObject("movement"), keys = new JsonObject();
			movement.remove("impulse");
			for (Move.Spot spot : spots) {
				JsonObject eased = new JsonObject();
				eased.add("to", vector(spot.to()));
				eased.addProperty("easing", Clip.name(spot.easing()));
				keys.add(Clip.number(spot.at(), 6).getAsString(), spot.easing() == Easing.LINEAR ? vector(spot.to()) : eased);
			}
			if (keys.isEmpty()) movement.remove("keyframes");
			else movement.add("keyframes", keys);
			if (movement.isEmpty()) json.remove("movement");
		});
	}

	@Nullable
	public String steer(int phase, float input) {
		return movement(phase, "input", input == 1 ? null : Clip.number(input, 3));
	}

	@Nullable
	public String flag(int phase, String field, boolean on) {
		if (field.equals("turn")) return movement(phase, field, on ? null : new JsonPrimitive(false));
		if (field.equals("reset")) return movement(phase, field, on ? new JsonPrimitive(true) : null);
		boolean usual = field.equals("combo") && !hits().isEmpty() && phase > hits().getLast();
		return attempt(phases -> {
			if (on == usual) object(phases, phase).remove(field);
			else object(phases, phase).addProperty(field, on);
		});
	}

	@Nullable
	public String earlyClicks(boolean on) {
		return attemptAll(json -> {
			if (on) json.addProperty("early_clicks", true);
			else json.remove("early_clicks");
		});
	}

	@Nullable
	public String cooldown(int ticks) {
		return attemptAll(json -> {
			if (ticks == 0) json.remove("cooldown");
			else json.addProperty("cooldown", ticks);
		});
	}

	@Nullable
	public String length(int length, double attackSpeed) {
		int[] ticks = move.durations(attackSpeed);
		return attemptAll(json -> {
			if (length == Move.ATTACK_SPEED) json.addProperty("length", "attack_speed");
			else if (length != 0) json.addProperty("length", length);
			else {
				json.remove("length");
				for (int i = 0; i < ticks.length; i++) object(json.getAsJsonArray("phases"), i).addProperty("duration", ticks[i]);
			}
		});
	}

	@Nullable
	public ResourceLocation phaseSound(int phase) {
		return id(object(json.getAsJsonArray("phases"), phase).get("sound"));
	}

	@Nullable
	public String phaseSound(int phase, @Nullable ResourceLocation sound) {
		return attempt(phases -> effect(object(phases, phase), "sound", sound));
	}

	@Nullable
	public ResourceLocation hitEffect(int phase, int box, String field) {
		return id(json(phase, box).get(field));
	}

	@Nullable
	public String hitEffect(int phase, int box, String field, @Nullable ResourceLocation effect) {
		return attempt(phases -> effect(hit(object(phases, phase), box), field, effect));
	}

	@Nullable
	public ResourceLocation interruptEffect(int phase, int box, String field) {
		return id(json(phase, box).getAsJsonObject("interrupt").get(field));
	}

	@Nullable
	public String interruptEffect(int phase, int box, String field, @Nullable ResourceLocation effect) {
		return attempt(phases -> effect(hit(object(phases, phase), box).getAsJsonObject("interrupt"), field, effect));
	}

	private static void effect(JsonObject owner, String field, @Nullable ResourceLocation effect) {
		if (effect == null) owner.remove(field);
		else if (owner.get(field) instanceof JsonObject sound) sound.addProperty("id", effect.toString());
		else owner.addProperty(field, effect.toString());
	}

	@Nullable
	private static ResourceLocation id(@Nullable JsonElement effect) {
		if (effect == null) return null;
		return ResourceLocation.parse((effect instanceof JsonObject sound ? sound.get("id") : effect).getAsString());
	}

	@Nullable
	public String hand(int phase, int box, InteractionHand hand) {
		return attempt(phases -> {
			JsonObject hit = hit(object(phases, phase), box);
			if (hand == InteractionHand.OFF_HAND) hit.addProperty("hand", "off");
			else hit.remove("hand");
		});
	}

	@Nullable
	public String hitFlag(int phase, int box, String field, @Nullable Boolean value) {
		return attempt(phases -> {
			JsonObject hit = hit(object(phases, phase), box);
			if (value != null) hit.addProperty(field, value);
			else hit.remove(field);
		});
	}

	@Nullable
	private String movement(int phase, String field, @Nullable JsonElement value) {
		return attempt(phases -> {
			JsonObject json = object(phases, phase);
			if (!json.has("movement")) json.add("movement", new JsonObject());
			JsonObject movement = json.getAsJsonObject("movement");
			if (value == null) movement.remove(field);
			else movement.add(field, value);
			if (movement.isEmpty()) json.remove("movement");
		});
	}

	@Nullable
	public String addPhase(int after) {
		Set<String> names = move.phases().stream().map(Move.Phase::name).collect(Collectors.toSet());
		int number = names.size() + 1;
		while (names.contains("phase_" + number)) number++;
		JsonObject added = new JsonObject();
		added.addProperty("name", "phase_" + number);
		added.add("duration", Clip.number(move.length() == 0 ? 5 : move.phases().get(after).duration(), 3));
		return attempt(phases -> {
			List<JsonElement> list = phases.asList();
			list.add(after + 1, added);
		});
	}

	@Nullable
	public String deletePhase(int phase) {
		return attempt(phases -> phases.remove(phase));
	}

	@Nullable
	public String addHit(int phase) {
		return attempt(phases -> object(phases, phase).add("hit", arc()));
	}

	private static JsonObject arc() {
		JsonObject hit = new JsonObject();
		hit.addProperty("shape", "arc");
		hit.addProperty("range", 3);
		hit.addProperty("angle", 90);
		return hit;
	}

	@Nullable
	public String removeHit(int phase) {
		return attempt(phases -> {
			JsonObject json = object(phases, phase);
			json.remove("hit");
			json.remove("hit_again");
		});
	}

	@Nullable
	public String addHitbox(int phase) {
		return hitboxes(phase, boxes -> boxes.add(arc()));
	}

	@Nullable
	public String removeHitbox(int phase, int box) {
		return hitboxes(phase, boxes -> boxes.remove(box));
	}

	@Nullable
	public String moveHitbox(int phase, int from, int to) {
		return hitboxes(phase, boxes -> boxes.add(to, boxes.remove(from)));
	}

	@Nullable
	private String hitboxes(int phase, Consumer<List<JsonElement>> change) {
		return attempt(phases -> {
			JsonObject json = object(phases, phase);
			List<JsonElement> boxes = new ArrayList<>(json.get("hit") instanceof JsonArray list ? list.asList() : List.of(json.get("hit")));
			change.accept(boxes);
			JsonArray list = new JsonArray();
			boxes.forEach(list::add);
			json.add("hit", boxes.size() == 1 ? boxes.getFirst() : list);
		});
	}

	@Nullable
	public String span(int phase, int box, String field, float value) {
		return attempt(phases -> {
			JsonObject hit = hit(object(phases, phase), box);
			if (value == (field.equals("after") || field.equals("from") ? 0 : 1)) hit.remove(field);
			else hit.add(field, Clip.number(value, 3));
		});
	}

	@Nullable
	public String addBranch(int phase, int after) {
		JsonObject added = new JsonObject();
		added.addProperty("on", "click");
		added.addProperty("stop", true);
		return attempt(phases -> {
			JsonObject json = object(phases, phase);
			if (!json.has("branches")) json.add("branches", new JsonArray());
			json.getAsJsonArray("branches").asList().add(after + 1, added);
		});
	}

	@Nullable
	public String deleteBranch(int phase, int index) {
		return attempt(phases -> {
			JsonObject json = object(phases, phase);
			json.getAsJsonArray("branches").remove(index);
			if (json.getAsJsonArray("branches").isEmpty()) json.remove("branches");
		});
	}

	@Nullable
	public String moveBranch(int phase, int from, int to) {
		return attempt(phases -> {
			List<JsonElement> list = object(phases, phase).getAsJsonArray("branches").asList();
			list.add(to, list.remove(from));
		});
	}

	@Nullable
	public String branchOn(int phase, int index, Move.Trigger on) {
		return branch(phase, index, branch -> branch.addProperty("on", on.name().toLowerCase(Locale.ROOT)));
	}

	@Nullable
	public String branchTarget(int phase, int index, @Nullable ResourceLocation target) {
		return branch(phase, index, branch -> {
			if (target == null) {
				branch.remove("move");
				branch.addProperty("stop", true);
			} else {
				branch.remove("stop");
				branch.addProperty("move", target.toString());
			}
		});
	}

	@Nullable
	public String branchAfter(int phase, int index, float after) {
		return branch(phase, index, branch -> {
			if (after == 0) branch.remove("after");
			else branch.add("after", Clip.number(after, 3));
		});
	}

	@Nullable
	public String branchBefore(int phase, int index, float before) {
		return branch(phase, index, branch -> {
			if (before == 1) branch.remove("before");
			else branch.add("before", Clip.number(before, 3));
		});
	}

	@Nullable
	public String branchState(int phase, int index, String field, @Nullable Boolean state) {
		return condition(phase, index, field, state == null ? null : new JsonPrimitive(state));
	}

	@Nullable
	public String branchHeld(int phase, int index, int ticks) {
		return condition(phase, index, "held", ticks == 0 ? null : new JsonPrimitive(ticks));
	}

	@Nullable
	public String branchRecentHits(int phase, int index, int hits) {
		return branch(phase, index, branch -> {
			if (hits == 0) {
				change(branch, "recent_hits", null);
				change(branch, "within", null);
			} else {
				change(branch, "recent_hits", new JsonPrimitive(hits));
			}
		});
	}

	@Nullable
	public String branchWithin(int phase, int index, int ticks) {
		return condition(phase, index, "within", ticks == 100 ? null : new JsonPrimitive(ticks));
	}

	@Nullable
	private String condition(int phase, int index, String field, @Nullable JsonElement value) {
		return branch(phase, index, branch -> change(branch, field, value));
	}

	private static void change(JsonObject branch, String field, @Nullable JsonElement value) {
		if (!branch.has("if")) branch.add("if", new JsonObject());
		JsonObject conditions = branch.getAsJsonObject("if");
		if (value == null) conditions.remove(field);
		else conditions.add(field, value);
		if (conditions.isEmpty()) branch.remove("if");
	}

	@Nullable
	private String branch(int phase, int index, Consumer<JsonObject> change) {
		return attempt(phases -> change.accept(object(phases, phase).getAsJsonArray("branches").get(index).getAsJsonObject()));
	}

	@Nullable
	public String interrupt(int phase, int box, boolean on) {
		return attempt(phases -> {
			JsonObject hit = hit(object(phases, phase), box);
			if (on) hit.add("interrupt", new JsonObject());
			else hit.remove("interrupt");
		});
	}

	@Nullable
	public String interrupt(int phase, int box, String field, float value) {
		return attempt(phases -> {
			JsonObject interrupt = hit(object(phases, phase), box).getAsJsonObject("interrupt");
			float unset = switch (field) {
				case "damage" -> 1;
				case "freeze" -> 4;
				case "shake" -> 2;
				default -> 0;
			};
			if (value == unset) interrupt.remove(field);
			else interrupt.add(field, Clip.number(value, 3));
		});
	}

	private static JsonObject object(JsonArray phases, int phase) {
		return phases.get(phase).getAsJsonObject();
	}

	public void resize(Move from, int phase, int wanted, double attackSpeed) {
		int[] ticks = from.durations(attackSpeed);
		boolean last = phase == ticks.length - 1;
		if (last && from.length() != 0) return;
		int length = Mth.clamp(wanted, 1, last ? Moves.MAX_TICKS : ticks[phase] + ticks[phase + 1] - 1), by = length - ticks[phase];
		ticks[phase] = length;
		if (!last) ticks[phase + 1] -= by;
		float[] durations = new float[ticks.length];
		for (int i = 0; i < ticks.length; i++) durations[i] = by == 0 || from.length() != 0 ? from.phases().get(i).duration() : ticks[i];
		if (by != 0 && from.length() != 0) {
			double total = from.scaledLength(attackSpeed);
			moveBorder(durations, phase, Arrays.stream(ticks, 0, phase + 1).sum() / total);
			if (!fits(durations, ticks, total)) {
				for (int i = 0; i < ticks.length; i++) durations[i] = ticks[i];
				if (!fits(durations, ticks, total)) return;
			}
		}
		edit(() -> {
			for (int i = 0; i < durations.length; i++) json.getAsJsonArray("phases").get(i).getAsJsonObject().add("duration", Clip.number(durations[i], 6));
		});
	}

	private static void moveBorder(float[] weights, int phase, double part) {
		double all = 0, before = 0;
		for (int i = 0; i < weights.length; i++) {
			all += weights[i];
			if (i < phase) before += weights[i];
		}
		float both = weights[phase] + weights[phase + 1];
		weights[phase] = Math.round((part * all - before) * 1000) / 1000F;
		weights[phase + 1] = both - weights[phase];
	}

	private static boolean fits(float[] weights, int[] ticks, double total) {
		for (float weight : weights) {
			if (weight < 0.001F) return false;
		}
		return Arrays.equals(Move.scaled(weights, total), ticks);
	}

	public List<Float> times(int phase, int box) {
		return hit(phase, box).keys().stream().map(Move.Key::at).toList();
	}

	public float keyAt(int phase, int box, float at) {
		return times(phase, box).stream().filter(key -> Math.abs(key - at) < 0.0005F).findFirst().orElse(Float.NaN);
	}

	public void addKey(int phase, int box, float at) {
		if (!Float.isNaN(keyAt(phase, box, at))) return;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(phase, box);
			keys.put(at, full(hit(phase, box).at(at)));
			write(phase, box, keys);
		});
	}

	public void deleteKey(int phase, int box, float at) {
		float key = keyAt(phase, box, at);
		if (Float.isNaN(key)) return;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(phase, box);
			JsonElement removed = keys.remove(key);
			write(phase, box, keys);
			if (keys.isEmpty()) removed.getAsJsonObject().entrySet().forEach(field -> json(phase, box).add(field.getKey(), field.getValue()));
		});
	}

	public boolean moveKey(int phase, int box, float from, float to) {
		float key = keyAt(phase, box, from), other = keyAt(phase, box, to);
		if (Float.isNaN(key) || !Float.isNaN(other) && other != key) return false;
		edit(() -> {
			TreeMap<Float, JsonElement> keys = keys(phase, box);
			keys.put(to, keys.remove(key));
			write(phase, box, keys);
		});
		return true;
	}

	@Nullable
	public String shape(int phase, int box, Move.Shape shape) {
		Move.Shape old = hit(phase, box).area().shape();
		if (shape == old) return null;
		return attempt(phases -> {
			JsonObject hit = hit(object(phases, phase), box);
			if (old == Move.Shape.BLADE && !hit.has("range")) hit.addProperty("range", 3);
			hit.addProperty("shape", shape.name().toLowerCase(Locale.ROOT));
			reshape(hit, shape);
			if (hit.get("keyframes") instanceof JsonObject keys) keys.entrySet().forEach(key -> reshape(key.getValue().getAsJsonObject(), shape));
			if (shape != Move.Shape.BLADE) List.of("from", "to").forEach(hit::remove);
			else List.of("range", "offset", "yaw", "keyframes").forEach(hit::remove);
			if (shape == Move.Shape.THROWN) {
				List.of("offset", "yaw", "keyframes", "before", "hand").forEach(hit::remove);
				if (hit.get("range").getAsFloat() < 1) hit.addProperty("range", 1);
			}
			if (old == Move.Shape.THROWN) {
				List.of("speed", "width", "pierce", "returns", "recall", "spin", "tilt").forEach(hit::remove);
				if (hit.has("after") && hit.get("after").getAsFloat() == 1) hit.remove("after");
			}
		});
	}

	private static void reshape(JsonObject area, Move.Shape shape) {
		if (shape != Move.Shape.ARC) area.remove("angle");
		if (shape == Move.Shape.BOX && area.has("range")) area.add("size", vector(new Vec3(2, 2, reach(area.remove("range").getAsFloat()))));
		else if (shape != Move.Shape.BOX && area.has("size")) area.add("range", Clip.number(reach(area.remove("size").getAsJsonArray().get(2).getAsFloat()), 3));
	}

	private JsonObject area(int phase, int box, float at) {
		TreeMap<Float, JsonElement> keys = keys(phase, box);
		if (keys.isEmpty()) return json(phase, box);
		float key = keyAt(phase, box, at);
		if (!Float.isNaN(key)) return keys.get(key).getAsJsonObject();
		JsonObject added = full(hit(phase, box).at(at));
		keys.put(at, added);
		write(phase, box, keys);
		return added;
	}

	private static JsonObject full(Move.Area area) {
		JsonObject json = new JsonObject();
		if (area.shape() == Move.Shape.BOX) json.add("size", vector(area.size()));
		else json.add("range", Clip.number(reach(area.range()), 3));
		if (area.shape() == Move.Shape.ARC) json.add("angle", Clip.number(area.angle(), 3));
		json.add("offset", vector(area.offset()));
		json.add("yaw", Clip.number(area.yaw(), 3));
		return json;
	}

	private static JsonArray vector(Vec3 value) {
		JsonArray vector = new JsonArray();
		for (double part : new double[] {value.x, value.y, value.z}) vector.add(Clip.number((float) part, 3));
		return vector;
	}

	private TreeMap<Float, JsonElement> keys(int phase, int box) {
		TreeMap<Float, JsonElement> keys = new TreeMap<>();
		if (json(phase, box).get("keyframes") instanceof JsonObject list) list.entrySet().forEach(key -> keys.put(Float.parseFloat(key.getKey()), key.getValue()));
		return keys;
	}

	private void write(int phase, int box, TreeMap<Float, JsonElement> keys) {
		if (keys.isEmpty()) {
			json(phase, box).remove("keyframes");
			return;
		}
		JsonObject list = new JsonObject();
		keys.forEach((at, key) -> list.add(Clip.number(at, 4).getAsString(), key));
		json(phase, box).add("keyframes", list);
	}

	private JsonObject json(int phase, int box) {
		return hit(json.getAsJsonArray("phases").get(phase).getAsJsonObject(), box);
	}

	private static JsonObject hit(JsonObject phase, int box) {
		return (phase.get("hit") instanceof JsonArray list ? list.get(box) : phase.get("hit")).getAsJsonObject();
	}

	private static float reach(float value) {
		return Math.max(value, 0.001F);
	}

	@Override
	protected void compile() {
		move = MoveParser.parse(file(), json);
		if (move == null) throw new IllegalStateException(file() + " doesn't load");
	}
}
