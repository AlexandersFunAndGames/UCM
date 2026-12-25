package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.script.ValueType;
import com.google.common.base.Suppliers;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

public record Showing(boolean script, String open, Supplier<String> text, boolean unsaved, boolean blocks, List<String> entities,
	Supplier<ScriptFile> file, String asking, List<EditorPacks.Pack> packs, List<Draft> drafts, @Nullable Motion motion) {
	private static final Set<String> COMPARISONS = Set.of("less", "less_equal", "greater", "greater_equal");
	private static final String NEARBY = "can_start.b.a.list";
	static final String RADIUS = NEARBY + ".radius";

	public Showing {
		text = Suppliers.memoize(text::get);
		file = Suppliers.memoize(file::get);
	}

	static List<String> entities(@Nullable ScriptFile file) {
		JsonElement entities = file == null ? null : file.header().get("entities");
		if (entities instanceof JsonPrimitive one) return List.of(one.getAsString());
		if (!(entities instanceof JsonArray list)) return List.of();
		return list.asList().stream().filter(JsonElement::isJsonPrimitive).map(JsonElement::getAsString).toList();
	}

	@Nullable
	static ScriptFile copy(String id, @Nullable ScriptFile file) {
		return file == null ? null : ScriptFile.decode(ResourceLocation.parse(id), file.encode());
	}

	@Nullable
	private Slot find(String path) {
		return file.get() == null ? null : file.get().find(path);
	}

	private Map<String, JsonElement> header() {
		return file.get() == null ? Map.of() : file.get().header();
	}

	private String root() {
		return event() ? "actions" : function() ? "body" : "start";
	}

	List<Slot> steps() {
		return find(root()) instanceof Slot.ListOf list ? list.items() : List.of();
	}

	long count(String type) {
		return steps().stream().filter(slot -> is(slot, type)).count();
	}

	boolean filled() {
		return steps().stream().allMatch(Showing::isFilled);
	}

	boolean looksAround() {
		return is(find(NEARBY), "nearby");
	}

	double radius() {
		return number(find(RADIUS));
	}

	String last(String type) {
		int index = lastIndex(type);
		return index < 0 ? "" : root() + "[" + index + "]";
	}

	private int lastIndex(String type) {
		List<Slot> steps = steps();
		int index = steps.size() - 1;
		while (index >= 0 && !is(steps.get(index), type)) index--;
		return index;
	}

	boolean chance() {
		if (!(find(last("if") + ".condition") instanceof Block block) || !COMPARISONS.contains(block.type())) return false;
		Slot a = block.inputs().get("a"), b = block.inputs().get("b");
		return splits(a, b) || splits(b, a);
	}

	private static boolean splits(@Nullable Slot random, @Nullable Slot at) {
		return is(random, "random") && random instanceof Block block
			&& number(block.inputs().get("min")) < number(at) && number(at) < number(block.inputs().get("max"));
	}

	boolean then(String type) {
		return then(last("if"), type);
	}

	private boolean then(String at, String type) {
		return find(at + ".then") instanceof Slot.ListOf list && list.items().stream().anyMatch(slot -> is(slot, type)) && isFilled(list);
	}

	boolean floats() {
		return chance() && then("add_effect") && filled();
	}

	boolean dodges() {
		return chance() && then("cancel") && filled();
	}

	boolean stores() {
		return exists("data", id(find(last("store")), "key"));
	}

	boolean counts() {
		if (!stores() || !(find(last("store") + ".value") instanceof Block sum) || !is(sum, "add")) return false;
		Slot a = sum.inputs().get("a"), b = sum.inputs().get("b");
		return sameKey(a, "data") && number(b) == 1 || sameKey(b, "data") && number(a) == 1;
	}

	String counter() {
		List<Slot> steps = steps();
		String unfinished = "";
		for (int i = lastIndex("store") + 1; i < steps.size(); i++) {
			String path = root() + "[" + i + "]";
			if (!is(steps.get(i), "if")) continue;
			if (isThird(path)) return path;
			Slot condition = find(path + ".condition");
			if (condition == null || !isFilled(condition) || sameKey(find(path + ".condition.a"), "data")) unfinished = path;
		}
		return unfinished;
	}

	boolean third() {
		return isThird(counter());
	}

	private boolean isThird(String at) {
		return find(at + ".condition") instanceof Block block && is(block, "greater_equal")
			&& sameKey(block.inputs().get("a"), "data") && number(block.inputs().get("b")) == 3;
	}

	boolean hides() {
		return third() && then(counter(), "add_effect");
	}

	boolean vanishes() {
		return counts() && hides() && filled() && find(counter() + ".then") instanceof Slot.ListOf list
			&& list.items().stream().anyMatch(slot -> sameKey(slot, "remove_data"));
	}

	private boolean sameKey(@Nullable Slot slot, String type) {
		return is(slot, type) && id(slot, "key").equals(id(find(last("store")), "key"));
	}

	boolean who() {
		if (!function() || !(header().get("params") instanceof JsonObject params)) return false;
		if (!(params.get("who") instanceof JsonPrimitive name)) return false;
		ValueType type = ValueType.parse(name.getAsString());
		return type != null && ValueType.ENTITY.accepts(type);
	}

	boolean rings() {
		return filled() && steps().stream().anyMatch(slot -> is(slot, "play_sound") && isVar(((Block) slot).inputs().get("at"), "who"));
	}

	boolean calls() {
		return filled() && find(last("call")) instanceof Block call && exists("functions", id(call, "function"))
			&& call.inputs().get("args") instanceof Slot.MapOf args && isVar(args.entries().get("who"), "this");
	}

	private static boolean isVar(@Nullable Slot slot, String name) {
		return slot instanceof Slot.Var variable && variable.name().equals(name);
	}

	static String id(@Nullable Slot slot, String input) {
		return slot instanceof Block block && block.inputs().get(input) instanceof Slot.Literal literal ? literal.value().getAsString() : "";
	}

	private static boolean exists(String folder, String id) {
		return !id.isEmpty() && EditorClient.files.stream().anyMatch(file -> file.id().equals(id.replace(":", ":" + folder + "/")));
	}

	boolean isOpen(String path) {
		int dot = path.lastIndexOf('.');
		return id(find(path.substring(0, dot)), path.substring(dot + 1)).isEmpty();
	}

	private static boolean is(@Nullable Slot slot, String type) {
		return slot instanceof Block block && block.type().equals(type);
	}

	private static double number(@Nullable Slot slot) {
		return slot instanceof Slot.Literal literal && literal.value().isNumber() ? literal.value().getAsDouble() : Double.NaN;
	}

	private static boolean isFilled(Slot slot) {
		if (slot instanceof Slot.ListOf list) return list.items().stream().allMatch(Showing::isFilled);
		if (!(slot instanceof Block block)) return true;
		if (block.type().equals("add_effect") && !block.inputs().containsKey("duration")) return false;
		return block.nodeType().inputs().stream().allMatch(input -> !input.required() || block.inputs().containsKey(input.name()))
			&& block.inputs().values().stream().allMatch(Showing::isFilled);
	}

	boolean plays() {
		return file.get() != null && plays(file.get().encode());
	}

	private static boolean plays(@Nullable JsonElement json) {
		if (json instanceof JsonArray list) return list.asList().stream().anyMatch(Showing::plays);
		if (!(json instanceof JsonObject block)) return false;
		if (block.get("type") instanceof JsonPrimitive type && type.getAsString().endsWith("play_animation")
			&& block.get("animation") instanceof JsonPrimitive id && !id.getAsString().isEmpty()) return true;
		return block.asMap().values().stream().anyMatch(Showing::plays);
	}

	boolean goal() {
		return isIn("goals/");
	}

	boolean event() {
		return isIn("events/");
	}

	boolean hurts() {
		return event() && header().get("trigger") instanceof JsonPrimitive trigger && trigger.getAsString().endsWith("entity_hurt");
	}

	boolean data() {
		return isIn("data/");
	}

	boolean function() {
		return isIn("functions/");
	}

	boolean ai() {
		return isIn("ai/");
	}

	boolean calms() {
		return ai() && header().get("remove") instanceof JsonArray names && names.contains(new JsonPrimitive("NearestAttackableTargetGoal"));
	}

	boolean villagers() {
		return entities.equals(List.of("minecraft:villager"));
	}

	boolean stays() {
		return ai() && header().get("brain") instanceof JsonObject brain && brain.get("remove") instanceof JsonArray names
			&& names.contains(new JsonPrimitive("idle/VillageBoundRandomStroll"));
	}

	boolean idles() {
		return header().get("selector") instanceof JsonPrimitive selector && selector.getAsString().equals("brain")
			&& header().get("activity") instanceof JsonPrimitive activity && List.of("idle", "minecraft:idle").contains(activity.getAsString());
	}

	boolean remembers() {
		return is(find("can_start.b"), "has_memory")
			&& List.of("nearest_visible_player", "minecraft:nearest_visible_player").contains(id(find("can_start.b"), "memory"));
	}

	boolean animation() {
		return motion != null && isIn("animations/");
	}

	private boolean isIn(String folder) {
		return packs.stream().anyMatch(pack -> pack.id().equals(EditorClient.pack) && open.startsWith(pack.namespace() + ":" + folder));
	}

	boolean hasAttack() {
		String attack = open.replace(":animations/", ":attacks/");
		return animation() && entities.isEmpty()
			&& Stream.concat(EditorClient.files.stream().map(EditorFiles.File::id), waiting()).anyMatch(attack::equals);
	}

	Stream<String> waiting() {
		return drafts.stream().filter(draft -> draft instanceof Clip clip && clip.goal() != null).map(draft -> ((Clip) draft).goal().id());
	}

	boolean saved() {
		return !unsaved && EditorClient.files.stream().anyMatch(file -> file.id().equals(open));
	}
}
