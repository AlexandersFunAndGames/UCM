package com.alexander.ucm.editor.anim;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;

public abstract class Draft {
	private static final int UNDO_LIMIT = 200;
	private static int edits;

	private final ResourceLocation file;
	private final Deque<Step> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	protected JsonObject json;
	// JsonNull while the file doesn't have it
	private JsonElement saved;
	private final int created;
	private boolean dragging;
	private int changed;

	private record Step(JsonObject json, int at) {}

	protected Draft(ResourceLocation file, JsonObject json) {
		this.file = file;
		this.json = json.deepCopy();
		saved = json.deepCopy();
		created = changed = ++edits;
	}

	protected abstract void compile();

	public ResourceLocation file() {
		return file;
	}

	public JsonObject json() {
		return json;
	}

	public boolean dirty() {
		return !json.equals(saved);
	}

	public boolean isNew() {
		return saved.isJsonNull();
	}

	public static int edits() {
		return edits;
	}

	public int changed() {
		return changed;
	}

	// on the same count as the undo steps
	public int created() {
		return created;
	}

	public int undoAt() {
		return undo.isEmpty() ? 0 : undo.peek().at();
	}

	public int redoAt() {
		return redo.isEmpty() ? 0 : redo.peek().at();
	}

	public JsonElement saved() {
		return saved;
	}

	public void saved(JsonElement sent) {
		saved = sent;
	}

	// unsaved work stays, saving asks about it
	public boolean outdated(@Nullable JsonElement file) {
		return !dirty() && !json.equals(file);
	}

	protected void edit(Runnable change) {
		if (!dragging) {
			push();
			forget();
		}
		change.run();
		stamp();
	}

	public void grouped(Runnable edits) {
		if (dragging) {
			edits.run();
			return;
		}
		startDrag();
		edits.run();
		endDrag();
	}

	public void startDrag() {
		if (dragging) return;
		push();
		dragging = true;
	}

	public void endDrag() {
		if (!dragging) return;
		dragging = false;
		if (json.equals(undo.peek().json())) {
			undo.pop();
			return;
		}
		forget();
	}

	protected JsonObject beforeDrag() {
		return dragging ? undo.peek().json() : json;
	}

	public boolean canUndo() {
		return !undo.isEmpty();
	}

	public boolean canRedo() {
		return !redo.isEmpty();
	}

	public boolean hasHistory() {
		return canUndo() || canRedo();
	}

	public void undo() {
		endDrag();
		if (undo.isEmpty()) return;
		redo.push(new Step(json, ++edits));
		json = undo.pop().json();
		stamp();
	}

	public void redo() {
		endDrag();
		if (redo.isEmpty()) return;
		undo.push(new Step(json, ++edits));
		json = redo.pop().json();
		stamp();
	}

	@Nullable
	protected JsonObject before() {
		return undo.isEmpty() ? null : undo.peek().json();
	}

	@Nullable
	protected JsonObject after() {
		return redo.isEmpty() ? null : redo.peek().json();
	}

	public void stamp() {
		changed = ++edits;
		compile();
	}

	private void push() {
		undo.push(new Step(json.deepCopy(), ++edits));
	}

	private void forget() {
		redo.clear();
		if (undo.size() > UNDO_LIMIT) undo.removeLast();
	}
}
