package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Stream;

final class Drafts {
	private record Source(ResourceLocation file, String name) {
	}

	final Saving saving = new Saving();
	private final Map<ResourceLocation, Clip> clips = new HashMap<>();
	private final Map<ResourceLocation, Attack> attacks = new HashMap<>();
	private Map<ResourceLocation, JsonElement> files = Map.of();
	private Map<ResourceLocation, Source> sources = Map.of();
	private List<ResourceLocation> animations = List.of();
	private Moves moves = Moves.EMPTY;

	Drafts() {
		for (Draft draft : EditorClient.DRAFTS) {
			if (draft instanceof Clip open) clips.put(open.animation().id(), open);
			else if (draft instanceof Attack open) attacks.put(open.file(), open);
		}
		EditorClient.DRAFTS.clear();
	}

	boolean outdated() {
		return files != ClientAnimations.files() || moves != ClientMoves.moves();
	}

	void reload() {
		files = ClientAnimations.files();
		moves = ClientMoves.moves();
		saving.reloaded();
		clips.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(json(open.file(), open.name())));
		attacks.values().removeIf(open -> !saving.has(open) && !open.dirty() && !open.json().equals(moves.files().get(open.file())));
		sources = new TreeMap<>();
		new TreeMap<>(files).forEach((file, json) -> {
			if (!(json instanceof JsonObject object) || !(object.get("animations") instanceof JsonObject list)) return;
			for (String name : list.keySet()) {
				Animation animation = Animations.parse(file, name, list.get(name));
				if (animation != null && PreviewPlayer.BONES.containsAll(animation.bones().keySet())) sources.putIfAbsent(animation.id(), new Source(file, name));
			}
		});
		animations = List.copyOf(sources.keySet());
	}

	@Nullable
	private JsonElement json(ResourceLocation file, String name) {
		return files.get(file) instanceof JsonObject object && object.get("animations") instanceof JsonObject list ? list.get(name) : null;
	}

	Moves moves() {
		return moves;
	}

	List<ResourceLocation> animations() {
		return animations;
	}

	boolean canOpen(ResourceLocation id) {
		return sources.containsKey(id) || clips.containsKey(id);
	}

	Clip clip(ResourceLocation id) {
		return clips.computeIfAbsent(id, i -> {
			Source of = sources.get(i);
			return new Clip(of.file, of.name, json(of.file, of.name).getAsJsonObject());
		});
	}

	Clip copy(Clip from) {
		String name = from.name() + ".first_person";
		Clip made = from.copy(name);
		for (int i = 2; shown(made.animation().id()) != null; i++) made = from.copy(name + i);
		clips.put(made.animation().id(), made);
		return made;
	}

	Attack attack(ResourceLocation move) {
		return attacks.computeIfAbsent(move.withPrefix(Moves.MOVES), file -> new Attack(file, moves.files().get(file).getAsJsonObject()));
	}

	@Nullable
	Animation shown(ResourceLocation id) {
		return clips.containsKey(id) ? clips.get(id).animation() : ClientAnimations.animation(id);
	}

	boolean onlyHere(Entry entry) {
		Attack open = entry.move() == null ? null : attacks.get(entry.move().withPrefix(Moves.MOVES));
		return open != null && open.dirty() && open.plays(entry.id()) && canOpen(entry.id());
	}

	boolean unsaved(Entry entry) {
		if (entry.move() == null) return dirty(entry.id());
		Attack open = attacks.get(entry.move().withPrefix(Moves.MOVES));
		if (entry.phase() == null && open != null && open.dirty()) return true;
		Move move = open == null ? moves.move(entry.move()) : open.move();
		return move.phases().stream().filter(phase -> entry.phase() == null || entry.id().equals(phase.played())).anyMatch(phase -> dirty(phase.animation()) || dirty(phase.firstPerson()));
	}

	private boolean dirty(@Nullable ResourceLocation id) {
		return clips.containsKey(id) && clips.get(id).dirty();
	}

	List<Draft> unsaved() {
		return Stream.concat(clips.values().stream(), attacks.values().stream()).filter(draft -> draft.dirty() && !isUnused(draft)).toList();
	}

	private boolean isUnused(Draft draft) {
		return draft instanceof Clip open && open.isNew() && attacks.values().stream().noneMatch(other -> other.plays(open.animation().id()));
	}

	List<Draft> toSave(@Nullable Clip clip, @Nullable Attack attack) {
		Stream<Clip> played = clips.values().stream().filter(open -> attack != null && attack.plays(open.animation().id()));
		return Stream.concat(played, Stream.of(clip, attack).filter(Objects::nonNull)).distinct().filter(draft -> draft.dirty() && !isUnused(draft)).toList();
	}

	void clear() {
		clips.clear();
		attacks.clear();
	}
}
