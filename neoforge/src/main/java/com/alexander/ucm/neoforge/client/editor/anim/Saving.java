package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.EditorBatchPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorSavePayload;
import com.alexander.ucm.neoforge.client.editor.PackPicker;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Saving {
	private record Copy(Draft draft, JsonObject json) {
	}

	private static final int PATIENCE = 200;
	// static so a reply to an old screen's save never matches
	private static int batches;

	private final Drafts drafts;
	private int batch;
	private final Deque<Copy> sent = new ArrayDeque<>();
	private final Deque<List<EditorFiles.Edit>> unsent = new ArrayDeque<>();
	private String pack = "";
	private int due;
	private final Set<Draft> overwrite = new HashSet<>();
	private final Set<Draft> gone = new HashSet<>();
	@Nullable
	private String failed;
	private String named = "";
	@Nullable
	private String warning;
	@Nullable
	private Runnable then;
	private int waited;
	private final Deque<Clip> goals = new ArrayDeque<>();

	Saving(Drafts drafts) {
		this.drafts = drafts;
	}

	boolean busy() {
		return !(sent.isEmpty() && goals.isEmpty()) && waited < PATIENCE;
	}

	void then(Runnable then) {
		if (busy()) this.then = then;
	}

	@Nullable
	Component tick() {
		if (!busy() || ++waited < PATIENCE) return null;
		then = null;
		return Component.translatable("ucm.animator.save.timeout");
	}

	boolean has(Draft draft) {
		return sent.stream().anyMatch(copy -> copy.draft == draft);
	}

	// the server saves in order and stops at the first refusal
	Component start(Collection<Draft> drafts) {
		List<Copy> copies = new ArrayList<>();
		List<EditorFiles.Edit> edits = new ArrayList<>();
		for (Draft draft : drafts) {
			Copy copy = new Copy(draft, draft.json().deepCopy());
			String text = EditorFiles.pretty(copy.json);
			String base;
			if (overwrite.contains(draft)) base = "";
			else if (gone.contains(draft)) base = draft instanceof Rows ? "{}" : "null";
			else base = draft.saved().toString();
			if (Math.max(text.length(), base.length()) > EditorFiles.MAX_JSON) return Component.translatable("ucm.editor.too_large");
			copies.add(copy);
			String name = switch (draft) {
				case Clip open -> open.name();
				case Rows open -> open.name();
				default -> "";
			};
			edits.add(new EditorFiles.Edit(draft.file().toString(), name, text, base, draft instanceof Rows));
		}
		sent.clear();
		sent.addAll(copies);
		goals.clear();
		overwrite.clear();
		failed = null;
		warning = null;
		then = null;
		pack = EditorClient.pack;
		unsent.clear();
		unsent.addAll(split(edits));
		send();
		return Component.translatable("ucm.animator.saving");
	}

	// the server takes MAX_EDITS at once, and neoforge stops splitting big packets at 8 MiB
	static List<List<EditorFiles.Edit>> split(List<EditorFiles.Edit> edits) {
		List<List<EditorFiles.Edit>> parts = new ArrayList<>();
		List<EditorFiles.Edit> part = new ArrayList<>();
		int size = 0;
		for (EditorFiles.Edit edit : edits) {
			int length = edit.json().length() + edit.base().length();
			if (part.size() == EditorBatchPayload.MAX_EDITS || size + length > EditorFiles.MAX_JSON * 8) {
				parts.add(part);
				part = new ArrayList<>();
				size = 0;
			}
			part.add(edit);
			size += length;
		}
		if (!part.isEmpty()) parts.add(part);
		return parts;
	}

	private void send() {
		List<EditorFiles.Edit> part = unsent.remove();
		due = part.size();
		waited = 0;
		PacketDistributor.sendToServer(new EditorBatchPayload(batch = ++batches, pack, part));
	}

	@Nullable
	Component result(int of, EditorFiles.Result result) {
		if (of == 0 && !goals.isEmpty() && result.id().equals(goals.peek().goal().id())) return goalResult(result);
		Copy copy = sent.peek();
		if (of != batch || copy == null || !result.id().equals(copy.draft.file().toString())) return null;
		if (!result.message().equals("ucm.editor.skipped")) gone.remove(copy.draft);
		if (result.message().equals("ucm.editor.not_found")) {
			sent.stream().map(Copy::draft).filter(draft -> draft.file().equals(copy.draft.file())).forEach(gone::add);
			drafts.fileGone(copy.draft.file());
		}
		sent.poll();
		if (busy()) waited = 0;
		if (result.ok()) {
			copy.draft.saved(copy.json);
			if (copy.draft instanceof Clip clip && clip.goal() != null) goals.add(clip);
		}
		else if (failed == null) {
			failed = result.message();
			named = String.join(", ", result.used());
		}
		if (result.message().equals(EditorFiles.CHANGED)) overwrite.add(copy.draft);
		if (result.message().equals("ucm.editor.shadowed")) warning = result.message();
		if (--due > 0) return null;
		if (failed != null) {
			sent.clear();
			unsent.clear();
			goals.clear();
		}
		if (!unsent.isEmpty()) {
			send();
			return null;
		}
		if (!goals.isEmpty()) {
			sendGoal();
			return null;
		}
		if (failed == null && warning == null && then != null) then.run();
		return PackPicker.message(failed != null ? failed : warning != null ? warning : result.message(), named);
	}

	// goals go after their animation, or they'd play nothing
	private void sendGoal() {
		EditorFiles.Edit edit = goals.element().goal();
		waited = 0;
		PacketDistributor.sendToServer(new EditorSavePayload(EditorClient.pack, edit.id(), edit.json(), edit.base()));
	}

	@Nullable
	private Component goalResult(EditorFiles.Result result) {
		String name = result.id().substring(result.id().indexOf('/') + 1);
		String key = result.id().contains(":attacks/") ? "ucm.animator.attack." : "ucm.animator.goal.";
		if (!result.ok()) {
			goals.clear();
			return Component.translatable(key + "failed", name, Component.translatable(result.message()));
		}
		goals.remove().playedBy(null);
		// one at a time, the server refuses overlapping saves as busy
		if (!goals.isEmpty()) {
			sendGoal();
			return null;
		}
		if (warning != null) return PackPicker.message(warning);
		if (then != null) then.run();
		return Component.translatable(key + "saved", name);
	}
}
