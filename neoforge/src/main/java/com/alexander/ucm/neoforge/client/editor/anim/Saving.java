package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.neoforge.EditorAnimationPayload;
import com.alexander.ucm.neoforge.EditorMovePayload;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;

final class Saving {
	private record Copy(Draft draft, JsonObject json) {
	}

	@Nullable
	private Copy current;
	private final Deque<Copy> next = new ArrayDeque<>();
	@Nullable
	private Draft overwrite;
	@Nullable
	private String warning;

	boolean busy() {
		return current != null;
	}

	boolean has(Draft draft) {
		return current != null && draft == current.draft;
	}

	void reloaded() {
		overwrite = null;
	}

	Component start(Collection<Draft> drafts) {
		warning = null;
		for (Draft draft : drafts) next.add(new Copy(draft, draft.json().deepCopy()));
		return send(next.poll());
	}

	private Component send(Copy copy) {
		Draft draft = copy.draft;
		String text = EditorFiles.pretty(copy.json);
		String base = overwrite == draft ? "" : draft.saved().toString();
		if (Math.max(text.length(), base.length()) > EditorFiles.MAX_JSON) {
			next.clear();
			return Component.translatable("ucm.editor.too_large");
		}
		current = copy;
		overwrite = null;
		String file = draft.file().toString();
		PacketDistributor.sendToServer(draft instanceof Clip open ? new EditorAnimationPayload(file, open.name(), text, base) : new EditorMovePayload(file, text, base));
		return Component.translatable("ucm.animator.saving");
	}

	@Nullable
	Component result(EditorFiles.Result result) {
		if (current == null || !result.id().equals(current.draft.file().toString())) return null;
		if (result.ok()) current.draft.saved(current.json);
		else next.clear();
		if (result.message().equals(EditorFiles.CHANGED)) overwrite = current.draft;
		if (result.message().equals("ucm.editor.shadowed")) warning = result.message();
		current = null;
		if (!next.isEmpty()) return send(next.poll());
		return Component.translatable(result.ok() && warning != null ? warning : result.message());
	}
}
