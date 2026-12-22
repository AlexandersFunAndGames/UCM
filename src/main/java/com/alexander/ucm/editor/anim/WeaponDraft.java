package com.alexander.ucm.editor.anim;

import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class WeaponDraft extends Draft {
	private Supplier<Map<ResourceLocation, Move>> moves;
	private Supplier<Map<ResourceLocation, JsonElement>> files;
	@Nullable
	private Weapon weapon;
	private int compiled;

	public WeaponDraft(ResourceLocation file, JsonObject json, Supplier<Map<ResourceLocation, Move>> moves, Supplier<Map<ResourceLocation, JsonElement>> files) {
		super(file, json);
		this.moves = moves;
		this.files = files;
		compile();
	}

	public static WeaponDraft empty(ResourceLocation file, ResourceLocation item, ResourceLocation attack, Supplier<Map<ResourceLocation, Move>> moves,
		Supplier<Map<ResourceLocation, JsonElement>> files) {
		JsonArray items = new JsonArray(), attacks = new JsonArray();
		items.add(item.toString());
		attacks.add(attack.toString());
		JsonObject json = new JsonObject();
		json.add("items", items);
		json.add("attacks", attacks);
		WeaponDraft made = new WeaponDraft(file, json, moves, files);
		made.saved(JsonNull.INSTANCE);
		return made;
	}

	public static WeaponDraft version(ResourceLocation file, ResourceLocation item, ResourceLocation parent, Supplier<Map<ResourceLocation, Move>> moves,
		Supplier<Map<ResourceLocation, JsonElement>> files) {
		JsonArray items = new JsonArray();
		items.add(item.toString());
		JsonObject json = new JsonObject();
		json.addProperty("parent", parent.toString());
		json.add("items", items);
		WeaponDraft made = new WeaponDraft(file, json, moves, files);
		made.saved(JsonNull.INSTANCE);
		return made;
	}

	public void moves(Supplier<Map<ResourceLocation, Move>> moves, Supplier<Map<ResourceLocation, JsonElement>> files) {
		this.moves = moves;
		this.files = files;
		compile();
	}

	@Nullable
	public Weapon weapon() {
		if (compiled != edits()) compile();
		return weapon;
	}

	@Nullable
	public ResourceLocation parent() {
		return Moves.parentFile(json);
	}

	@Nullable
	public String add(Weapon.State list, ResourceLocation move) {
		return attempt(json -> own(json, list).add(new JsonPrimitive(move.toString())));
	}

	@Nullable
	public String remove(Weapon.State list, int index) {
		return attempt(json -> {
			List<JsonElement> moves = own(json, list);
			moves.remove(index);
			if (moves.isEmpty() && !json.has("parent")) json.remove(field(list));
		});
	}

	@Nullable
	public String reorder(Weapon.State list, int from, int to) {
		return attempt(json -> {
			List<JsonElement> moves = own(json, list);
			moves.add(to, moves.remove(from));
		});
	}

	private List<JsonElement> own(JsonObject json, Weapon.State list) {
		if (!json.has(field(list))) {
			JsonArray moves = new JsonArray();
			if (weapon() != null) weapon.list(list).forEach(move -> moves.add(move.id().toString()));
			json.add(field(list), moves);
		}
		return json.getAsJsonArray(field(list)).asList();
	}

	@Nullable
	public String inherit(Weapon.State list) {
		return attempt(json -> json.remove(field(list)));
	}

	@Nullable
	public String key(int key, @Nullable ResourceLocation move) {
		return attempt(json -> {
			if (!json.has("keys")) json.add("keys", new JsonObject());
			JsonObject keys = json.getAsJsonObject("keys");
			if (move == null) keys.remove(String.valueOf(key));
			else keys.addProperty(String.valueOf(key), move.toString());
			if (keys.isEmpty()) json.remove("keys");
		});
	}

	@Nullable
	public String items(List<String> items) {
		return attempt(json -> {
			JsonArray list = new JsonArray();
			items.forEach(list::add);
			json.add("items", list);
		});
	}

	@Nullable
	public String priority(int priority) {
		return attempt(json -> json.addProperty("priority", priority));
	}

	public static String field(Weapon.State list) {
		return list == Weapon.State.ATTACK ? "attacks" : list.name().toLowerCase(Locale.ROOT);
	}

	@Nullable
	private String attempt(Consumer<JsonObject> change) {
		JsonObject changed = json.deepCopy();
		change.accept(changed);
		List<LoadError> errors = new ArrayList<>();
		if (Moves.parseWeapon(file(), changed, moves.get(), files.get(), errors) == null) return errors.getFirst().message();
		edit(() -> json = changed);
		return null;
	}

	@Override
	protected void compile() {
		compiled = edits();
		weapon = Moves.parseWeapon(file(), json, moves.get(), files.get(), new ArrayList<>());
	}
}
