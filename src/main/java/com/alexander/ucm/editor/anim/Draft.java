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
	private final Deque<JsonObject> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	protected JsonObject json;
	private JsonElement saved;
	private boolean dragging;
	private int changed;

	protected Draft(ResourceLocation file, JsonObject json) {
		this.file = file;
		this.json = json.deepCopy();
		saved = json.deepCopy();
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

	public static int edits() {
		return edits;
	}

	public int changed() {
		return changed;
	}

	public JsonElement saved() {
		return saved;
	}

	public void saved(JsonElement sent) {
		saved = sent;
	}

	protected void edit(Runnable change) {
		if (!dragging) {
			push();
			redo.clear();
			trim();
		}
		change.run();
		stamp();
	}

	protected void grouped(Runnable edits) {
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
		if (json.equals(undo.peek())) {
			undo.pop();
			return;
		}
		redo.clear();
		trim();
	}

	public boolean canUndo() {
		return !undo.isEmpty();
	}

	public boolean canRedo() {
		return !redo.isEmpty();
	}

	public void undo() {
		endDrag();
		if (undo.isEmpty()) return;
		redo.push(json);
		json = undo.pop();
		stamp();
	}

	public void redo() {
		endDrag();
		if (redo.isEmpty()) return;
		undo.push(json);
		json = redo.pop();
		stamp();
	}

	@Nullable
	protected JsonObject before() {
		return undo.peek();
	}

	@Nullable
	protected JsonObject after() {
		return redo.peek();
	}

	private void stamp() {
		changed = ++edits;
		compile();
	}

	private void push() {
		undo.push(json.deepCopy());
	}

	private void trim() {
		if (undo.size() > UNDO_LIMIT) undo.removeLast();
	}
}
