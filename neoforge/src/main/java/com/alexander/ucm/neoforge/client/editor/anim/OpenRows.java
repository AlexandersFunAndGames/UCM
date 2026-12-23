package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.neoforge.EditorSectionPayload;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

final class OpenRows {
	private final AnimationScreen screen;
	@Nullable
	private Rows.Spot picked;
	private int among;

	OpenRows(AnimationScreen screen) {
		this.screen = screen;
	}

	@Nullable
	Rows get() {
		Clip clip = screen.clip();
		return clip == null ? null : screen.drafts.rows(clip);
	}

	void changed(Runnable edit) {
		if (get() != null) screen.changedAttack(edit);
	}

	List<Rows.Row> all() {
		return get() == null ? List.of() : get().rows();
	}

	@Nullable
	Rows.Row picked() {
		return picked == null || all().size() != among ? null : get().row(picked);
	}

	void pick(@Nullable Rows.Spot spot) {
		screen.boneKeys.clear();
		take(spot);
		screen.refreshValues();
	}

	private void take(@Nullable Rows.Spot spot) {
		picked = spot;
		among = all().size();
	}

	void unpick() {
		picked = null;
	}

	void add(Rows.Kind kind) {
		screen.play(false);
		added(() -> get().add(kind, screen.time()));
	}

	void duplicate() {
		if (picked() != null) added(() -> get().duplicate(picked));
	}

	private void added(Supplier<Rows.Spot> edit) {
		int before = all().size();
		changed(() -> {
			Rows.Spot made = edit.get();
			if (made == null) return;
			screen.boneKeys.clear();
			take(made);
		});
		if (all().size() == before) screen.say(Component.translatable("ucm.animator.rows.no_room"));
	}

	void delete() {
		if (picked() == null) return;
		changed(() -> {
			get().remove(picked);
			unpick();
		});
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

	void arrived(EditorSectionPayload answer) {
		Rows before = get();
		if (!screen.drafts.arrived(answer)) return;
		if (get() != before) unpick();
		if (answer.refused().isEmpty()) screen.refresh();
		else screen.say(Component.translatable(answer.refused()));
	}

	void trim() {
		if (get() != null) get().length(screen.animation().length());
	}
}
