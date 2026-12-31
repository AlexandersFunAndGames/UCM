package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.AnimationContact;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.RowKeys.Place;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.EditorSectionPayload;
import com.alexander.ucm.neoforge.client.editor.ActionsWindow;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class OpenRows {
	private static final String HINT = "ucm.animator.rows.block.hint";

	private final AnimationScreen screen;
	@Nullable
	private Rows.Spot picked;
	private int rowCount;
	private final Map<Rows.Spot, List<LoadError>> errors = new HashMap<>();
	private List<LoadError> others = List.of();

	OpenRows(AnimationScreen screen) {
		this.screen = screen;
	}

	@Nullable
	Rows get() {
		Clip clip = screen.clip();
		return clip == null ? null : screen.drafts.rows(clip);
	}

	void changed(Runnable edit) {
		if (get() != null) screen.changedRows(edit);
	}

	List<Rows.Row> all() {
		return get() == null ? List.of() : get().rows();
	}

	List<LoadError> errors(Rows.Row row) {
		return errors.getOrDefault(row.spot(), List.of());
	}

	List<LoadError> others() {
		return others;
	}

	static Component line(LoadError error) {
		String path = error.path();
		if (path.isEmpty() || path.equals("actions")) return Component.literal(error.message());
		if (path.startsWith("values.")) path = "$" + path.substring("values.".length());
		String field = path.matches("[a-z_]+") ? Language.getInstance().getOrDefault("ucm.animator.rows." + path, path) : path;
		return Component.translatable("ucm.editor.error", field.contains("%") ? path : field, error.message());
	}

	@Nullable
	Rows.Row picked() {
		return picked == null || all().size() != rowCount ? null : get().row(picked);
	}

	void pick(@Nullable Rows.Spot spot) {
		screen.boneKeys.clear();
		take(spot);
		screen.refreshValues();
	}

	private void take(@Nullable Rows.Spot spot) {
		picked = spot;
		rowCount = all().size();
	}

	void unpick() {
		picked = null;
	}

	void add(Rows.Kind kind) {
		screen.play(false);
		added(kind, () -> get().add(kind, screen.time()));
	}

	void duplicate() {
		if (picked() != null) added(picked.kind(), () -> get().duplicate(picked));
	}

	void paste(Rows.Copied copied) {
		if (get() == null) return;
		screen.play(false);
		added(copied.row().spot().kind(), () -> get().paste(copied, screen.time()));
	}

	private void added(Rows.Kind kind, Supplier<Rows.Spot> edit) {
		int before = all().size();
		changed(() -> {
			Rows.Spot made = edit.get();
			if (made == null) return;
			screen.boneKeys.clear();
			take(made);
		});
		if (all().size() != before) return;
		screen.say(get().full(kind) ? Component.translatable("ucm.animator.rows.contacts.full", AnimationContact.MAX_ROWS)
			: Component.translatable("ucm.animator.rows.no_room"));
	}

	void delete() {
		if (picked() == null) return;
		changed(() -> {
			get().remove(picked);
			unpick();
		});
	}

	void deletePicked() {
		if (onKey()) deleteKey();
		else delete();
	}

	boolean onKey() {
		return picked() != null && !Float.isNaN(get().keys().at(picked, screen.time()));
	}

	void deleteKey() {
		if (get().keys().place(picked, screen.time()) == Place.BROKEN) screen.say(Component.translatable("ucm.animator.rows.keyframe.broken.tooltip"));
		else changed(() -> get().keys().remove(picked, screen.time()));
	}

	void move(float from, boolean fine) {
		changed(() -> picked = get().move(picked, from, fine));
	}

	void moveStart(float to, boolean fine) {
		changed(() -> get().moveStart(picked, to, fine));
	}

	void moveEnd(float to, boolean fine) {
		changed(() -> get().moveEnd(picked, to, fine));
	}

	void moveKey(float to, boolean fine) {
		changed(() -> {
			float at = get().keys().move(picked, screen.time(), to, fine);
			if (!Float.isNaN(at)) screen.playback.jump(at);
		});
	}

	void rename(String name) {
		if (name.equals(picked.at())) return;
		Rows.Spot before = picked;
		changed(() -> {
			Rows.Spot renamed = get().rename(picked, name);
			if (renamed != null) picked = renamed;
		});
		if (picked.equals(before)) screen.say(Component.translatable("ucm.animator.rows.name." + (Parser.isName(name) ? "taken" : "refused"), name));
	}

	void target(String name) {
		changed(() -> get().target(picked, name));
		if (get().target(picked).equals(name)) return;
		screen.say(Component.translatable("ucm.animator.rows." + (Parser.isName(name) ? "target.taken" : "name.refused"), name));
	}

	void editActions() {
		Rows.Row row = picked();
		if (row == null) return;
		screen.play(false);
		Rows rows = get();
		Rows.Spot spot = row.spot();
		JsonElement before = rows.actions(spot);
		Component title = row.spot().kind() == Rows.Kind.EVENTS
			? Component.translatable("ucm.animator.rows.actions.event", Clip.text(row.from()))
			: RowLanes.name(screen, row);
		JsonElement shown = before == null ? new JsonArray() : before;
		List<LoadError> broken = errors(row).stream().filter(error -> error.path().startsWith("actions")).toList();
		screen.show(new ActionsWindow(title, rows.file(), null, HINT, shown, rows.variables(spot), broken, actions -> {
			if (get() != rows) return false;
			changed(() -> rows.actions(spot, actions));
			return true;
		}));
	}

	void editBlock(Component field, ValueType type, JsonElement now, Consumer<JsonElement> done) {
		Rows rows = get();
		Rows.Row row = picked();
		Component title = Component.translatable("ucm.animator.rows.block.title", RowLanes.name(screen, row), field);
		screen.show(new ActionsWindow(title, rows.file(), type, row.spot().kind() == Rows.Kind.SKIPS ? HINT + ".skip" : HINT, now, variables(), List.of(), written -> {
			if (get() != rows) return false;
			done.accept(written);
			return true;
		}));
	}

	Map<String, ValueType> variables() {
		Map<String, ValueType> variables = get().variables(picked);
		if (picked.kind() == Rows.Kind.HITBOXES) variables.remove(get().target(picked));
		return variables;
	}

	Component value(String name, JsonPrimitive value) {
		if (get() == null) return Component.empty();
		String refused = get().value(name, value);
		screen.touched();
		screen.refreshValues();
		return refused == null ? Component.empty() : Component.literal(refused);
	}

	void arrived(EditorSectionPayload answer) {
		Rows before = get();
		if (!screen.drafts.arrived(answer)) return;
		// new rows object, the old spot may point elsewhere
		if (get() != before) unpick();
		if (!answer.refused().isEmpty()) {
			screen.say(Component.translatable(answer.refused()));
			return;
		}
		screen.refresh();
		if (before == null) screen.fit();
	}

	void refresh() {
		errors.clear();
		others = new ArrayList<>();
		Rows rows = get();
		if (rows == null) return;
		rows.length(screen.animation().length());
		for (LoadError error : screen.drafts.errors(rows)) {
			Rows.At at = Rows.at(rows.name(), error.path());
			String inside = error.path().substring(Math.min(error.path().length(), ("ucm." + rows.name() + ".").length()));
			if (at == null) at = new Rows.At(null, inside);
			if (!rows.same(at, screen.drafts.section(rows.file(), rows.name()))) continue;
			Rows.Row row = at.spot() == null ? null : rows.row(at.spot());
			if (row != null && row.from() <= screen.animation().length()) {
				Rows.Kind kind = at.spot().kind();
				String path = kind == Rows.Kind.CAMERA && at.path().matches("roll|yaw|pitch") ? "camera_" + at.path() : at.path();
				// those are the effect's values, not the $ ones
				if ((kind == Rows.Kind.EFFECTS || kind == Rows.Kind.CONTACTS) && path.startsWith("values.")) path = path.substring("values.".length());
				errors.computeIfAbsent(at.spot(), spot -> new ArrayList<>()).add(new LoadError(error.file(), path, error.message()));
			} else others.add(new LoadError(error.file(), inside, error.message()));
		}
	}
}
